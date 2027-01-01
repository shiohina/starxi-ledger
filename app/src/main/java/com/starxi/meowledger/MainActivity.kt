package com.starxi.meowledger

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.starxi.meowledger.service.LedgerNotificationHelper
import com.starxi.meowledger.ui.MainViewModel
import com.starxi.meowledger.ui.components.DockNavTab
import com.starxi.meowledger.ui.components.FloatingStarlightDock
import com.starxi.meowledger.ui.components.PermissionGuideOverlay
import com.starxi.meowledger.ui.components.StarConfettiOverlay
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

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var pendingVoiceSlot: String = "expense"

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        vm.refreshPermissions()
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
        if (uri != null) vm.addVoiceAudioClip(pendingVoiceSlot, uri)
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
                    onPickWallpaper = { pickWallpaperLauncher.launch(arrayOf("image/*")) },
                    onPickAvatar = { pickAvatarLauncher.launch(arrayOf("image/*")) },
                    onAddVoiceAudio = { slot ->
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
}

@Composable
private fun MeowLedgerRoot(
    vm: MainViewModel,
    onRequestPostNotification: () -> Unit,
    onPickWallpaper: () -> Unit,
    onPickAvatar: () -> Unit,
    onAddVoiceAudio: (String) -> Unit,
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
    val serviceRuntimeStatus by vm.serviceRuntimeStatus.collectAsState()
    val availableVoices by vm.availableVoices.collectAsState()
    val sandboxResult by vm.sandboxResult.collectAsState()
    val snackbarMsg by vm.snackbarMessage.collectAsState()
    val showEditor by vm.showEditorSheet.collectAsState()
    val editingTx by vm.editingTransaction.collectAsState()
    val confettiTrigger by vm.confettiTrigger.collectAsState()
    val showPermissionGuide by vm.showPermissionGuide.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMsg) {
        if (snackbarMsg != null) {
            snackbarHostState.showSnackbar(snackbarMsg!!)
            vm.clearSnackbar()
        }
    }

    val tabs = remember {
        listOf(
            DockNavTab("明细", Icons.AutoMirrored.Rounded.ReceiptLong),
            DockNavTab("统计", Icons.Rounded.PieChart),
            DockNavTab("识别", Icons.Rounded.AutoAwesome),
            DockNavTab("设置", Icons.Rounded.Tune)
        )
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var rulesSubTab by rememberSaveable { mutableIntStateOf(0) }

    WallpaperBackdrop(skin = settings.skin) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (selectedTab == 0) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 8.dp,
                        color = Color.Transparent
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(colors.primary, colors.expense)
                                    )
                                )
                                .clickable { vm.openAddSheet() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "记一笔",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            },
            bottomBar = {
                FloatingStarlightDock(
                    tabs = tabs,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                when (selectedTab) {
                    0 -> LedgerScreen(
                        yearMonth = yearMonth,
                        transactions = transactions,
                        settings = settings,
                        permissionHealth = permissionHealth,
                        logs = logs,
                        onShiftMonth = vm::shiftMonth,
                        onEditTransaction = vm::openEditSheet,
                        onUpdateBudget = vm::setMonthlyBudgetYuan,
                        onOpenPermissionGuide = vm::openPermissionGuide,
                        onOpenCaptureLogs = {
                            rulesSubTab = 0
                            selectedTab = 2
                        }
                    )
                    1 -> StatsScreen(
                        yearMonth = yearMonth,
                        transactions = transactions,
                        onShiftMonth = vm::shiftMonth
                    )
                    2 -> RulesScreen(
                        settings = settings,
                        permissionHealth = permissionHealth,
                        serviceRuntimeStatus = serviceRuntimeStatus,
                        rules = rules,
                        logs = logs,
                        sandboxResult = sandboxResult,
                        selectedSubTab = rulesSubTab,
                        onSelectSubTab = { rulesSubTab = it },
                        onOpenPermissionGuide = vm::openPermissionGuide,
                        onToggleNotification = vm::setAutoNotificationEnabled,
                        onToggleAccessibility = vm::setAutoAccessibilityEnabled,
                        onToggleCmbFallback = vm::setAutoCmbFallbackEnabled,
                        onToggleDiagnosticLog = vm::setDiagnosticLogEnabled,
                        onRunSandbox = vm::runSandboxTest,
                        onSimulateAutoRecord = vm::simulateAutoNotification,
                        onAddCustomRule = vm::addCustomRule,
                        onDeleteRule = vm::deleteRule,
                        onClearLogs = vm::clearLogs,
                        onPostMessage = vm::postMessage
                    )
                    3 -> SettingsScreen(
                        settings = settings,
                        permissionHealth = permissionHealth,
                        availableVoices = availableVoices,
                        onOpenPermissionGuide = vm::openPermissionGuide,
                        onRequestPostNotification = onRequestPostNotification,
                        onToggleKeepAliveForeground = vm::setKeepAliveForegroundEnabled,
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
                        onUpdateVoiceConfig = vm::updateVoiceConfig,
                        onRefreshVoices = vm::refreshVoices,
                        onPreviewTts = vm::previewTts,
                        onAddVoiceAudio = onAddVoiceAudio,
                        onRemoveVoiceAudio = vm::removeVoiceAudioClip,
                        onPreviewVoiceAudio = vm::previewAudioFile,
                        onExportCsv = onExportCsv,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson
                    )
                }
            }
        }

        // Full-screen star confetti burst when adding a record
        StarConfettiOverlay(
            triggerKey = confettiTrigger,
            palette = listOf(colors.primary, colors.expense, colors.income, Color(0xFF78D5FF))
        )

        if (showPermissionGuide) {
            PermissionGuideOverlay(
                settings = settings,
                permissionHealth = permissionHealth,
                onRequestPostNotification = onRequestPostNotification,
                onToggleKeepAliveForeground = vm::setKeepAliveForegroundEnabled,
                onCompleteGuide = vm::completePermissionGuide
            )
        }
    }

    if (showEditor) {
        TransactionEditorSheet(
            editingTx = editingTx,
            onDismiss = vm::closeEditorSheet,
            onSave = vm::saveTransaction,
            onDelete = if (editingTx != null) vm::deleteTransaction else null
        )
    }
}
