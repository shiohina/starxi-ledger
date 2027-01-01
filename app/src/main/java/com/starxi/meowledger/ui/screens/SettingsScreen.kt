package com.starxi.meowledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.data.AutoEntryMode
import com.starxi.meowledger.data.CustomSkinConfig
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.SkinPreset
import com.starxi.meowledger.data.ThemeMode
import com.starxi.meowledger.data.VoiceConfig
import com.starxi.meowledger.service.PermissionChecker
import com.starxi.meowledger.service.PermissionHealth
import com.starxi.meowledger.ui.theme.FourPointStar
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import com.starxi.meowledger.voice.VoiceFeedbackManager
import com.starxi.meowledger.voice.VoiceTemplateEngine
import java.io.File

private val primarySwatches = listOf(
    0xFF8B7CFFL, 0xFFE87EA1L, 0xFF3FA7BAL, 0xFFA58BFFL,
    0xFFD99142L, 0xFFD8566AL, 0xFF5D8BF4L, 0xFF4CAF82L
)
private val expenseSwatches = listOf(
    0xFFF46B96L, 0xFFE05478L, 0xFFEF785EL, 0xFFFF66A6L, 0xFFE6685CL, 0xFFC93B52L
)
private val incomeSwatches = listOf(
    0xFFE5A429L, 0xFF43A878L, 0xFF35A87DL, 0xFF49E2B3L, 0xFF5DA664L, 0xFF569EFFL
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: LedgerSettings,
    permissionHealth: PermissionHealth,
    availableVoices: List<VoiceFeedbackManager.VoiceOption>,
    onOpenPermissionGuide: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onToggleKeepAliveForeground: (Boolean) -> Unit,
    onSelectEntryMode: (AutoEntryMode) -> Unit,
    onToggleAnimeMode: (Boolean) -> Unit,
    onToggleIgnoreTransfer: (Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectSkinPreset: (SkinPreset) -> Unit,
    onUpdateCustomSkin: ((CustomSkinConfig) -> CustomSkinConfig) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit,
    onUpdateVoiceConfig: ((VoiceConfig) -> VoiceConfig) -> Unit,
    onRefreshVoices: () -> Unit,
    onPreviewTts: () -> Unit,
    onAddVoiceAudio: (slot: String) -> Unit,
    onRemoveVoiceAudio: (slot: String, path: String) -> Unit,
    onPreviewVoiceAudio: (path: String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalStarXiColors.current

    var companionNameInput by remember(settings.skin.companionName) { mutableStateOf(settings.skin.companionName) }
    var userTitleInput by remember(settings.skin.userTitle) { mutableStateOf(settings.skin.userTitle) }
    var hexPrimaryInput by remember(settings.skin.effectivePrimaryHex) {
        mutableStateOf(colorLongToHex(settings.skin.effectivePrimaryHex))
    }
    var hexExpenseInput by remember(settings.skin.effectiveExpenseHex) {
        mutableStateOf(colorLongToHex(settings.skin.effectiveExpenseHex))
    }
    var hexIncomeInput by remember(settings.skin.effectiveIncomeHex) {
        mutableStateOf(colorLongToHex(settings.skin.effectiveIncomeHex))
    }
    var templateInput by remember(settings.voice.customTemplate) { mutableStateOf(settings.voice.customTemplate) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 12.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        item(key = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                FourPointStar(color = colors.primary, modifier = Modifier.size(14.dp))
                Text("皮肤、语音与保活", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
            }
        }

        // 1. Clean Background Keep-Alive & Permissions (No lecturing copy)
        item(key = "keep_alive") {
            SectionCard(title = "后台保活与权限") {
                OutlinedButton(
                    onClick = onOpenPermissionGuide,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("✦ 打开逐项权限配置向导", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (!permissionHealth.notificationListenerGranted || !permissionHealth.accessibilityGranted) {
                    PermissionRow(
                        title = "开关变灰 / 受限制的设置解锁",
                        desc = "Android 13+ 侧载需进应用信息 → 右上角 ⋮ → 允许受限制的设置（vivo 可在 i管家解除管控）",
                        granted = false,
                        onClick = { PermissionChecker.openAppDetailsSettings(context) }
                    )
                }
                PermissionRow(
                    title = "通知栏读取权限",
                    desc = "自动识别微信与支付宝收付款通知",
                    granted = permissionHealth.notificationListenerGranted,
                    onClick = { PermissionChecker.openNotificationListenerSettings(context) }
                )
                PermissionRow(
                    title = "电池优化白名单",
                    desc = "减少系统休眠导致的后台监听中断",
                    granted = permissionHealth.batteryOptimizationIgnored,
                    onClick = { PermissionChecker.openBatteryOptimizationSettings(context) }
                )
                SettingSwitchRow(
                    title = "常驻轻保活守护（前台服务）",
                    desc = "保留一条静默状态栏，配合断连自动重连稳住后台",
                    checked = settings.keepAliveForegroundEnabled,
                    onCheckedChange = onToggleKeepAliveForeground
                )
                PermissionRow(
                    title = "通知展示权限",
                    desc = "方案 B 静默入账后弹出带撤销/改分类按钮的轻提醒",
                    granted = permissionHealth.postNotificationGranted,
                    onClick = onRequestPostNotification
                )
                PermissionRow(
                    title = "支付页无障碍兜底",
                    desc = "可选：仅在微信/支付宝支付完成页补充识别",
                    granted = permissionHealth.accessibilityGranted,
                    onClick = { PermissionChecker.openAccessibilitySettings(context) }
                )
                PermissionRow(
                    title = "自启动与后台加锁（防无障碍自动关）",
                    desc = "允许后台自启动并在多任务页锁定本应用，减少系统强杀",
                    granted = false,
                    onClick = { PermissionChecker.openAutoStartSettings(context) }
                )
                if (settings.autoEntryMode == AutoEntryMode.FLOATING_CONFIRM) {
                    PermissionRow(
                        title = "悬浮窗权限",
                        desc = "方案 A 弹出 5 秒确认浮窗时使用",
                        granted = permissionHealth.overlayGranted,
                        onClick = { PermissionChecker.openOverlaySettings(context) }
                    )
                }
            }
        }

        // 2. Auto-Entry & General Preferences
        item(key = "behavior") {
            SectionCard(title = "记账方式与基础偏好") {
                Text("默认入账方式", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.autoEntryMode == AutoEntryMode.SILENT_NOTIFY,
                        onClick = { onSelectEntryMode(AutoEntryMode.SILENT_NOTIFY) },
                        label = { Text("方案 B：静默入账+轻通知", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = settings.autoEntryMode == AutoEntryMode.FLOATING_CONFIRM,
                        onClick = { onSelectEntryMode(AutoEntryMode.FLOATING_CONFIRM) },
                        label = { Text("方案 A：5秒浮窗", fontSize = 11.sp) }
                    )
                }
                SettingSwitchRow(
                    title = "二次元陪伴模式",
                    desc = "展示星汐立绘舞台、漫画气泡与暖心通知文案",
                    checked = settings.animeCompanionMode,
                    onCheckedChange = onToggleAnimeMode
                )
                SettingSwitchRow(
                    title = "过滤内部资金划转",
                    desc = "自动忽略余额宝/零钱通互转、零钱提现与充值",
                    checked = settings.ignoreInternalTransfer,
                    onCheckedChange = onToggleIgnoreTransfer
                )
                Text("深浅色模式", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.SYSTEM to "跟随系统",
                        ThemeMode.LIGHT to "浅色",
                        ThemeMode.DARK to "深色"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // 3. Rich Custom Skin Studio (6 presets + HEX + Glass + Corner + Font + Stardust + Blurred Wallpaper + Avatar; NO skin export/import)
        item(key = "skin_studio") {
            SectionCard(title = "二次元自定义皮肤工作室") {
                Text("精选二次元主题（6 套）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkinPreset.entries.forEach { preset ->
                        val selected = !settings.skin.useCustomColors && settings.skin.presetId == preset.id
                        Surface(
                            modifier = Modifier.clickable { onSelectSkinPreset(preset) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) Color(preset.primaryHex).copy(alpha = 0.16f) else Color.Transparent,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Color(preset.primaryHex) else colors.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(preset.primaryHex)))
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(preset.expenseHex)))
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(preset.incomeHex)))
                                }
                                Column {
                                    Text(
                                        text = preset.displayName,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(preset.tagline, fontSize = 9.sp, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                // Custom color swatches + HEX inputs
                ColorSwatchWithHex(
                    label = "主色调",
                    swatches = primarySwatches,
                    selectedHex = settings.skin.effectivePrimaryHex,
                    hexText = hexPrimaryInput,
                    onHexChange = { raw ->
                        hexPrimaryInput = raw
                        parseHexColor(raw)?.let { c ->
                            onUpdateCustomSkin { it.copy(useCustomColors = true, customPrimaryHex = c) }
                        }
                    },
                    onPickSwatch = { c ->
                        hexPrimaryInput = colorLongToHex(c)
                        onUpdateCustomSkin { it.copy(useCustomColors = true, customPrimaryHex = c) }
                    }
                )
                ColorSwatchWithHex(
                    label = "支出强调色",
                    swatches = expenseSwatches,
                    selectedHex = settings.skin.effectiveExpenseHex,
                    hexText = hexExpenseInput,
                    onHexChange = { raw ->
                        hexExpenseInput = raw
                        parseHexColor(raw)?.let { c ->
                            onUpdateCustomSkin { it.copy(useCustomColors = true, customExpenseHex = c) }
                        }
                    },
                    onPickSwatch = { c ->
                        hexExpenseInput = colorLongToHex(c)
                        onUpdateCustomSkin { it.copy(useCustomColors = true, customExpenseHex = c) }
                    }
                )
                ColorSwatchWithHex(
                    label = "收入强调色",
                    swatches = incomeSwatches,
                    selectedHex = settings.skin.effectiveIncomeHex,
                    hexText = hexIncomeInput,
                    onHexChange = { raw ->
                        hexIncomeInput = raw
                        parseHexColor(raw)?.let { c ->
                            onUpdateCustomSkin { it.copy(useCustomColors = true, customIncomeHex = c) }
                        }
                    },
                    onPickSwatch = { c ->
                        hexIncomeInput = colorLongToHex(c)
                        onUpdateCustomSkin { it.copy(useCustomColors = true, customIncomeHex = c) }
                    }
                )

                // Glass card opacity
                SliderRow(
                    label = "卡片毛玻璃不透明度",
                    valueText = "${(settings.skin.cardAlpha * 100).toInt()}%",
                    value = settings.skin.cardAlpha,
                    range = 0.20f..1.0f,
                    onValueChange = { v -> onUpdateCustomSkin { it.copy(cardAlpha = v) } }
                )

                // Corner radius styles
                Text("卡片圆角风格", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        24 to "软萌大圆角",
                        16 to "轻手账微圆",
                        8 to "锐利终端风"
                    ).forEach { (rad, label) ->
                        FilterChip(
                            selected = settings.skin.cornerRadiusDp == rad,
                            onClick = { onUpdateCustomSkin { it.copy(cornerRadiusDp = rad) } },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                // Font scale
                SliderRow(
                    label = "字号缩放",
                    valueText = "${(settings.skin.fontScale * 100).toInt()}%",
                    value = settings.skin.fontScale,
                    range = 0.90f..1.15f,
                    onValueChange = { v -> onUpdateCustomSkin { it.copy(fontScale = v) } }
                )

                // Stardust particles toggle
                SettingSwitchRow(
                    title = "飘浮四芒星尘背景",
                    desc = "背景缓慢飘浮闪烁星尘粒子",
                    checked = settings.skin.stardustEnabled,
                    onCheckedChange = { on -> onUpdateCustomSkin { it.copy(stardustEnabled = on) } }
                )

                // Wallpaper + opacity + Gaussian blur
                Text("背景壁纸、透明度与高斯模糊", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickWallpaper, modifier = Modifier.weight(1f)) {
                        Text(if (settings.skin.wallpaperPath.isBlank()) "从相册选壁纸" else "更换壁纸", fontSize = 12.sp)
                    }
                    if (settings.skin.wallpaperPath.isNotBlank()) {
                        TextButton(onClick = onClearWallpaper) {
                            Text("恢复纯色", fontSize = 12.sp, color = colors.expense)
                        }
                    }
                }
                if (settings.skin.wallpaperPath.isNotBlank()) {
                    SliderRow(
                        label = "壁纸可见度",
                        valueText = "${(settings.skin.wallpaperAlpha * 100).toInt()}%",
                        value = settings.skin.wallpaperAlpha,
                        range = 0.15f..1.0f,
                        onValueChange = { v -> onUpdateCustomSkin { it.copy(wallpaperAlpha = v) } }
                    )
                    SliderRow(
                        label = "壁纸高斯模糊（0dp 为清晰原图）",
                        valueText = "${settings.skin.wallpaperBlurDp.toInt()}dp",
                        value = settings.skin.wallpaperBlurDp,
                        range = 0f..16f,
                        onValueChange = { v -> onUpdateCustomSkin { it.copy(wallpaperBlurDp = v) } }
                    )
                }

                // Avatar & companion naming
                Text("看板娘立绘与称呼", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickAvatar, modifier = Modifier.weight(1f)) {
                        Text(if (settings.skin.customAvatarPath.isBlank()) "换自定义立绘/头像" else "更换头像", fontSize = 12.sp)
                    }
                    if (settings.skin.customAvatarPath.isNotBlank()) {
                        TextButton(onClick = onClearAvatar) {
                            Text("恢复默认小汐", fontSize = 12.sp, color = colors.primary)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = companionNameInput,
                        onValueChange = {
                            companionNameInput = it
                            onUpdateCustomSkin { s -> s.copy(companionName = it.take(8)) }
                        },
                        label = { Text("看板娘名字") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = userTitleInput,
                        onValueChange = {
                            userTitleInput = it
                            onUpdateCustomSkin { s -> s.copy(userTitle = it.take(8)) }
                        },
                        label = { Text("对你的称呼") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }

        // 4. Enhanced Voice Workbench
        item(key = "voice_workbench") {
            SectionCard(title = "语音播报工作台") {
                SettingSwitchRow(
                    title = "开启离线语音播报",
                    desc = "使用本机离线 TTS 引擎播报，不联网、不上传语音",
                    checked = settings.voice.ttsEnabled,
                    onCheckedChange = { on -> onUpdateVoiceConfig { it.copy(ttsEnabled = on) } }
                )

                // System installed Chinese voices selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "本机中文离线音色（${availableVoices.size} 个可用）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onRefreshVoices, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新音色", tint = colors.primary, modifier = Modifier.size(16.dp))
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = settings.voice.voiceName.isBlank(),
                        onClick = { onUpdateVoiceConfig { it.copy(voiceName = "") } },
                        label = { Text("系统默认中文音色", fontSize = 11.sp) }
                    )
                    availableVoices.take(8).forEach { opt ->
                        FilterChip(
                            selected = settings.voice.voiceName == opt.name,
                            onClick = { onUpdateVoiceConfig { it.copy(voiceName = opt.name) } },
                            label = { Text(opt.label, fontSize = 11.sp) }
                        )
                    }
                }

                SliderRow(
                    label = "独立播报音量",
                    valueText = "${(settings.voice.volume * 100).toInt()}%",
                    value = settings.voice.volume,
                    range = 0.1f..1.0f,
                    onValueChange = { v -> onUpdateVoiceConfig { it.copy(volume = v) } }
                )
                SliderRow(
                    label = "声线音调（越靠右越清脆二次元）",
                    valueText = String.format("%.2f", settings.voice.ttsPitch),
                    value = settings.voice.ttsPitch,
                    range = 0.75f..1.60f,
                    onValueChange = { v -> onUpdateVoiceConfig { it.copy(ttsPitch = v) } }
                )
                SliderRow(
                    label = "播报语速",
                    valueText = String.format("%.2f", settings.voice.ttsSpeed),
                    value = settings.voice.ttsSpeed,
                    range = 0.75f..1.50f,
                    onValueChange = { v -> onUpdateVoiceConfig { it.copy(ttsSpeed = v) } }
                )

                Text("触发播报场景", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = settings.voice.triggerAuto,
                        onClick = { onUpdateVoiceConfig { it.copy(triggerAuto = !it.triggerAuto) } },
                        label = { Text("自动记账", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = settings.voice.triggerManual,
                        onClick = { onUpdateVoiceConfig { it.copy(triggerManual = !it.triggerManual) } },
                        label = { Text("手动记账", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = settings.voice.onlyExpense,
                        onClick = { onUpdateVoiceConfig { it.copy(onlyExpense = !it.onlyExpense) } },
                        label = { Text("仅支出播报", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = settings.voice.triggerBudgetAlert,
                        onClick = { onUpdateVoiceConfig { it.copy(triggerBudgetAlert = !it.triggerBudgetAlert) } },
                        label = { Text("预算≥85%预警", fontSize = 11.sp) }
                    )
                }

                SettingSwitchRow(
                    title = "夜间免打扰静音时段",
                    desc = "${settings.voice.quietStartHour}:00 – 0${settings.voice.quietEndHour}:00 自动静音，半夜扣费不吓人",
                    checked = settings.voice.quietHoursEnabled,
                    onCheckedChange = { on -> onUpdateVoiceConfig { it.copy(quietHoursEnabled = on) } }
                )

                Text("二次元播报台词风格 & 自定义模板", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "catgirl" to "元气猫娘",
                        "tsundere" to "傲娇管家",
                        "minimal" to "极简播报"
                    ).forEach { (styleKey, label) ->
                        FilterChip(
                            selected = settings.voice.templateStyle == styleKey,
                            onClick = {
                                val preset = VoiceTemplateEngine.presetTemplate(styleKey)
                                templateInput = preset
                                onUpdateVoiceConfig { it.copy(templateStyle = styleKey, customTemplate = preset) }
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = templateInput,
                    onValueChange = { raw ->
                        templateInput = raw
                        onUpdateVoiceConfig { it.copy(templateStyle = "custom", customTemplate = raw) }
                    },
                    label = { Text("播报模板（支持 {看板娘}{称呼}{渠道}{金额}{分类}{商户}）") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = onPreviewTts,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("立即试听当前播报效果", fontWeight = FontWeight.Bold)
                }

                // Multi-clip Role Voice Pack (clearly explained!)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.primarySoft.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("🎧 角色原声语音包（替代机械 TTS）", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        Text(
                            text = "导入手机本地 .mp3 / .wav 角色音频（如动漫游戏原声或 AI 汐语音），触发记账时直接播放原声；每个场景支持导入多条并随机轮播。",
                            fontSize = 11.sp,
                            color = colors.textSecondary,
                            lineHeight = 16.sp
                        )

                        MultiAudioSlot(
                            title = "支出记账语音",
                            tint = colors.primary,
                            paths = settings.voice.expenseAudioPaths,
                            onAdd = { onAddVoiceAudio("expense") },
                            onPreview = onPreviewVoiceAudio,
                            onRemove = { p -> onRemoveVoiceAudio("expense", p) }
                        )
                        MultiAudioSlot(
                            title = "收入回血语音",
                            tint = colors.income,
                            paths = settings.voice.incomeAudioPaths,
                            onAdd = { onAddVoiceAudio("income") },
                            onPreview = onPreviewVoiceAudio,
                            onRemove = { p -> onRemoveVoiceAudio("income", p) }
                        )
                        MultiAudioSlot(
                            title = "预算预警语音（≥85%）",
                            tint = colors.expense,
                            paths = settings.voice.budgetAlertAudioPaths,
                            onAdd = { onAddVoiceAudio("alert") },
                            onPreview = onPreviewVoiceAudio,
                            onRemove = { p -> onRemoveVoiceAudio("alert", p) }
                        )
                    }
                }
            }
        }

        // 5. Offline Backup & Privacy
        item(key = "backup") {
            SectionCard(title = "本地离线备份与零联网声明") {
                Button(
                    onClick = onExportCsv,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("导出 CSV 表格（Excel 直接打开）", fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                        Text("导出 JSON 全量备份", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                        Text("从 JSON 恢复", fontSize = 12.sp)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primarySoft
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "隐私保证：APK 已彻底移除 INTERNET 网络权限，所有账单、壁纸与角色语音包 100% 留存本机。",
                            fontSize = 11.sp,
                            color = colors.textPrimary,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalStarXiColors.current
    Surface(
        shape = RoundedCornerShape(colors.cardRadiusDp.dp),
        color = colors.card,
        border = BorderStroke(1.2.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FourPointStar(color = colors.primary, modifier = Modifier.size(11.dp))
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
            }
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalStarXiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (granted) colors.wechat else colors.expense,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(desc, fontSize = 11.sp, color = colors.textSecondary)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background((if (granted) colors.wechat else colors.primary).copy(alpha = 0.15f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (granted) "已开启" else "去开启",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (granted) colors.wechat else colors.primary
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalStarXiColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text(desc, fontSize = 11.sp, color = colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val colors = LocalStarXiColors.current
    Column {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(label, fontSize = 12.sp, color = colors.textSecondary)
            Spacer(modifier = Modifier.weight(1f))
            Text(valueText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun ColorSwatchWithHex(
    label: String,
    swatches: List<Long>,
    selectedHex: Long,
    hexText: String,
    onHexChange: (String) -> Unit,
    onPickSwatch: (Long) -> Unit
) {
    val colors = LocalStarXiColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.weight(1f))
            OutlinedTextField(
                value = hexText,
                onValueChange = { onHexChange(it.take(7)) },
                singleLine = true,
                placeholder = { Text("#8B7CFF", fontSize = 11.sp) },
                modifier = Modifier.width(106.dp),
                shape = RoundedCornerShape(10.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { hex ->
                val active = hex == selectedHex
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (active) 2.5.dp else 1.dp,
                            color = if (active) colors.textPrimary else Color.White.copy(alpha = 0.6f),
                            shape = CircleShape
                        )
                        .clickable { onPickSwatch(hex) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiAudioSlot(
    title: String,
    tint: Color,
    paths: List<String>,
    onAdd: () -> Unit,
    onPreview: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val colors = LocalStarXiColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = "$title（${if (paths.isEmpty()) "未导入，自动回退 TTS" else "${paths.size} 条随机轮播"}）",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = tint
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            paths.forEachIndexed { idx, path ->
                val displayName = File(path).name.take(18).ifBlank { "音频${idx + 1}" }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "试听",
                            tint = tint,
                            modifier = Modifier.size(16.dp).clickable { onPreview(path) }
                        )
                        Text(displayName, fontSize = 11.sp, color = colors.textPrimary)
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "删除",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp).clickable { onRemove(path) }
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier.clickable { onAdd() },
                shape = RoundedCornerShape(99.dp),
                color = colors.card,
                border = BorderStroke(1.dp, tint.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                    Text("导入音频", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tint)
                }
            }
        }
    }
}

private fun colorLongToHex(colorLong: Long): String {
    val rgb = (colorLong and 0x00FFFFFFL)
    return String.format("#%06X", rgb)
}

private fun parseHexColor(raw: String): Long? {
    val cleaned = raw.trim().removePrefix("#")
    if (cleaned.length != 6) return null
    val rgb = cleaned.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}
