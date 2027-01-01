package com.starxi.meowledger.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.starxi.meowledger.MeowLedgerApp
import com.starxi.meowledger.data.AutoEntryMode
import com.starxi.meowledger.data.CaptureLogEntity
import com.starxi.meowledger.data.CategoryRuleEntity
import com.starxi.meowledger.data.CustomSkinConfig
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.LocalAssetStorage
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.SkinPreset
import com.starxi.meowledger.data.ThemeMode
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.VoiceConfig
import com.starxi.meowledger.parser.ParseOutcome
import com.starxi.meowledger.service.KeepAliveForegroundService
import com.starxi.meowledger.service.PermissionChecker
import com.starxi.meowledger.service.PermissionHealth
import com.starxi.meowledger.service.ServiceRuntimeSnapshot
import com.starxi.meowledger.service.ServiceStatusTracker
import com.starxi.meowledger.voice.VoiceFeedbackManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class SandboxResult(
    val statusLabel: String,
    val detail: String,
    val matched: Boolean
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MeowLedgerApp
    private val repo = app.repository
    private val prefs = app.preferences

    val settings: StateFlow<LedgerSettings> = prefs.settings
    val transactions: StateFlow<List<TransactionEntity>> = repo.allTransactions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val rules: StateFlow<List<CategoryRuleEntity>> = repo.allRules.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val captureLogs: StateFlow<List<CaptureLogEntity>> = repo.recentLogs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _selectedYearMonth = MutableStateFlow(currentYearMonth())
    val selectedYearMonth: StateFlow<Pair<Int, Int>> = _selectedYearMonth.asStateFlow()

    private val _permissionHealth = MutableStateFlow(PermissionChecker.inspect(app))
    val permissionHealth: StateFlow<PermissionHealth> = _permissionHealth.asStateFlow()

    val serviceRuntimeStatus: StateFlow<ServiceRuntimeSnapshot> = ServiceStatusTracker.status

    private val _availableVoices = MutableStateFlow<List<VoiceFeedbackManager.VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceFeedbackManager.VoiceOption>> = _availableVoices.asStateFlow()

    private val _sandboxResult = MutableStateFlow<SandboxResult?>(null)
    val sandboxResult: StateFlow<SandboxResult?> = _sandboxResult.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _editingTransaction = MutableStateFlow<TransactionEntity?>(null)
    val editingTransaction: StateFlow<TransactionEntity?> = _editingTransaction.asStateFlow()

    private val _showEditorSheet = MutableStateFlow(false)
    val showEditorSheet: StateFlow<Boolean> = _showEditorSheet.asStateFlow()

    private val _confettiTrigger = MutableStateFlow(0)
    val confettiTrigger: StateFlow<Int> = _confettiTrigger.asStateFlow()

    private val _showPermissionGuide = MutableStateFlow(!prefs.settings.value.permissionGuideCompleted)
    val showPermissionGuide: StateFlow<Boolean> = _showPermissionGuide.asStateFlow()

    init {
        refreshVoices()
        if (prefs.settings.value.keepAliveForegroundEnabled) {
            KeepAliveForegroundService.start(app)
        }
    }

    fun refreshPermissions() {
        _permissionHealth.value = PermissionChecker.inspect(app)
    }

    fun openPermissionGuide() {
        refreshPermissions()
        _showPermissionGuide.value = true
    }

    fun completePermissionGuide() {
        prefs.update { it.copy(permissionGuideCompleted = true) }
        _showPermissionGuide.value = false
    }

    fun refreshVoices() {
        viewModelScope.launch {
            val first = app.voiceManager.listChineseVoices()
            if (first.isNotEmpty()) {
                _availableVoices.value = first
            } else {
                // Give TTS engine a moment to initialize on cold start
                delay(900L)
                _availableVoices.value = app.voiceManager.listChineseVoices()
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun shiftMonth(delta: Int) {
        val (y, m) = _selectedYearMonth.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        _selectedYearMonth.value = cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    fun openAddSheet() {
        _editingTransaction.value = null
        _showEditorSheet.value = true
    }

    fun openEditSheet(tx: TransactionEntity) {
        _editingTransaction.value = tx
        _showEditorSheet.value = true
    }

    fun openEditSheetById(txId: Long) {
        if (txId <= 0L) return
        viewModelScope.launch {
            val tx = repo.getTransactionById(txId)
            if (tx != null) openEditSheet(tx)
        }
    }

    fun closeEditorSheet() {
        _showEditorSheet.value = false
        _editingTransaction.value = null
    }

    fun saveTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            if (tx.id == 0L) {
                repo.addManualOrVoiceTransaction(tx, announceVoice = true)
                _confettiTrigger.value += 1
                postMessage("已记入星汐账本：${MoneyFormat.formatYuanSymbol(tx.amountCents)}（${tx.category}）")
            } else {
                repo.updateTransaction(tx)
                postMessage("账单修改已保存")
            }
            closeEditorSheet()
        }
    }

    fun deleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.deleteTransaction(tx)
            closeEditorSheet()
            postMessage("已删除该笔记录")
        }
    }

    fun addCustomRule(keyword: String, category: String, type: String) {
        viewModelScope.launch {
            repo.addCustomRule(keyword, category, type)
            postMessage("已添加规则：$keyword → $category")
        }
    }

    fun deleteRule(rule: CategoryRuleEntity) {
        viewModelScope.launch {
            repo.deleteRule(rule)
            postMessage("已删除规则：${rule.keyword}")
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repo.clearCaptureLogs()
            postMessage("调试日志已清空")
        }
    }

    fun runSandboxTest(packageName: String, title: String, text: String) {
        viewModelScope.launch {
            val (outcome, category) = repo.testSandboxParse(packageName, title, text)
            _sandboxResult.value = when (outcome) {
                is ParseOutcome.Matched -> {
                    val p = outcome.payment
                    SandboxResult(
                        statusLabel = "✦ 识别成功",
                        detail = "金额 ${MoneyFormat.formatYuanSymbol(p.amountCents)} | " +
                            "类型 ${if (p.type == "INCOME") "收入" else "支出"} | " +
                            "商户 ${p.merchant} | 自动分类 ${category ?: "其他"}",
                        matched = true
                    )
                }
                is ParseOutcome.Ignored -> SandboxResult("已过滤忽略", outcome.reason, false)
                is ParseOutcome.Unmatched -> SandboxResult("未命中规则", outcome.reason, false)
            }
        }
    }

    fun simulateAutoNotification(packageName: String, title: String, text: String) {
        viewModelScope.launch {
            runSandboxTest(packageName, title, text)
            repo.processAutoNotification(packageName, title, text)
            _confettiTrigger.value += 1
            postMessage("已触发模拟自动记账流程")
        }
    }

    // Settings & Keep-Alive
    fun setAutoNotificationEnabled(enabled: Boolean) = prefs.update { it.copy(autoNotificationEnabled = enabled) }
    fun setAutoAccessibilityEnabled(enabled: Boolean) = prefs.update { it.copy(autoAccessibilityEnabled = enabled) }
    fun setAutoCmbFallbackEnabled(enabled: Boolean) = prefs.update { it.copy(autoCmbFallbackEnabled = enabled) }
    fun setDiagnosticLogEnabled(enabled: Boolean) = prefs.update { it.copy(diagnosticLogEnabled = enabled) }
    fun setAutoEntryMode(mode: AutoEntryMode) = prefs.update { it.copy(autoEntryMode = mode) }
    fun setAnimeCompanionMode(enabled: Boolean) = prefs.update { it.copy(animeCompanionMode = enabled) }
    fun setIgnoreInternalTransfer(enabled: Boolean) = prefs.update { it.copy(ignoreInternalTransfer = enabled) }
    fun setThemeMode(mode: ThemeMode) = prefs.update { it.copy(themeMode = mode) }

    fun setKeepAliveForegroundEnabled(enabled: Boolean) {
        prefs.update { it.copy(keepAliveForegroundEnabled = enabled) }
        if (enabled) {
            KeepAliveForegroundService.start(app)
            postMessage("已开启常驻轻保活守护")
        } else {
            KeepAliveForegroundService.stop(app)
            postMessage("已关闭常驻轻保活守护")
        }
    }

    fun setMonthlyBudgetYuan(yuanText: String) {
        val cents = MoneyFormat.parseToCents(yuanText)
        if (cents == null || cents < 0L) {
            postMessage("请输入有效的预算金额")
            return
        }
        prefs.update { it.copy(monthlyBudgetCents = cents) }
        postMessage("月度星能预算已设为 ${MoneyFormat.formatYuanSymbol(cents)}")
    }

    // Skin customization
    fun selectSkinPreset(preset: SkinPreset) {
        prefs.update { cur ->
            cur.copy(
                skin = cur.skin.copy(
                    presetId = preset.id,
                    useCustomColors = false,
                    customPrimaryHex = preset.primaryHex,
                    customExpenseHex = preset.expenseHex,
                    customIncomeHex = preset.incomeHex,
                    customLightBgHex = preset.lightBgHex,
                    customDarkBgHex = preset.darkBgHex
                )
            )
        }
        postMessage("已切换皮肤：${preset.displayName}")
    }

    fun updateCustomSkin(transform: (CustomSkinConfig) -> CustomSkinConfig) {
        prefs.update { cur -> cur.copy(skin = transform(cur.skin)) }
    }

    fun importWallpaper(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = LocalAssetStorage.copyUriToPrivateFile(app, uri, "wallpaper_${System.currentTimeMillis()}.img")
            if (saved != null) {
                val old = prefs.settings.value.skin.wallpaperPath
                if (old.isNotBlank() && old != saved) LocalAssetStorage.deleteFileIfExists(old)
                prefs.update { cur ->
                    val s = cur.skin
                    cur.copy(
                        skin = s.copy(
                            wallpaperPath = saved,
                            wallpaperAlpha = if (s.wallpaperAlpha < 0.45f) 0.75f else s.wallpaperAlpha,
                            wallpaperBlurDp = if (old.isBlank() && s.wallpaperBlurDp >= 3.5f) 0f else s.wallpaperBlurDp,
                            cardAlpha = if (s.cardAlpha >= 0.82f) 0.65f else s.cardAlpha
                        )
                    )
                }
                postMessage("已应用背景壁纸，可在滑条微调可见度与卡片通透度")
            } else {
                postMessage("壁纸导入失败，请换一张图片重试")
            }
        }
    }

    fun clearWallpaper() {
        val old = prefs.settings.value.skin.wallpaperPath
        LocalAssetStorage.deleteFileIfExists(old)
        prefs.update { it.copy(skin = it.skin.copy(wallpaperPath = "")) }
        postMessage("已恢复纯色星空底")
    }

    fun importCustomAvatar(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = LocalAssetStorage.copyUriToPrivateFile(app, uri, "avatar_${System.currentTimeMillis()}.img")
            if (saved != null) {
                val old = prefs.settings.value.skin.customAvatarPath
                if (old.isNotBlank() && old != saved) LocalAssetStorage.deleteFileIfExists(old)
                prefs.update { it.copy(skin = it.skin.copy(customAvatarPath = saved)) }
                postMessage("已更换自定义看板娘头像")
            } else {
                postMessage("头像导入失败")
            }
        }
    }

    fun clearCustomAvatar() {
        val old = prefs.settings.value.skin.customAvatarPath
        LocalAssetStorage.deleteFileIfExists(old)
        prefs.update { it.copy(skin = it.skin.copy(customAvatarPath = "")) }
        postMessage("已恢复默认小汐立绘")
    }

    // Voice workbench & multi-clip voice packs
    fun updateVoiceConfig(transform: (VoiceConfig) -> VoiceConfig) {
        prefs.update { cur -> cur.copy(voice = transform(cur.voice)) }
    }

    fun previewTts() {
        app.voiceManager.previewTts(prefs.settings.value)
    }

    fun addVoiceAudioClip(slot: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = "voice_${slot}_${System.currentTimeMillis()}.audio"
            val saved = LocalAssetStorage.copyUriToPrivateFile(app, uri, fileName)
            if (saved != null) {
                prefs.update { cur ->
                    val nextVoice = when (slot) {
                        "expense" -> cur.voice.copy(expenseAudioPaths = cur.voice.expenseAudioPaths + saved)
                        "income" -> cur.voice.copy(incomeAudioPaths = cur.voice.incomeAudioPaths + saved)
                        else -> cur.voice.copy(budgetAlertAudioPaths = cur.voice.budgetAlertAudioPaths + saved)
                    }
                    cur.copy(voice = nextVoice)
                }
                postMessage("已添加角色原声语音")
            } else {
                postMessage("音频导入失败")
            }
        }
    }

    fun removeVoiceAudioClip(slot: String, path: String) {
        LocalAssetStorage.deleteFileIfExists(path)
        prefs.update { cur ->
            val nextVoice = when (slot) {
                "expense" -> cur.voice.copy(expenseAudioPaths = cur.voice.expenseAudioPaths.filterNot { it == path })
                "income" -> cur.voice.copy(incomeAudioPaths = cur.voice.incomeAudioPaths.filterNot { it == path })
                else -> cur.voice.copy(budgetAlertAudioPaths = cur.voice.budgetAlertAudioPaths.filterNot { it == path })
            }
            cur.copy(voice = nextVoice)
        }
        postMessage("已移除该条语音")
    }

    fun previewAudioFile(path: String) {
        val vol = prefs.settings.value.voice.volume
        if (!app.voiceManager.playAudioFile(path, vol)) {
            postMessage("音频文件不可读或已移除")
        }
    }

    // SAF Offline Backup Export / Import
    fun exportCsvToUri(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val csv = repo.exportCsv()
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入文件")
                }.isSuccess
            }
            postMessage(if (ok) "CSV 账单导出成功（可用 Excel 直接打开）" else "CSV 导出失败")
        }
    }

    fun exportJsonToUri(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repo.exportJson()
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入文件")
                }.isSuccess
            }
            postMessage(if (ok) "JSON 全量备份导出成功" else "JSON 备份导出失败")
        }
    }

    fun importJsonFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val jsonText = app.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("无法读取备份文件")
                    repo.importJson(jsonText)
                }
            }
            result.onSuccess { (txCount, ruleCount) ->
                postMessage("恢复完成：新增 $txCount 条账单、$ruleCount 条自定义规则")
            }.onFailure { err ->
                postMessage("备份恢复失败：${err.message ?: "格式无效"}")
            }
        }
    }

    companion object {
        fun currentYearMonth(): Pair<Int, Int> {
            val cal = Calendar.getInstance()
            return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
        }
    }
}
