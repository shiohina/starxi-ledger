package com.starxi.meowledger.data

import android.content.Context
import com.starxi.meowledger.parser.CashierDraft
import com.starxi.meowledger.parser.CategoryClassifier
import com.starxi.meowledger.parser.DuplicateGuard
import com.starxi.meowledger.parser.GroupCollectionSnapshot
import com.starxi.meowledger.parser.ParseOutcome
import com.starxi.meowledger.parser.ParsedPayment
import com.starxi.meowledger.parser.PaymentParser
import com.starxi.meowledger.service.FloatingConfirmOverlay
import com.starxi.meowledger.service.LedgerNotificationHelper
import com.starxi.meowledger.service.ServiceStatusTracker
import com.starxi.meowledger.voice.VoiceFeedbackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val persistMutex = Mutex()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val diagLogLock = Any()
    private val recentDiagScreenLogs = LinkedHashMap<String, Long>()
    private val recentRefundOffsets = LinkedHashMap<String, Long>()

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
        text: String,
        eventTimestampMillis: Long = System.currentTimeMillis(),
        isBackfill: Boolean = false
    ) {
        val settings = preferences.settings.value
        if (!settings.autoNotificationEnabled) return

        val outcome = PaymentParser.parseNotification(
            packageName = packageName,
            title = title,
            text = text,
            ignoreZeroAmount = settings.ignoreZeroAmount,
            ignoreInternalTransfer = settings.ignoreInternalTransfer,
            enableCmbFallback = settings.autoCmbFallbackEnabled
        )
        handleParseOutcome(
            outcome = outcome,
            logSource = "NOTIFICATION",
            recordSource = RecordSource.AUTO_NOTIFICATION,
            packageName = packageName,
            rawTitle = title,
            rawText = text,
            settings = settings,
            eventTimestampMillis = eventTimestampMillis,
            isBackfill = isBackfill
        )
    }

    suspend fun processAutoAccessibility(
        packageName: String,
        screenLines: List<String>,
        windowClassName: String = ""
    ): Boolean {
        val settings = preferences.settings.value
        if (!settings.autoAccessibilityEnabled) return false

        val outcome = PaymentParser.parseAccessibilityScreen(
            packageName = packageName,
            screenLines = screenLines,
            ignoreZeroAmount = settings.ignoreZeroAmount,
            ignoreInternalTransfer = settings.ignoreInternalTransfer,
            windowClassName = windowClassName
        )
        if (outcome is ParseOutcome.Unmatched &&
            (outcome.reason == "非支付完成页面" || outcome.reason == "扫码输入金额页，等待付款完成")
        ) {
            // 默认关闭诊断模式，彻底告别未匹配刷屏；仅用户开启诊断模式时写入排查日志
            if (!settings.diagnosticLogEnabled) return false

            // 过渡空壳页（无金额且文本极少，如仅「微信支付」或「返回 | 请验证指纹」）安静跳过，不刷屏
            val hasMoneyCue = screenLines.any {
                it.contains("¥") || it.contains("￥") || it.contains("元") || Regex("""\d+\.\d{2}""").containsMatchIn(it)
            }
            if (!hasMoneyCue && screenLines.size <= 3) return false

            // 带支付特征但未匹配时，按「包名 + 窗口类名」12 秒去重，避免同一页面动画帧 1 秒连刷四五条诊断日志
            if (hasAccessibilityPaymentHint(windowClassName, screenLines)) {
                val diagKey = "$packageName|${windowClassName.ifBlank { "unknown" }}"
                val now = System.currentTimeMillis()
                val shouldLog = synchronized(diagLogLock) {
                    val prev = recentDiagScreenLogs[diagKey]
                    if (prev != null && now - prev < DIAG_LOG_DEDUP_MS) {
                        false
                    } else {
                        recentDiagScreenLogs[diagKey] = now
                        while (recentDiagScreenLogs.size > 64) {
                            val eldest = recentDiagScreenLogs.keys.firstOrNull() ?: break
                            recentDiagScreenLogs.remove(eldest)
                        }
                        true
                    }
                }
                if (shouldLog) {
                    writeLog(
                        source = "ACCESSIBILITY",
                        packageName = packageName,
                        title = if (windowClassName.isNotBlank()) "无障碍诊断 · $windowClassName" else "无障碍诊断",
                        text = screenLines.take(12).joinToString(" | "),
                        status = CaptureStatus.UNMATCHED,
                        detail = "未匹配(${outcome.reason}) · ${windowClassName.ifBlank { "unknown-class" }}"
                    )
                }
            }
            return false
        }
        return handleParseOutcome(
            outcome = outcome,
            logSource = "ACCESSIBILITY",
            recordSource = RecordSource.AUTO_ACCESSIBILITY,
            packageName = packageName,
            rawTitle = windowClassName.ifBlank { "支付结果页" },
            rawText = screenLines.take(12).joinToString(" | "),
            settings = settings
        )
    }

    suspend fun processGroupCollectionSnapshot(
        snapshot: GroupCollectionSnapshot,
        packageName: String
    ): Boolean = persistMutex.withLock {
        val settings = preferences.settings.value
        if (!settings.autoAccessibilityEnabled) return@withLock false

        val now = System.currentTimeMillis()
        val (prevRecorded, lastWatermarkAt) = preferences.getGroupCollectionWatermark(snapshot.collectionKey)
        var deltaCents = snapshot.receivedCents - prevRecorded
        if (deltaCents <= 0L) return@withLock false

        // 扣减在此之前已经由「微信群收款到账通知」逐笔记入的金额，彻底杜绝通知+详情页双倍入账
        val notifLookbackSince = if (lastWatermarkAt > 0L) lastWatermarkAt else now - AA_NOTIF_LOOKBACK_MS
        val recentAaNotifs = txDao.findRecentWeChatGroupCollectionNotifIncomes(notifLookbackSince)
        var notifiedOffset = 0L
        for (tx in recentAaNotifs) {
            if (tx.amountCents > 0L && notifiedOffset + tx.amountCents <= deltaCents) {
                notifiedOffset += tx.amountCents
            }
        }
        deltaCents -= notifiedOffset
        if (deltaCents <= 0L) {
            preferences.saveGroupCollectionRecordedCents(snapshot.collectionKey, snapshot.receivedCents, now)
            return@withLock false
        }

        val merchant = if (snapshot.title.contains("群收款")) {
            snapshot.title
        } else {
            "群收款(${snapshot.title})"
        }
        val payment = ParsedPayment(
            amountCents = deltaCents,
            type = TransactionType.INCOME,
            channel = PaymentChannel.WECHAT,
            merchant = merchant.take(28),
            note = "群收款到账 · 累计已收${MoneyFormat.formatYuanSymbol(snapshot.receivedCents)}",
            rawSignature = "${PaymentChannel.WECHAT}_${TransactionType.INCOME}_${deltaCents}_${snapshot.collectionKey.take(16)}"
        )
        val recorded = persistMatchedPaymentLocked(
            payment = payment,
            logSource = "ACCESSIBILITY",
            recordSource = RecordSource.AUTO_ACCESSIBILITY,
            packageName = packageName,
            rawTitle = "微信群收款增量同步",
            rawText = snapshot.rawText,
            settings = settings,
            eventTimestampMillis = now,
            isBackfill = false
        )
        // 无论本次是新入账还是被 60s 去重拦截（说明通知已先记入），都推进累计水位线避免重复补记
        preferences.saveGroupCollectionRecordedCents(snapshot.collectionKey, snapshot.receivedCents, now)
        recorded
    }

    suspend fun processCashierFallback(draft: CashierDraft) {
        val settings = preferences.settings.value
        if (!settings.autoAccessibilityEnabled) return

        val isIncome = draft.type == TransactionType.INCOME
        val payment = ParsedPayment(
            amountCents = draft.amountCents,
            type = draft.type,
            channel = draft.channel,
            merchant = draft.merchant,
            note = if (isIncome) "转账收款自动补录" else "收银台自动补录",
            rawSignature = "${draft.channel}_${draft.type}_${draft.amountCents}_${draft.merchant.take(12).lowercase()}"
        )
        persistMatchedPayment(
            payment = payment,
            logSource = "ACCESSIBILITY",
            recordSource = RecordSource.AUTO_ACCESSIBILITY,
            packageName = draft.packageName,
            rawTitle = if (isIncome) "转账收款确认兜底" else "收银台离开兜底",
            rawText = draft.rawText,
            settings = settings,
            eventTimestampMillis = draft.capturedAtMillis,
            isBackfill = false
        )
    }

    private fun hasAccessibilityPaymentHint(windowClassName: String, screenLines: List<String>): Boolean {
        val cls = windowClassName.lowercase()
        if (listOf("wallet", "pay", "remittance", "cashier", "order", "result", "luckymoney").any { cls.contains(it) }) {
            return true
        }
        val hints = listOf("支付", "付款", "收款", "转账", "红包", "已存入", "¥", "￥")
        return screenLines.any { line -> hints.any { line.contains(it) } }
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
        settings: LedgerSettings,
        eventTimestampMillis: Long = System.currentTimeMillis(),
        isBackfill: Boolean = false
    ): Boolean {
        when (outcome) {
            is ParseOutcome.Ignored -> {
                // Don't flood log with normal WeChat chat messages, chat screens, or non-bank SMS
                if (!outcome.reason.contains("普通微信聊天") &&
                    !outcome.reason.contains("聊天窗口") &&
                    !outcome.reason.contains("非主流银行动账短信") &&
                    !outcome.reason.contains("非招行95555")
                ) {
                    writeLog(logSource, packageName, rawTitle, rawText, CaptureStatus.IGNORED, outcome.reason)
                }
                return false
            }
            is ParseOutcome.Unmatched -> {
                if (settings.diagnosticLogEnabled) {
                    writeLog(logSource, packageName, rawTitle, rawText, CaptureStatus.UNMATCHED, outcome.reason)
                }
                return false
            }
            is ParseOutcome.Matched -> {
                return persistMatchedPayment(
                    payment = outcome.payment,
                    logSource = logSource,
                    recordSource = recordSource,
                    packageName = packageName,
                    rawTitle = rawTitle,
                    rawText = rawText,
                    settings = settings,
                    eventTimestampMillis = eventTimestampMillis,
                    isBackfill = isBackfill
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
        settings: LedgerSettings,
        eventTimestampMillis: Long = System.currentTimeMillis(),
        isBackfill: Boolean = false
    ): Boolean = persistMutex.withLock {
        persistMatchedPaymentLocked(
            payment = payment,
            logSource = logSource,
            recordSource = recordSource,
            packageName = packageName,
            rawTitle = rawTitle,
            rawText = rawText,
            settings = settings,
            eventTimestampMillis = eventTimestampMillis,
            isBackfill = isBackfill
        )
    }

    private suspend fun persistMatchedPaymentLocked(
        payment: ParsedPayment,
        logSource: String,
        recordSource: String,
        packageName: String,
        rawTitle: String,
        rawText: String,
        settings: LedgerSettings,
        eventTimestampMillis: Long = System.currentTimeMillis(),
        isBackfill: Boolean = false
    ): Boolean {
        val now = System.currentTimeMillis()
        val eventTime = if (eventTimestampMillis > 0L) eventTimestampMillis else now
        val windowSec = settings.dedupWindowSeconds.coerceIn(45, 180)
        val merchantNorm = PaymentParser.normalizeMerchantForMatch(payment.merchant)

        // 全额退款自动冲销：查找最近 30 天内匹配的同金额原支出并抵消删除，避免虚增本月支出与收入
        if (payment.isRefund) {
            val offsetKey = "${payment.amountCents}_${merchantNorm.ifBlank { payment.channel }}"
            val prevOffsetAt = recentRefundOffsets[offsetKey]
            val prevGenericAt = if (merchantNorm.isNotBlank()) recentRefundOffsets["${payment.amountCents}_generic"] else null
            val recentAt = listOfNotNull(prevOffsetAt, prevGenericAt).maxOrNull()
            if (recentAt != null && now - recentAt <= CROSS_CHANNEL_WINDOW_MS) {
                writeLog(
                    logSource, packageName, rawTitle, rawText,
                    CaptureStatus.DUPLICATE,
                    "退款冲销去重拦截（90秒内已抵消同笔 ${MoneyFormat.formatYuanSymbol(payment.amountCents)}）"
                )
                return false
            }

            val candidates = txDao.findRecentExpensesByAmount(
                amountCents = payment.amountCents,
                startMillis = eventTime - REFUND_LOOKBACK_MS,
                endMillis = eventTime + 60_000L
            )
            val targetExpense = PaymentParser.pickRefundTargetExpense(payment, candidates)
            if (targetExpense != null) {
                txDao.delete(targetExpense)
                recentRefundOffsets[offsetKey] = now
                if (merchantNorm.isBlank()) {
                    recentRefundOffsets["${payment.amountCents}_generic"] = now
                }
                while (recentRefundOffsets.size > 48) {
                    val eldest = recentRefundOffsets.keys.firstOrNull() ?: break
                    recentRefundOffsets.remove(eldest)
                }
                duplicateGuard.markSeen(payment.channel, payment.type, payment.amountCents, eventTime, merchantNorm, recordSource)
                writeLog(
                    logSource, packageName, rawTitle, rawText,
                    CaptureStatus.RECORDED,
                    "退款已自动冲销原支出 · ${targetExpense.merchant} ${MoneyFormat.formatYuanSymbol(targetExpense.amountCents)}"
                )
                if (!isBackfill) {
                    LedgerNotificationHelper.notifyRefundOffset(appContext, targetExpense, settings)
                }
                return true
            }
        }

        if (!isBackfill &&
            duplicateGuard.isMemoryDuplicate(payment.channel, payment.type, payment.amountCents, eventTime, windowSec, merchantNorm, recordSource)
        ) {
            writeLog(
                logSource, packageName, rawTitle, rawText,
                CaptureStatus.DUPLICATE,
                "内存去重拦截（${windowSec}秒内同笔 ${MoneyFormat.formatYuanSymbol(payment.amountCents)}）"
            )
            return false
        }

        val startMs = if (isBackfill) eventTime - 60_000L else eventTime - windowSec * 1000L
        val endMs = if (isBackfill) eventTime + 60_000L else eventTime + windowSec * 1000L
        val recentDb = txDao.findMatchesInWindow(
            channel = payment.channel,
            type = payment.type,
            amountCents = payment.amountCents,
            startMillis = startMs,
            endMillis = endMs
        )
        val isDbDup = if (isBackfill) {
            recentDb.isNotEmpty()
        } else {
            duplicateGuard.isDatabaseDuplicate(recentDb, eventTime, windowSec, merchantNorm, recordSource)
        }
        if (isDbDup) {
            duplicateGuard.markSeen(payment.channel, payment.type, payment.amountCents, eventTime, merchantNorm, recordSource)
            writeLog(
                logSource, packageName, rawTitle, rawText,
                CaptureStatus.DUPLICATE,
                if (isBackfill) "补抓去重拦截（事件时间前后60秒内已入账）"
                else "数据库去重拦截（${windowSec}秒内已入账）"
            )
            return false
        }

        // Cross-channel dedup (±90s) between Bank fallback (CMB/BANK SMS) and WeChat/Alipay/UnionPay
        val crossMatches = txDao.findCrossChannelMatchesInWindow(
            type = payment.type,
            amountCents = payment.amountCents,
            startMillis = eventTime - CROSS_CHANNEL_WINDOW_MS,
            endMillis = eventTime + CROSS_CHANNEL_WINDOW_MS
        )
        val isPrimaryPayChannel = payment.channel == PaymentChannel.WECHAT ||
            payment.channel == PaymentChannel.ALIPAY ||
            payment.channel == PaymentChannel.UNIONPAY
        if (PaymentChannel.isBankFallback(payment.channel)) {
            if (crossMatches.any {
                    it.channel == PaymentChannel.WECHAT ||
                        it.channel == PaymentChannel.ALIPAY ||
                        it.channel == PaymentChannel.UNIONPAY
                }
            ) {
                writeLog(
                    logSource, packageName, rawTitle, rawText,
                    CaptureStatus.DUPLICATE,
                    "跨通道去重拦截（微信/支付宝/云闪付已记入同笔 ${MoneyFormat.formatYuanSymbol(payment.amountCents)}）"
                )
                return false
            }
        } else if (isPrimaryPayChannel) {
            val bankMatch = crossMatches.firstOrNull { tx ->
                PaymentChannel.isBankFallback(tx.channel) &&
                    (PaymentParser.normalizeMerchantForMatch(tx.merchant).isEmpty() ||
                        (merchantNorm.length >= 2 && PaymentParser.normalizeMerchantForMatch(tx.merchant).let {
                            it.contains(merchantNorm) || merchantNorm.contains(it)
                        }))
            }
            if (bankMatch != null) {
                val rules = ruleDao.getAllOnce().ifEmpty { CategoryClassifier.defaultBuiltInRules }
                val betterCategory = CategoryClassifier.classify(
                    merchant = payment.merchant,
                    rawText = "$rawTitle $rawText",
                    type = payment.type,
                    rules = rules
                )
                txDao.update(
                    bankMatch.copy(
                        channel = payment.channel,
                        merchant = payment.merchant,
                        category = betterCategory,
                        note = payment.note.ifBlank { bankMatch.note },
                        source = recordSource
                    )
                )
                duplicateGuard.markSeen(payment.channel, payment.type, payment.amountCents, eventTime, merchantNorm, recordSource)
                ServiceStatusTracker.setPendingCashierSummary("")
                writeLog(
                    logSource, packageName, rawTitle, rawText,
                    CaptureStatus.DUPLICATE,
                    "已合并银行兜底记录 → ${PaymentChannel.label(payment.channel)} · ${payment.merchant}"
                )
                return true
            }
        }

        duplicateGuard.markSeen(payment.channel, payment.type, payment.amountCents, eventTime, merchantNorm, recordSource)
        ServiceStatusTracker.setPendingCashierSummary("")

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
            timestampMillis = eventTime,
            rawSignature = payment.rawSignature,
            createdAtMillis = now
        )
        val newId = txDao.insert(entity)
        val saved = entity.copy(id = newId)

        writeLog(
            logSource, packageName, rawTitle, rawText,
            CaptureStatus.RECORDED,
            (if (isBackfill) "补抓入账 · " else "") +
                "已入账 ${MoneyFormat.formatYuanSymbol(saved.amountCents)} · ${saved.category} · ${saved.merchant}"
        )

        // 补抓重连时不连环语音播报/弹窗，避免一次重连补多条历史通知时集中打扰；账本与捕获日志正常可查
        if (isBackfill) return true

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
        return true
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
                rawTitle = title.take(100),
                rawText = text.take(600),
                status = status,
                detail = detail.take(160)
            )
        )
        logDao.trimToLatest100()
    }

    companion object {
        private const val DIAG_LOG_DEDUP_MS = 15_000L
        private const val CROSS_CHANNEL_WINDOW_MS = 90_000L
        private const val REFUND_LOOKBACK_MS = 30L * 24L * 60L * 60L * 1000L
        private const val AA_NOTIF_LOOKBACK_MS = 7L * 24L * 60L * 60L * 1000L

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
