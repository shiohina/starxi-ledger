package com.starxi.meowledger.data

import android.content.Context
import com.starxi.meowledger.parser.CategoryClassifier
import com.starxi.meowledger.parser.DuplicateGuard
import com.starxi.meowledger.parser.ParseOutcome
import com.starxi.meowledger.parser.ParsedPayment
import com.starxi.meowledger.parser.PaymentParser
import com.starxi.meowledger.service.FloatingConfirmOverlay
import com.starxi.meowledger.service.LedgerNotificationHelper
import com.starxi.meowledger.voice.VoiceFeedbackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.Calendar

class LedgerRepository(
    private val appContext: Context,
    private val db: LedgerDatabase,
    val preferences: UserPreferences,
    val voiceManager: VoiceFeedbackManager
) {
    private val txDao = db.transactionDao()
    private val ruleDao = db.categoryRuleDao()
    private val logDao = db.captureLogDao()
    private val duplicateGuard = DuplicateGuard()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val allTransactions: Flow<List<TransactionEntity>> = txDao.observeAll()
    val allRules: Flow<List<CategoryRuleEntity>> = ruleDao.observeAll()
    val recentLogs: Flow<List<CaptureLogEntity>> = logDao.observeRecent()

    suspend fun ensureBuiltInRulesSeeded() {
        if (ruleDao.count() == 0) {
            ruleDao.insertAll(CategoryClassifier.defaultBuiltInRules)
        }
    }

    suspend fun getTransactionById(id: Long): TransactionEntity? = txDao.getById(id)

    suspend fun addManualOrVoiceTransaction(
        tx: TransactionEntity,
        announceVoice: Boolean = true
    ): Long {
        val insertedId = txDao.insert(tx)
        val saved = tx.copy(id = insertedId)
        if (announceVoice) {
            val settings = preferences.settings.value
            val budgetWarn = checkBudgetWarning(saved, settings)
            voiceManager.announceTransaction(saved, settings, budgetWarn, isAuto = false)
        }
        return insertedId
    }

    suspend fun updateTransaction(tx: TransactionEntity) {
        txDao.update(tx)
    }

    suspend fun deleteTransaction(tx: TransactionEntity) {
        txDao.delete(tx)
    }

    suspend fun deleteTransactionById(id: Long): Boolean {
        return txDao.deleteById(id) > 0
    }

    suspend fun addCustomRule(keyword: String, category: String, type: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        ruleDao.insert(
            CategoryRuleEntity(
                keyword = clean,
                category = category,
                type = type,
                isBuiltIn = false,
                priority = 10
            )
        )
    }

    suspend fun deleteRule(rule: CategoryRuleEntity) {
        ruleDao.delete(rule)
    }

    suspend fun clearCaptureLogs() {
        logDao.clearAll()
    }

    suspend fun exportCsv(): String {
        val txs = txDao.getAllOnce()
        return BackupCodec.exportCsv(txs)
    }

    suspend fun exportJson(): String {
        val txs = txDao.getAllOnce()
        val customRules = ruleDao.getAllOnce().filter { !it.isBuiltIn }
        val payload = BackupPayload(
            transactions = txs,
            customRules = customRules,
            skin = preferences.settings.value.skin,
            exportedAtMillis = System.currentTimeMillis()
        )
        return BackupCodec.exportJson(payload)
    }

    suspend fun importJson(jsonText: String): Pair<Int, Int> {
        val payload = BackupCodec.importJson(jsonText)
        val existing = txDao.getAllOnce()
        val existingKeys = existing.map {
            "${it.timestampMillis}_${it.amountCents}_${it.type}_${it.channel}_${it.merchant}"
        }.toHashSet()

        var importedTxCount = 0
        for (tx in payload.transactions) {
            val key = "${tx.timestampMillis}_${tx.amountCents}_${tx.type}_${tx.channel}_${tx.merchant}"
            if (key !in existingKeys) {
                txDao.insert(tx.copy(id = 0L, source = RecordSource.IMPORTED))
                existingKeys.add(key)
                importedTxCount++
            }
        }

        var importedRuleCount = 0
        if (payload.customRules.isNotEmpty()) {
            val customToInsert = payload.customRules.map {
                it.copy(id = 0L, isBuiltIn = false, priority = 10)
            }
            ruleDao.insertAll(customToInsert)
            importedRuleCount = customToInsert.size
        }

        payload.skin?.let { importedSkin ->
            preferences.update { cur ->
                // Preserve local absolute file paths on this device while restoring colors/names/preset
                cur.copy(
                    skin = importedSkin.copy(
                        wallpaperPath = cur.skin.wallpaperPath,
                        customAvatarPath = cur.skin.customAvatarPath
                    )
                )
            }
        }
        return importedTxCount to importedRuleCount
    }

    suspend fun processAutoNotification(
        packageName: String,
        title: String,
        text: String
    ) {
        val settings = preferences.settings.value
        if (!settings.autoNotificationEnabled) return

        val outcome = PaymentParser.parseNotification(
            packageName = packageName,
            title = title,
            text = text,
            ignoreZeroAmount = settings.ignoreZeroAmount,
            ignoreInternalTransfer = settings.ignoreInternalTransfer
        )
        handleParseOutcome(
            outcome = outcome,
            logSource = "NOTIFICATION",
            recordSource = RecordSource.AUTO_NOTIFICATION,
            packageName = packageName,
            rawTitle = title,
            rawText = text,
            settings = settings
        )
    }

    suspend fun processAutoAccessibility(
        packageName: String,
        screenLines: List<String>
    ) {
        val settings = preferences.settings.value
        if (!settings.autoAccessibilityEnabled) return

        val outcome = PaymentParser.parseAccessibilityScreen(
            packageName = packageName,
            screenLines = screenLines,
            ignoreZeroAmount = settings.ignoreZeroAmount,
            ignoreInternalTransfer = settings.ignoreInternalTransfer
        )
        // Avoid spamming debug logs for non-payment screens in accessibility mode
        if (outcome is ParseOutcome.Unmatched && outcome.reason == "非支付完成页面") {
            return
        }
        handleParseOutcome(
            outcome = outcome,
            logSource = "ACCESSIBILITY",
            recordSource = RecordSource.AUTO_ACCESSIBILITY,
            packageName = packageName,
            rawTitle = "支付结果页",
            rawText = screenLines.take(8).joinToString(" | "),
            settings = settings
        )
    }

    suspend fun testSandboxParse(
        packageName: String,
        title: String,
        text: String
    ): Pair<ParseOutcome, String?> {
        val settings = preferences.settings.value
        val outcome = PaymentParser.parseNotification(
            packageName = packageName,
            title = title,
            text = text,
            ignoreZeroAmount = settings.ignoreZeroAmount,
            ignoreInternalTransfer = settings.ignoreInternalTransfer
        )
        val matchedCategory = if (outcome is ParseOutcome.Matched) {
            val rules = ruleDao.getAllOnce().ifEmpty { CategoryClassifier.defaultBuiltInRules }
            CategoryClassifier.classify(
                merchant = outcome.payment.merchant,
                rawText = "$title $text",
                type = outcome.payment.type,
                rules = rules
            )
        } else {
            null
        }
        return outcome to matchedCategory
    }

    private suspend fun handleParseOutcome(
        outcome: ParseOutcome,
        logSource: String,
        recordSource: String,
        packageName: String,
        rawTitle: String,
        rawText: String,
        settings: LedgerSettings
    ) {
        when (outcome) {
            is ParseOutcome.Ignored -> {
                // Don't flood log with normal WeChat chat messages
                if (!outcome.reason.contains("普通微信聊天")) {
                    writeLog(logSource, packageName, rawTitle, rawText, CaptureStatus.IGNORED, outcome.reason)
                }
            }
            is ParseOutcome.Unmatched -> {
                writeLog(logSource, packageName, rawTitle, rawText, CaptureStatus.UNMATCHED, outcome.reason)
            }
            is ParseOutcome.Matched -> {
                persistMatchedPayment(
                    payment = outcome.payment,
                    logSource = logSource,
                    recordSource = recordSource,
                    packageName = packageName,
                    rawTitle = rawTitle,
                    rawText = rawText,
                    settings = settings
                )
            }
        }
    }

    private suspend fun persistMatchedPayment(
        payment: ParsedPayment,
        logSource: String,
        recordSource: String,
        packageName: String,
        rawTitle: String,
        rawText: String,
        settings: LedgerSettings
    ) {
        val now = System.currentTimeMillis()
        val windowSec = settings.dedupWindowSeconds.coerceIn(5, 120)

        if (duplicateGuard.isMemoryDuplicate(payment.channel, payment.type, payment.amountCents, now, windowSec)) {
            writeLog(
                logSource, packageName, rawTitle, rawText,
                CaptureStatus.DUPLICATE,
                "内存去重拦截（${windowSec}秒内同笔 ${MoneyFormat.formatYuanSymbol(payment.amountCents)}）"
            )
            return
        }

        val recentDb = txDao.findRecentMatches(
            channel = payment.channel,
            type = payment.type,
            amountCents = payment.amountCents,
            sinceMillis = now - windowSec * 1000L
        )
        if (duplicateGuard.isDatabaseDuplicate(recentDb, now, windowSec)) {
            duplicateGuard.markSeen(payment.channel, payment.type, payment.amountCents, now)
            writeLog(
                logSource, packageName, rawTitle, rawText,
                CaptureStatus.DUPLICATE,
                "数据库去重拦截（${windowSec}秒内已入账）"
            )
            return
        }

        duplicateGuard.markSeen(payment.channel, payment.type, payment.amountCents, now)

        val rules = ruleDao.getAllOnce().ifEmpty { CategoryClassifier.defaultBuiltInRules }
        val category = CategoryClassifier.classify(
            merchant = payment.merchant,
            rawText = "$rawTitle $rawText",
            type = payment.type,
            rules = rules
        )

        val entity = TransactionEntity(
            amountCents = payment.amountCents,
            type = payment.type,
            category = category,
            merchant = payment.merchant,
            note = payment.note,
            channel = payment.channel,
            source = recordSource,
            timestampMillis = now,
            rawSignature = payment.rawSignature,
            createdAtMillis = now
        )
        val newId = txDao.insert(entity)
        val saved = entity.copy(id = newId)

        writeLog(
            logSource, packageName, rawTitle, rawText,
            CaptureStatus.RECORDED,
            "已入账 ${MoneyFormat.formatYuanSymbol(saved.amountCents)} · ${saved.category} · ${saved.merchant}"
        )

        val budgetWarn = checkBudgetWarning(saved, settings)
        voiceManager.announceTransaction(saved, settings, budgetWarn)

        when (settings.autoEntryMode) {
            AutoEntryMode.SILENT_NOTIFY -> {
                LedgerNotificationHelper.notifyAutoRecorded(appContext, saved, settings, budgetWarn)
            }
            AutoEntryMode.FLOATING_CONFIRM -> {
                FloatingConfirmOverlay.showOrFallback(
                    context = appContext,
                    tx = saved,
                    settings = settings,
                    budgetWarning = budgetWarn,
                    onUndo = { txId ->
                        ioScope.launch { deleteTransactionById(txId) }
                    }
                )
            }
        }
    }

    private suspend fun checkBudgetWarning(tx: TransactionEntity, settings: LedgerSettings): Boolean {
        if (tx.type != TransactionType.EXPENSE || settings.monthlyBudgetCents <= 0L) return false
        val (start, end) = currentMonthRange()
        val spent = txDao.sumExpenseBetween(start, end)
        return spent >= (settings.monthlyBudgetCents * 85L / 100L)
    }

    private suspend fun writeLog(
        source: String,
        packageName: String,
        title: String,
        text: String,
        status: String,
        detail: String
    ) {
        logDao.insert(
            CaptureLogEntity(
                timestampMillis = System.currentTimeMillis(),
                source = source,
                packageName = packageName,
                rawTitle = title.take(80),
                rawText = text.take(240),
                status = status,
                detail = detail.take(120)
            )
        )
        logDao.trimToLatest100()
    }

    companion object {
        fun currentMonthRange(): Pair<Long, Long> {
            val cal = Calendar.getInstance()
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val start = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
            val end = cal.timeInMillis
            return start to end
        }
    }
}
