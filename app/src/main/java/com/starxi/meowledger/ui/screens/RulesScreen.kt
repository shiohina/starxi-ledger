package com.starxi.meowledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.text.font.FontWeight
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
import com.starxi.meowledger.ui.SandboxResult
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(
    settings: LedgerSettings,
    permissionHealth: PermissionHealth,
    rules: List<CategoryRuleEntity>,
    logs: List<CaptureLogEntity>,
    sandboxResult: SandboxResult?,
    onToggleNotification: (Boolean) -> Unit,
    onToggleAccessibility: (Boolean) -> Unit,
    onRunSandbox: (packageName: String, title: String, text: String) -> Unit,
    onAddCustomRule: (keyword: String, category: String, type: String) -> Unit,
    onDeleteRule: (CategoryRuleEntity) -> Unit,
    onClearLogs: () -> Unit
) {
    val colors = LocalStarXiColors.current
    var sandboxPkg by remember { mutableStateOf(PaymentParser.PKG_WECHAT) }
    var sandboxTitle by remember { mutableStateOf("微信支付") }
    var sandboxText by remember { mutableStateOf("已支付¥18.50，收款方：瑞幸咖啡") }

    var newKeyword by remember { mutableStateOf("") }
    var newRuleType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var newCategory by remember { mutableStateOf("餐饮") }

    val customRules = remember(rules) { rules.filter { !it.isBuiltIn } }
    val timeFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Engine status card
        item(key = "engines") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("自动识别引擎", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("通知栏监听（主力·最省电）", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(
                                text = if (permissionHealth.notificationListenerGranted) "系统权限已授予 · 运行中" else "尚未开启系统通知使用权，请前往设置页授权",
                                fontSize = 11.sp,
                                color = if (permissionHealth.notificationListenerGranted) colors.wechat else colors.expense
                            )
                        }
                        Switch(checked = settings.autoNotificationEnabled, onCheckedChange = onToggleNotification)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("支付页无障碍兜底（防微信漏记）", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(
                                text = if (permissionHealth.accessibilityGranted) "仅限微信/支付宝支付完成页 · 已就绪" else "可选开启，弥补微信线下扫码不推通知的情况",
                                fontSize = 11.sp,
                                color = if (permissionHealth.accessibilityGranted) colors.wechat else colors.textSecondary
                            )
                        }
                        Switch(checked = settings.autoAccessibilityEnabled, onCheckedChange = onToggleAccessibility)
                    }
                }
            }
        }

        // Parser Sandbox
        item(key = "sandbox") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("解析调试沙盒", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text("贴入微信或支付宝通知文案，立刻验证金额、商户和自动分类是否精准命中（不会写入真实账单）。", fontSize = 12.sp, color = colors.textSecondary)

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = {
                            sandboxPkg = PaymentParser.PKG_WECHAT
                            sandboxTitle = "微信支付"
                            sandboxText = "已支付¥18.50，收款方：瑞幸咖啡"
                        }) { Text("微信付款示例", fontSize = 11.sp) }
                        OutlinedButton(onClick = {
                            sandboxPkg = PaymentParser.PKG_ALIPAY
                            sandboxTitle = "支付宝交易提醒"
                            sandboxText = "你已向美团外卖付款32.80元"
                        }) { Text("支付宝支出示例", fontSize = 11.sp) }
                        OutlinedButton(onClick = {
                            sandboxPkg = PaymentParser.PKG_ALIPAY
                            sandboxTitle = "收款通知"
                            sandboxText = "你已成功收款120.00元，来自小明的转账"
                        }) { Text("收款示例", fontSize = 11.sp) }
                        OutlinedButton(onClick = {
                            sandboxPkg = PaymentParser.PKG_ALIPAY
                            sandboxTitle = "支付宝交易提醒"
                            sandboxText = "你已从余额宝转出500.00元"
                        }) { Text("内部转账过滤", fontSize = 11.sp) }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = sandboxPkg == PaymentParser.PKG_WECHAT,
                            onClick = { sandboxPkg = PaymentParser.PKG_WECHAT },
                            label = { Text("微信包名") }
                        )
                        FilterChip(
                            selected = sandboxPkg == PaymentParser.PKG_ALIPAY,
                            onClick = { sandboxPkg = PaymentParser.PKG_ALIPAY },
                            label = { Text("支付宝包名") }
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
                    Button(
                        onClick = { onRunSandbox(sandboxPkg, sandboxTitle, sandboxText) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                    ) {
                        Text("运行解析测试")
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

        // Custom Category Rules
        item(key = "custom_rules") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "自定义分类规则（高于内置 ${rules.count { it.isBuiltIn }} 条规则）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = newRuleType == TransactionType.EXPENSE,
                            onClick = {
                                newRuleType = TransactionType.EXPENSE
                                newCategory = LedgerCategories.expenseCategories.first()
                            },
                            label = { Text("支出规则") }
                        )
                        FilterChip(
                            selected = newRuleType == TransactionType.INCOME,
                            onClick = {
                                newRuleType = TransactionType.INCOME
                                newCategory = LedgerCategories.incomeCategories.first()
                            },
                            label = { Text("收入规则") }
                        )
                    }
                    OutlinedTextField(
                        value = newKeyword,
                        onValueChange = { newKeyword = it },
                        label = { Text("商户或文案关键词（如：楼下包子铺）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LedgerCategories.listFor(newRuleType).forEach { cat ->
                            FilterChip(
                                selected = newCategory == cat,
                                onClick = { newCategory = cat },
                                label = { Text(cat, fontSize = 11.sp) }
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
                        Text("添加关键词规则")
                    }

                    if (customRules.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            customRules.forEach { rule ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.primarySoft)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "「${rule.keyword}」→ ${rule.category}",
                                        fontSize = 13.sp,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onDeleteRule(rule) }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除规则",
                                            tint = colors.expense,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Capture logs header
        item(key = "log_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("最近自动捕获日志（${logs.size}）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Spacer(modifier = Modifier.weight(1f))
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClearLogs) {
                        Text("清空日志", fontSize = 12.sp)
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            item(key = "no_logs") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Text(
                        text = "暂无捕获记录。开启权限后，收到微信/支付宝付款通知时会把解析结果记在这里，方便排查。",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.fillMaxWidth().padding(14.dp)
                    )
                }
            }
        } else {
            items(logs.take(30), key = { it.id }) { log ->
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
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            Text(log.source, fontSize = 10.sp, color = colors.textSecondary)
                            Spacer(modifier = Modifier.weight(1f))
                            Text(timeFormat.format(Date(log.timestampMillis)), fontSize = 10.sp, color = colors.textSecondary)
                        }
                        Text(log.detail, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        if (log.rawText.isNotBlank()) {
                            Text(
                                text = "${log.rawTitle}: ${log.rawText}",
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}
