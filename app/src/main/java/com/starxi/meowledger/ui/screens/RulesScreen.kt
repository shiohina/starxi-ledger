package com.starxi.meowledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.data.CaptureLogEntity
import com.starxi.meowledger.data.CaptureStatus
import com.starxi.meowledger.data.CategoryRuleEntity
import com.starxi.meowledger.data.LedgerCategories
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.parser.PaymentParser
import com.starxi.meowledger.service.PermissionHealth
import com.starxi.meowledger.service.ServiceRuntimeSnapshot
import com.starxi.meowledger.ui.SandboxResult
import com.starxi.meowledger.ui.components.CategoryVisuals
import com.starxi.meowledger.ui.components.MissingPermissionBanner
import com.starxi.meowledger.ui.theme.FourPointStar
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LogFilter(val label: String, val status: String?) {
    ALL("全部", null),
    RECORDED("已记账", CaptureStatus.RECORDED),
    UNMATCHED("未匹配", CaptureStatus.UNMATCHED),
    IGNORED("已忽略", CaptureStatus.IGNORED),
    DUPLICATE("已去重", CaptureStatus.DUPLICATE)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(
    settings: LedgerSettings,
    permissionHealth: PermissionHealth,
    serviceRuntimeStatus: ServiceRuntimeSnapshot,
    rules: List<CategoryRuleEntity>,
    logs: List<CaptureLogEntity>,
    sandboxResult: SandboxResult?,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    onOpenPermissionGuide: () -> Unit,
    onToggleNotification: (Boolean) -> Unit,
    onToggleAccessibility: (Boolean) -> Unit,
    onToggleCmbFallback: (Boolean) -> Unit,
    onToggleDiagnosticLog: (Boolean) -> Unit,
    onRunSandbox: (packageName: String, title: String, text: String) -> Unit,
    onSimulateAutoRecord: (packageName: String, title: String, text: String) -> Unit,
    onAddCustomRule: (keyword: String, category: String, type: String) -> Unit,
    onDeleteRule: (CategoryRuleEntity) -> Unit,
    onClearLogs: () -> Unit,
    onPostMessage: (String) -> Unit
) {
    val colors = LocalStarXiColors.current
    val clipboard = LocalClipboardManager.current

    var sandboxPkg by remember { mutableStateOf(PaymentParser.PKG_WECHAT) }
    var sandboxTitle by remember { mutableStateOf("微信支付") }
    var sandboxText by remember { mutableStateOf("已支付¥18.50，收款方：瑞幸咖啡") }

    var newKeyword by remember { mutableStateOf("") }
    var newRuleType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var newCategory by remember { mutableStateOf("餐饮") }

    var logFilter by remember { mutableStateOf(LogFilter.ALL) }
    var expandedLogId by remember { mutableStateOf<Long?>(null) }

    val customRules = remember(rules) { rules.filter { !it.isBuiltIn } }
    val filteredLogs = remember(logs, logFilter) {
        if (logFilter.status == null) logs else logs.filter { it.status == logFilter.status }
    }
    val timeFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                FourPointStar(color = colors.primary, modifier = Modifier.size(14.dp))
                Text("自动识别与捕获日志", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
            }
        }

        item(key = "perm_banner") {
            MissingPermissionBanner(
                permissionHealth = permissionHealth,
                onOpenGuide = onOpenPermissionGuide
            )
        }

        item(key = "engines") {
            Surface(
                shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                color = colors.card,
                border = BorderStroke(1.2.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("通知栏监听（主力·含已有通知补抓）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(
                                text = if (permissionHealth.notificationListenerGranted) "权限已开启 · 运行中" else "尚未授权，点上方提示或去设置开启",
                                fontSize = 11.sp,
                                color = if (permissionHealth.notificationListenerGranted) colors.wechat else colors.expense
                            )
                        }
                        Switch(checked = settings.autoNotificationEnabled, onCheckedChange = onToggleNotification)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("支付页无障碍兜底（严格白名单）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(
                                text = if (permissionHealth.accessibilityGranted) "仅在微信/支付宝支付、转账、红包、群收款页触发" else "未开启：微信扫码/红包/群收款/第三方付款需靠它抓取",
                                fontSize = 11.sp,
                                color = if (permissionHealth.accessibilityGranted) colors.wechat else colors.expense
                            )
                        }
                        Switch(checked = settings.autoAccessibilityEnabled, onCheckedChange = onToggleAccessibility)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("银行卡与云闪付兜底（主流银行短信/App + 云闪付）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(
                                text = "本地读取云闪付与工农中建交招等主流银行动账通知，自动与微信/支付宝跨通道去重",
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        Switch(checked = settings.autoCmbFallbackEnabled, onCheckedChange = onToggleCmbFallback)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("捕获诊断模式（记录未匹配页面）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(
                                text = "默认关闭，仅记录真账与去重；排障时再临时开启",
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            )
                        }
                        Switch(checked = settings.diagnosticLogEnabled, onCheckedChange = onToggleDiagnosticLog)
                    }
                }
            }
        }

        // Live Service Heartbeat Dashboard
        item(key = "service_heartbeat") {
            val notifTime = if (serviceRuntimeStatus.lastNotificationEventMillis > 0L) {
                timeFormat.format(Date(serviceRuntimeStatus.lastNotificationEventMillis))
            } else "尚未收到事件"
            val accessTime = if (serviceRuntimeStatus.lastAccessibilityEventMillis > 0L) {
                timeFormat.format(Date(serviceRuntimeStatus.lastAccessibilityEventMillis))
            } else "尚未触发"

            Surface(
                shape = RoundedCornerShape((colors.cardRadiusDp - 4).coerceAtLeast(10).dp),
                color = colors.card,
                border = BorderStroke(1.1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("服务实时状态看板", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primarySoft.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (serviceRuntimeStatus.notificationListenerConnected) "通知监听 · 在线" else "通知监听 · 未连接",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (serviceRuntimeStatus.notificationListenerConnected) colors.wechat else colors.expense
                                )
                                Text("最近：$notifTime", fontSize = 10.sp, color = colors.textSecondary)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primarySoft.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (serviceRuntimeStatus.accessibilityConnected) "无障碍 · 在线" else "无障碍 · 未连接",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (serviceRuntimeStatus.accessibilityConnected) colors.wechat else colors.expense
                                )
                                Text("最近：$accessTime", fontSize = 10.sp, color = colors.textSecondary)
                            }
                        }
                    }
                    if (serviceRuntimeStatus.pendingCashierSummary.isNotBlank()) {
                        Text(
                            text = "✦ ${serviceRuntimeStatus.pendingCashierSummary}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                }
            }
        }

        // Top-level segmented bar: Capture Logs | Sandbox | Custom Rules
        item(key = "subtabs") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.card,
                border = BorderStroke(1.1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        0 to "捕获日志 (${logs.size})",
                        1 to "解析沙盒",
                        2 to "分类规则 (${customRules.size})"
                    ).forEach { (idx, label) ->
                        val active = selectedSubTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) colors.primary else Color.Transparent)
                                .clickable { onSelectSubTab(idx) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (active) Color.White else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        when (selectedSubTab) {
            0 -> {
                item(key = "log_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "显示 ${filteredLogs.size} / ${logs.size} 条（点击可展开原文或复制）",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (logs.isNotEmpty()) {
                                TextButton(onClick = onClearLogs) {
                                    Text("清空", fontSize = 12.sp)
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LogFilter.entries.forEach { f ->
                                val count = if (f.status == null) logs.size else logs.count { it.status == f.status }
                                FilterChip(
                                    selected = logFilter == f,
                                    onClick = { logFilter = f },
                                    label = { Text("${f.label} ($count)", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                if (filteredLogs.isEmpty()) {
                    item(key = "no_logs") {
                        Surface(
                            shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                            color = colors.card,
                            border = BorderStroke(1.2.dp, colors.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (logs.isEmpty()) "暂无自动捕获记录" else "当前筛选下没有记录",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "微信/支付宝收付款通知、以及无障碍检测到的支付相关页面都会在这里留下轨迹（含未匹配诊断原文）。如果付款后依然为空，请先点上方确认通知使用权与无障碍是否被系统关闭。",
                                    fontSize = 12.sp,
                                    color = colors.textSecondary,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                } else {
                    items(filteredLogs.take(60), key = { it.id }) { log ->
                        val expanded = expandedLogId == log.id
                        val statusColor = when (log.status) {
                            CaptureStatus.RECORDED -> colors.wechat
                            CaptureStatus.DUPLICATE -> colors.income
                            CaptureStatus.IGNORED -> colors.textSecondary
                            else -> colors.expense
                        }
                        val statusLabel = when (log.status) {
                            CaptureStatus.RECORDED -> "已记账"
                            CaptureStatus.DUPLICATE -> "已去重"
                            CaptureStatus.IGNORED -> "已忽略"
                            else -> "未匹配"
                        }
                        val sourceLabel = when (log.source) {
                            "NOTIFICATION" -> "通知监听"
                            "ACCESSIBILITY" -> "无障碍页面"
                            else -> log.source
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedLogId = if (expanded) null else log.id },
                            shape = RoundedCornerShape((colors.cardRadiusDp - 4).coerceAtLeast(8).dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, if (expanded) statusColor.copy(alpha = 0.5f) else colors.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(statusColor.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(statusLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = statusColor)
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(sourceLabel, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(timeFormat.format(Date(log.timestampMillis)), fontSize = 10.sp, color = colors.textSecondary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(log.detail, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                if (log.rawText.isNotBlank() || log.rawTitle.isNotBlank()) {
                                    Text(
                                        text = "${log.rawTitle}: ${log.rawText}",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (expanded) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = {
                                                val dump = buildString {
                                                    appendLine("[${statusLabel}][${log.source}] ${timeFormat.format(Date(log.timestampMillis))}")
                                                    appendLine("包名: ${log.packageName}")
                                                    appendLine("结论: ${log.detail}")
                                                    appendLine("标题: ${log.rawTitle}")
                                                    append("原文: ${log.rawText}")
                                                }
                                                clipboard.setText(AnnotatedString(dump))
                                                onPostMessage("已复制诊断日志到剪贴板")
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("复制诊断原文", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                item(key = "sandbox") {
                    Surface(
                        shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                        color = colors.card,
                        border = BorderStroke(1.2.dp, colors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("解析测试沙盒", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                            Text("贴入微信或支付宝通知文案测试匹配结果，也可一键模拟真实静默入账。", fontSize = 12.sp, color = colors.textSecondary)

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = {
                                    sandboxPkg = PaymentParser.PKG_WECHAT
                                    sandboxTitle = "微信支付"
                                    sandboxText = "已支付¥18.50，收款方：瑞幸咖啡"
                                }) { Text("微信奶茶", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    sandboxPkg = PaymentParser.PKG_ALIPAY
                                    sandboxTitle = "支付宝交易提醒"
                                    sandboxText = "你已向第一食堂付款12.50元（红包已抵扣1.00元）"
                                }) { Text("支付宝带红包", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    sandboxPkg = PaymentParser.PKG_ALIPAY
                                    sandboxTitle = "收款通知"
                                    sandboxText = "你已成功收款120.00元，来自小明的转账"
                                }) { Text("收款回血", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    sandboxPkg = PaymentParser.PKG_CMB
                                    sandboxTitle = "95555"
                                    sandboxText = "您账户1234于12月29日在财付通消费人民币18.80元"
                                }) { Text("招行95555", fontSize = 11.sp) }
                                OutlinedButton(onClick = {
                                    sandboxPkg = PaymentParser.PKG_ALIPAY
                                    sandboxTitle = "支付宝交易提醒"
                                    sandboxText = "你已从余额宝转出500.00元"
                                }) { Text("余额宝过滤", fontSize = 11.sp) }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = sandboxPkg == PaymentParser.PKG_WECHAT,
                                    onClick = { sandboxPkg = PaymentParser.PKG_WECHAT },
                                    label = { Text("微信") }
                                )
                                FilterChip(
                                    selected = sandboxPkg == PaymentParser.PKG_ALIPAY,
                                    onClick = { sandboxPkg = PaymentParser.PKG_ALIPAY },
                                    label = { Text("支付宝") }
                                )
                                FilterChip(
                                    selected = sandboxPkg == PaymentParser.PKG_CMB,
                                    onClick = { sandboxPkg = PaymentParser.PKG_CMB },
                                    label = { Text("招行") }
                                )
                            }

                            OutlinedTextField(
                                value = sandboxTitle,
                                onValueChange = { sandboxTitle = it },
                                label = { Text("通知标题") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = sandboxText,
                                onValueChange = { sandboxText = it },
                                label = { Text("通知正文") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onRunSandbox(sandboxPkg, sandboxTitle, sandboxText) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("仅测试解析", fontSize = 12.sp)
                                }
                                Button(
                                    onClick = { onSimulateAutoRecord(sandboxPkg, sandboxTitle, sandboxText) },
                                    modifier = Modifier.weight(1.2f),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                                ) {
                                    Text("模拟静默入账", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (sandboxResult != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sandboxResult.matched) colors.primarySoft else colors.expenseSoft)
                                        .padding(12.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = sandboxResult.statusLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sandboxResult.matched) colors.primary else colors.expense
                                        )
                                        Text(sandboxResult.detail, fontSize = 12.sp, color = colors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                item(key = "custom_rules") {
                    Surface(
                        shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                        color = colors.card,
                        border = BorderStroke(1.2.dp, colors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "自定义关键词规则（优先于内置 ${rules.count { it.isBuiltIn }} 条）",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = newRuleType == TransactionType.EXPENSE,
                                    onClick = {
                                        newRuleType = TransactionType.EXPENSE
                                        newCategory = LedgerCategories.expenseCategories.first()
                                    },
                                    label = { Text("支出") }
                                )
                                FilterChip(
                                    selected = newRuleType == TransactionType.INCOME,
                                    onClick = {
                                        newRuleType = TransactionType.INCOME
                                        newCategory = LedgerCategories.incomeCategories.first()
                                    },
                                    label = { Text("收入") }
                                )
                            }
                            OutlinedTextField(
                                value = newKeyword,
                                onValueChange = { newKeyword = it },
                                label = { Text("商户或文案关键词（如：楼下小面）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LedgerCategories.listFor(newRuleType).forEach { cat ->
                                    FilterChip(
                                        selected = newCategory == cat,
                                        onClick = { newCategory = cat },
                                        label = { Text("${CategoryVisuals.emojiFor(cat)} $cat", fontSize = 11.sp) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    if (newKeyword.isNotBlank()) {
                                        onAddCustomRule(newKeyword, newCategory, newRuleType)
                                        newKeyword = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                            ) {
                                Text("添加规则")
                            }

                            if (customRules.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    customRules.forEach { rule ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(colors.primarySoft)
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "「${rule.keyword}」→ ${CategoryVisuals.emojiFor(rule.category)} ${rule.category}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(onClick = { onDeleteRule(rule) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = colors.expense, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
