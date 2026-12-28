package com.starxi.meowledger

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.service.LedgerNotificationHelper
import com.starxi.meowledger.ui.MainViewModel
import com.starxi.meowledger.ui.components.TransactionEditorSheet
import com.starxi.meowledger.ui.screens.LedgerScreen
import com.starxi.meowledger.ui.screens.RulesScreen
import com.starxi.meowledger.ui.screens.SettingsScreen
import com.starxi.meowledger.ui.screens.StatsScreen
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import com.starxi.meowledger.ui.theme.StarXiTheme
import com.starxi.meowledger.ui.theme.WallpaperBackdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var pendingVoiceSlot: String = "expense"

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        vm.refreshPermissions()
    }

    private val voiceRecognizerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val text = matches?.firstOrNull().orEmpty()
            if (text.isNotBlank()) {
                vm.handleVoiceSpokenText(text)
            }
        }
    }

    private val pickWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importWallpaper(uri)
    }

    private val pickAvatarLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importCustomAvatar(uri)
    }

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importVoicePack(pendingVoiceSlot, uri)
    }

    private val exportCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) vm.exportCsvToUri(uri)
    }

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportJsonToUri(uri)
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importJsonFromUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)

        setContent {
            val settings by vm.settings.collectAsState()
            StarXiTheme(skin = settings.skin, themeMode = settings.themeMode) {
                MeowLedgerRoot(
                    vm = vm,
                    onRequestPostNotification = { requestNotificationPermissionIfNeeded() },
                    onStartVoiceEntry = { launchVoiceRecognizer() },
                    onPickWallpaper = { pickWallpaperLauncher.launch(arrayOf("image/*")) },
                    onPickAvatar = { pickAvatarLauncher.launch(arrayOf("image/*")) },
                    onPickVoiceAudio = { slot ->
                        pendingVoiceSlot = slot
                        pickAudioLauncher.launch(arrayOf("audio/*"))
                    },
                    onExportCsv = {
                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date())
                        exportCsvLauncher.launch("星汐账本_$stamp.csv")
                    },
                    onExportJson = {
                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date())
                        exportJsonLauncher.launch("星汐账本备份_$stamp.json")
                    },
                    onImportJson = {
                        importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val txId = intent?.getLongExtra(LedgerNotificationHelper.EXTRA_EDIT_TX_ID, -1L) ?: -1L
        if (txId > 0L) {
            vm.openEditSheetById(txId)
            intent?.removeExtra(LedgerNotificationHelper.EXTRA_EDIT_TX_ID)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.postMessage("当前系统版本无需额外申请通知权限")
        }
    }

    private fun launchVoiceRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "说说花销吧，例如：午饭黄焖鸡二十八块五")
        }
        runCatching {
            voiceRecognizerLauncher.launch(intent)
        }.onFailure {
            vm.postMessage("当前设备未安装系统语音识别引擎，可直接使用手动速记或输入法语音输入")
        }
    }
}

@Composable
private fun MeowLedgerRoot(
    vm: MainViewModel,
    onRequestPostNotification: () -> Unit,
    onStartVoiceEntry: () -> Unit,
    onPickWallpaper: () -> Unit,
    onPickAvatar: () -> Unit,
    onPickVoiceAudio: (String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val settings by vm.settings.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val rules by vm.rules.collectAsState()
    val logs by vm.captureLogs.collectAsState()
    val yearMonth by vm.selectedYearMonth.collectAsState()
    val permissionHealth by vm.permissionHealth.collectAsState()
    val sandboxResult by vm.sandboxResult.collectAsState()
    val snackbarMsg by vm.snackbarMessage.collectAsState()
    val showEditor by vm.showEditorSheet.collectAsState()
    val editingTx by vm.editingTransaction.collectAsState()
    val prefillTx by vm.prefillTransaction.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMsg) {
        if (snackbarMsg != null) {
            snackbarHostState.showSnackbar(snackbarMsg!!)
            vm.clearSnackbar()
        }
    }

    val tabs = remember {
        listOf(
            NavTab("明细", Icons.Rounded.ReceiptLong),
            NavTab("统计", Icons.Rounded.PieChart),
            NavTab("识别", Icons.Rounded.AutoAwesome),
            NavTab("设置", Icons.Rounded.Tune)
        )
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    WallpaperBackdrop(skin = settings.skin) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (selectedTab == 0) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = onStartVoiceEntry,
                            containerColor = colors.card,
                            contentColor = colors.primary,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "语音速记")
                        }
                        FloatingActionButton(
                            onClick = { vm.openAddSheet() },
                            containerColor = colors.primary,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "手动记一笔")
                        }
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = colors.card.copy(alpha = 0.96f),
                    tonalElevation = 0.dp
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> LedgerScreen(
                        yearMonth = yearMonth,
                        transactions = transactions,
                        settings = settings,
                        onShiftMonth = vm::shiftMonth,
                        onEditTransaction = vm::openEditSheet,
                        onUpdateBudget = vm::setMonthlyBudgetYuan
                    )
                    1 -> StatsScreen(
                        yearMonth = yearMonth,
                        transactions = transactions,
                        onShiftMonth = vm::shiftMonth
                    )
                    2 -> RulesScreen(
                        settings = settings,
                        permissionHealth = permissionHealth,
                        rules = rules,
                        logs = logs,
                        sandboxResult = sandboxResult,
                        onToggleNotification = vm::setAutoNotificationEnabled,
                        onToggleAccessibility = vm::setAutoAccessibilityEnabled,
                        onRunSandbox = vm::runSandboxTest,
                        onAddCustomRule = vm::addCustomRule,
                        onDeleteRule = vm::deleteRule,
                        onClearLogs = vm::clearLogs
                    )
                    3 -> SettingsScreen(
                        settings = settings,
                        permissionHealth = permissionHealth,
                        onRequestPostNotification = onRequestPostNotification,
                        onSelectEntryMode = vm::setAutoEntryMode,
                        onToggleAnimeMode = vm::setAnimeCompanionMode,
                        onToggleIgnoreTransfer = vm::setIgnoreInternalTransfer,
                        onSelectThemeMode = vm::setThemeMode,
                        onSelectSkinPreset = vm::selectSkinPreset,
                        onUpdateCustomSkin = vm::updateCustomSkin,
                        onPickWallpaper = onPickWallpaper,
                        onClearWallpaper = vm::clearWallpaper,
                        onPickAvatar = onPickAvatar,
                        onClearAvatar = vm::clearCustomAvatar,
                        onToggleTts = vm::setTtsEnabled,
                        onChangeTtsPitch = vm::setTtsPitch,
                        onChangeTtsSpeed = vm::setTtsSpeed,
                        onPreviewTts = vm::previewTts,
                        onPickVoiceAudio = onPickVoiceAudio,
                        onClearVoiceAudio = vm::clearVoicePack,
                        onPreviewVoiceAudio = vm::previewAudioFile,
                        onExportCsv = onExportCsv,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson
                    )
                }
            }
        }
    }

    if (showEditor) {
        TransactionEditorSheet(
            editingTx = editingTx,
            prefillTx = prefillTx,
            onDismiss = vm::closeEditorSheet,
            onRequestVoiceInput = onStartVoiceEntry,
            onSave = vm::saveTransaction,
            onDelete = if (editingTx != null) vm::deleteTransaction else null
        )
    }
}
