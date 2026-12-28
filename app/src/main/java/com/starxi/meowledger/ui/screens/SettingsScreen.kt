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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import com.starxi.meowledger.service.PermissionChecker
import com.starxi.meowledger.service.PermissionHealth
import com.starxi.meowledger.ui.theme.LocalStarXiColors

private val primarySwatches = listOf(
    0xFF8B7CFFL, 0xFFE87EA1L, 0xFF4BA6B8L, 0xFF6B8BFFL,
    0xFF9C6ADEL, 0xFFE68A5CL, 0xFF4CAF82L, 0xFFD96CA8L
)

private val expenseSwatches = listOf(
    0xFFF46B96L, 0xFFE05A7AL, 0xFFEF7A62L, 0xFFFF6CA8L, 0xFFE55353L
)

private val incomeSwatches = listOf(
    0xFFE5A429L, 0xFF4CA87BL, 0xFF39A87EL, 0xFF4CE3B5L, 0xFF569EFFL
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: LedgerSettings,
    permissionHealth: PermissionHealth,
    onRequestPostNotification: () -> Unit,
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
    onToggleTts: (Boolean) -> Unit,
    onChangeTtsPitch: (Float) -> Unit,
    onChangeTtsSpeed: (Float) -> Unit,
    onPreviewTts: () -> Unit,
    onPickVoiceAudio: (slot: String) -> Unit,
    onClearVoiceAudio: (slot: String) -> Unit,
    onPreviewVoiceAudio: (path: String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalStarXiColors.current

    var companionNameInput by remember(settings.skin.companionName) { mutableStateOf(settings.skin.companionName) }
    var userTitleInput by remember(settings.skin.userTitle) { mutableStateOf(settings.skin.userTitle) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Permission & Keep-Alive Health Check
        item(key = "permissions") {
            SectionCard(title = "权限与国产机保活体检") {
                PermissionRow(
                    title = "通知使用权（核心必开）",
                    desc = "读取微信/支付宝收付款通知实现静默自动记账",
                    granted = permissionHealth.notificationListenerGranted,
                    onClick = { PermissionChecker.openNotificationListenerSettings(context) }
                )
                PermissionRow(
                    title = "电池优化白名单（强烈建议）",
                    desc = "防止华为/小米/OPPO/vivo 后台杀掉自动监听服务",
                    granted = permissionHealth.batteryOptimizationIgnored,
                    onClick = { PermissionChecker.openBatteryOptimizationSettings(context) }
                )
                PermissionRow(
                    title = "通知展示权限（方案 B 轻提醒）",
                    desc = "入账后弹出带【撤销】【改分类】按钮的轻通知",
                    granted = permissionHealth.postNotificationGranted,
                    onClick = onRequestPostNotification
                )
                PermissionRow(
                    title = "无障碍服务（可选兜底）",
                    desc = "仅监听微信/支付宝支付成功页，弥补不推通知场景",
                    granted = permissionHealth.accessibilityGranted,
                    onClick = { PermissionChecker.openAccessibilitySettings(context) }
                )
                PermissionRow(
                    title = "悬浮窗权限（仅方案 A 需要）",
                    desc = "切换为 5 秒浮窗确认模式时启用",
                    granted = permissionHealth.overlayGranted,
                    onClick = { PermissionChecker.openOverlaySettings(context) }
                )
                Text(
                    text = "保活小贴士：在系统多任务界面下拉/长按「星汐账本」加一把小锁，并在应用详情开启「允许后台高耗电 / 自启动」后最稳。",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    lineHeight = 16.sp
                )
            }
        }

        // 2. Auto-Entry & General Behavior
        item(key = "behavior") {
            SectionCard(title = "自动记账与互动偏好") {
                Text("默认入账方式", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.autoEntryMode == AutoEntryMode.SILENT_NOTIFY,
                        onClick = { onSelectEntryMode(AutoEntryMode.SILENT_NOTIFY) },
                        label = { Text("方案 B：静默入账+轻通知") }
                    )
                    FilterChip(
                        selected = settings.autoEntryMode == AutoEntryMode.FLOATING_CONFIRM,
                        onClick = { onSelectEntryMode(AutoEntryMode.FLOATING_CONFIRM) },
                        label = { Text("方案 A：5秒浮窗") }
                    )
                }

                SettingSwitchRow(
                    title = "二次元陪伴模式",
                    desc = "开启看板娘情绪气泡与暖心通知文案，关闭即切极简风",
                    checked = settings.animeCompanionMode,
                    onCheckedChange = onToggleAnimeMode
                )

                SettingSwitchRow(
                    title = "过滤内部资金划转",
                    desc = "自动忽略余额宝/零钱通互转、零钱提现和充值",
                    checked = settings.ignoreInternalTransfer,
                    onCheckedChange = onToggleIgnoreTransfer
                )

                Text("深浅色模式", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.SYSTEM to "跟随系统",
                        ThemeMode.LIGHT to "浅色",
                        ThemeMode.DARK to "深色"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // 3. Custom Skin Studio
        item(key = "skin_studio") {
            SectionCard(title = "自定义皮肤工作室") {
                Text("二次元精选预设皮肤", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.primaryHex))
                                )
                                Text(
                                    text = preset.displayName,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                // Custom color swatches
                ColorSwatchPicker(
                    label = "主色调（点选自动启用自定义配色）",
                    swatches = primarySwatches,
                    selectedHex = settings.skin.effectivePrimaryHex,
                    onPick = { hex ->
                        onUpdateCustomSkin { it.copy(useCustomColors = true, customPrimaryHex = hex) }
                    }
                )
                ColorSwatchPicker(
                    label = "支出强调色",
                    swatches = expenseSwatches,
                    selectedHex = settings.skin.effectiveExpenseHex,
                    onPick = { hex ->
                        onUpdateCustomSkin { it.copy(useCustomColors = true, customExpenseHex = hex) }
                    }
                )
                ColorSwatchPicker(
                    label = "收入强调色",
                    swatches = incomeSwatches,
                    selectedHex = settings.skin.effectiveIncomeHex,
                    onPick = { hex ->
                        onUpdateCustomSkin { it.copy(useCustomColors = true, customIncomeHex = hex) }
                    }
                )

                // Custom Wallpaper
                Text("背景壁纸与透明度", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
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
                    Text(
                        text = "壁纸不透明度：${(settings.skin.wallpaperAlpha * 100).toInt()}%",
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    )
                    Slider(
                        value = settings.skin.wallpaperAlpha,
                        onValueChange = { alpha ->
                            onUpdateCustomSkin { it.copy(wallpaperAlpha = alpha) }
                        },
                        valueRange = 0.08f..0.60f
                    )
                }

                // Custom Avatar & Companion Persona Naming
                Text("看板娘头像与称呼", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickAvatar, modifier = Modifier.weight(1f)) {
                        Text(if (settings.skin.customAvatarPath.isBlank()) "导入自定义头像" else "更换自定义头像", fontSize = 12.sp)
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

        // 4. Voice Center (Offline TTS + Custom Voice Packs)
        item(key = "voice_center") {
            SectionCard(title = "语音播报与自定义语音包") {
                SettingSwitchRow(
                    title = "本地离线 TTS 记账播报",
                    desc = "自动或手动记账后，用手机离线语音播报金额和分类",
                    checked = settings.voice.ttsEnabled,
                    onCheckedChange = onToggleTts
                )
                Text(
                    text = "音调（越靠右越偏清脆二次元声线）：${String.format("%.2f", settings.voice.ttsPitch)}",
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
                Slider(
                    value = settings.voice.ttsPitch,
                    onValueChange = onChangeTtsPitch,
                    valueRange = 0.75f..1.60f
                )
                Text(
                    text = "语速：${String.format("%.2f", settings.voice.ttsSpeed)}",
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
                Slider(
                    value = settings.voice.ttsSpeed,
                    onValueChange = onChangeTtsSpeed,
                    valueRange = 0.75f..1.50f
                )
                OutlinedButton(onClick = onPreviewTts, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("试听当前 TTS 播报效果")
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "专属角色语音包（导入本地 mp3/wav/ogg，触发时优先于 TTS 播放）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )

                VoiceSlotRow(
                    label = "支出记账语音",
                    path = settings.voice.customExpenseAudioPath,
                    onImport = { onPickVoiceAudio("expense") },
                    onPreview = { onPreviewVoiceAudio(settings.voice.customExpenseAudioPath) },
                    onClear = { onClearVoiceAudio("expense") }
                )
                VoiceSlotRow(
                    label = "收入回血语音",
                    path = settings.voice.customIncomeAudioPath,
                    onImport = { onPickVoiceAudio("income") },
                    onPreview = { onPreviewVoiceAudio(settings.voice.customIncomeAudioPath) },
                    onClear = { onClearVoiceAudio("income") }
                )
                VoiceSlotRow(
                    label = "预算预警语音（≥85%）",
                    path = settings.voice.customBudgetAlertAudioPath,
                    onImport = { onPickVoiceAudio("alert") },
                    onPreview = { onPreviewVoiceAudio(settings.voice.customBudgetAlertAudioPath) },
                    onClear = { onClearVoiceAudio("alert") }
                )
            }
        }

        // 5. Offline Backup & Privacy
        item(key = "backup") {
            SectionCard(title = "本地离线备份与导出") {
                Button(
                    onClick = onExportCsv,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                ) {
                    Text("导出 CSV 表格（Excel 直接打开）")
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
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "隐私铁律：星汐账本在 Android 清单中彻底移除了 INTERNET 网络权限，所有账单、皮肤图片与语音文件 100% 留存在本机，绝不上传。",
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
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(desc, fontSize = 11.sp, color = colors.textSecondary)
        }
        Text(
            text = if (granted) "已开启" else "去授权",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (granted) colors.wechat else colors.primary
        )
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
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(desc, fontSize = 11.sp, color = colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ColorSwatchPicker(
    label: String,
    swatches: List<Long>,
    selectedHex: Long,
    onPick: (Long) -> Unit
) {
    val colors = LocalStarXiColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 12.sp, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { hex ->
                val active = hex == selectedHex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (active) 3.dp else 1.dp,
                            color = if (active) colors.textPrimary else Color.White.copy(alpha = 0.6f),
                            shape = CircleShape
                        )
                        .clickable { onPick(hex) }
                )
            }
        }
    }
}

@Composable
private fun VoiceSlotRow(
    label: String,
    path: String,
    onImport: () -> Unit,
    onPreview: () -> Unit,
    onClear: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val configured = path.isNotBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.primarySoft.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(
                text = if (configured) "已导入自定义音频" else "未导入（使用默认 TTS）",
                fontSize = 11.sp,
                color = if (configured) colors.primary else colors.textSecondary
            )
        }
        if (configured) {
            IconButton(onClick = onPreview, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "试听", tint = colors.primary)
            }
            TextButton(onClick = onClear) {
                Text("清除", fontSize = 11.sp, color = colors.expense)
            }
        }
        TextButton(onClick = onImport) {
            Text(if (configured) "更换" else "导入", fontSize = 12.sp)
        }
    }
}
