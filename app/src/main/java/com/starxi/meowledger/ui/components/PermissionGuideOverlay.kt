package com.starxi.meowledger.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.R
import com.starxi.meowledger.data.CaptureLogEntity
import com.starxi.meowledger.data.CaptureStatus
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.service.PermissionChecker
import com.starxi.meowledger.service.PermissionHealth
import com.starxi.meowledger.ui.theme.FourPointStar
import com.starxi.meowledger.ui.theme.LocalStarXiColors

fun missingCorePermissionLabels(health: PermissionHealth): List<String> = buildList {
    if (!health.notificationListenerGranted) add("通知使用权")
    if (!health.accessibilityGranted) add("无障碍服务")
    if (!health.batteryOptimizationIgnored) add("电池白名单")
}

@Composable
fun MissingPermissionBanner(
    permissionHealth: PermissionHealth,
    onOpenGuide: () -> Unit
) {
    val missing = missingCorePermissionLabels(permissionHealth)
    if (missing.isEmpty()) return

    val colors = LocalStarXiColors.current
    val radius = (colors.cardRadiusDp - 4).coerceAtLeast(10).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenGuide() },
        shape = RoundedCornerShape(radius),
        color = colors.expenseSoft.copy(alpha = 0.92f),
        border = BorderStroke(1.2.dp, colors.expense.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.expense.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = colors.expense,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "自动记账权限未开全（缺 ${missing.size} 项）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "未开启：${missing.joinToString("、")}",
                    fontSize = 11.sp,
                    color = colors.expense,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.expense)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "去开启",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun CaptureLogQuickStrip(
    logCount: Int,
    latestLog: CaptureLogEntity?,
    onOpenLogs: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val radius = (colors.cardRadiusDp - 6).coerceAtLeast(10).dp

    val statusColor = when (latestLog?.status) {
        CaptureStatus.RECORDED -> colors.wechat
        CaptureStatus.DUPLICATE -> colors.income
        CaptureStatus.IGNORED -> colors.textSecondary
        CaptureStatus.UNMATCHED -> colors.expense
        else -> colors.primary
    }
    val summaryText = when {
        latestLog == null -> "暂无记录 · 付款后可点此自查是否收到通知或页面文本"
        else -> {
            val tag = when (latestLog.status) {
                CaptureStatus.RECORDED -> "已记账"
                CaptureStatus.DUPLICATE -> "已去重"
                CaptureStatus.IGNORED -> "已忽略"
                else -> "未匹配"
            }
            "最近[$tag] ${latestLog.detail}"
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenLogs() },
        shape = RoundedCornerShape(radius),
        color = colors.card,
        border = BorderStroke(1.1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(statusColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "自动捕获日志",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primarySoft)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${logCount} 条",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                    }
                }
                Text(
                    text = summaryText,
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "查看捕获日志",
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun PermissionGuideOverlay(
    settings: LedgerSettings,
    permissionHealth: PermissionHealth,
    onRequestPostNotification: () -> Unit,
    onToggleKeepAliveForeground: (Boolean) -> Unit,
    onCompleteGuide: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalStarXiColors.current

    val coreGrantedCount = listOf(
        permissionHealth.notificationListenerGranted,
        permissionHealth.accessibilityGranted,
        permissionHealth.batteryOptimizationIgnored
    ).count { it }
    val allCoreReady = coreGrantedCount == 3
    val progress by animateFloatAsState(
        targetValue = coreGrantedCount / 3f,
        animationSpec = tween(420),
        label = "perm_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FourPointStar(color = colors.primary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "自动记账权限引导",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCompleteGuide) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭引导",
                        tint = colors.textSecondary
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                item(key = "hero") {
                    Surface(
                        shape = RoundedCornerShape(colors.cardRadiusDp.dp),
                        color = colors.card,
                        border = BorderStroke(1.3.dp, colors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(15.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(
                                        id = if (allCoreReady) R.drawable.xi_avatar_cheerful else R.drawable.xi_avatar_alert
                                    ),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(colors.primarySoft)
                                        .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (allCoreReady) "核心权限已全部就绪 ✨" else "开工前先把 3 项核心权限打开",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "星汐账本全程零联网，所有通知与支付页只在本地解析。逐项点下方按钮开启，切回来会自动刷新状态。",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                        lineHeight = 17.sp
                                    )
                                }
                            }

                            // Progress bar
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "核心就绪度",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "$coreGrantedCount / 3 项已开启",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (allCoreReady) colors.wechat else colors.primary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(colors.primarySoft)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress.coerceIn(0.06f, 1f))
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    if (allCoreReady) {
                                                        listOf(colors.wechat, colors.income)
                                                    } else {
                                                        listOf(colors.primary, colors.expense)
                                                    }
                                                )
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                if (!permissionHealth.notificationListenerGranted || !permissionHealth.accessibilityGranted) {
                    item(key = "perm_restricted_unlock") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { PermissionChecker.openAppDetailsSettings(context) },
                            shape = RoundedCornerShape((colors.cardRadiusDp - 3).coerceAtLeast(10).dp),
                            color = colors.incomeSoft.copy(alpha = 0.90f),
                            border = BorderStroke(1.2.dp, colors.income.copy(alpha = 0.50f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "✦ 权限开关变灰 / 提示「受限制的设置」？",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.income)
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "去解锁",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                                Text(
                                    text = "Android 13+ 会默认拦截非应用商店安装包的通知与无障碍权限。先尝试点一次下方开关触发提示，再点此处进「应用信息」→ 右上角 ⋮ →「允许受限制的设置」验证指纹即可解锁。（vivo 若被 i管家拦截请先在 i管家解除管控；华为/荣耀需先放行纯净模式）",
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                item(key = "perm_notif_listener") {
                    GuidePermissionCard(
                        stepLabel = "必开 1",
                        title = "通知使用权（主力识别）",
                        desc = "自动读取支付宝与微信的收付款通知，并在连上时补抓状态栏已有支付通知。",
                        granted = permissionHealth.notificationListenerGranted,
                        actionText = "去授权",
                        onClick = { PermissionChecker.openNotificationListenerSettings(context) }
                    )
                }

                item(key = "perm_accessibility") {
                    GuidePermissionCard(
                        stepLabel = "必开 2",
                        title = "无障碍服务（微信线下扫码兜底）",
                        desc = "食堂/商超微信扫码付款常不弹通知，开启后仅在微信与支付宝支付完成页读取金额与商户。",
                        granted = permissionHealth.accessibilityGranted,
                        actionText = "去开启",
                        onClick = { PermissionChecker.openAccessibilitySettings(context) }
                    )
                }

                item(key = "perm_battery") {
                    GuidePermissionCard(
                        stepLabel = "必开 3",
                        title = "忽略电池优化（后台防中断）",
                        desc = "避免系统休眠或省电策略在后台挂起通知监听与无障碍服务。",
                        granted = permissionHealth.batteryOptimizationIgnored,
                        actionText = "加白名单",
                        onClick = { PermissionChecker.openBatteryOptimizationSettings(context) }
                    )
                }

                item(key = "perm_autostart") {
                    GuidePermissionCard(
                        stepLabel = "防掉线",
                        title = "自启动与多任务加锁（防无障碍自动关）",
                        desc = "打开本应用自启动并在手机多任务卡片加锁，可大幅减少系统自动关掉无障碍。",
                        granted = false,
                        actionText = "去设置",
                        onClick = { PermissionChecker.openAutoStartSettings(context) }
                    )
                }

                item(key = "perm_post_notif") {
                    GuidePermissionCard(
                        stepLabel = "推荐",
                        title = "通知发送权限（方案 B 提醒）",
                        desc = "自动入账后弹出轻通知，支持一键改分类或撤销误记。",
                        granted = permissionHealth.postNotificationGranted,
                        actionText = "去允许",
                        onClick = onRequestPostNotification
                    )
                }

                item(key = "perm_wechat_tip") {
                    Surface(
                        shape = RoundedCornerShape((colors.cardRadiusDp - 3).coerceAtLeast(10).dp),
                        color = colors.primarySoft.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "✦ 顺手检查：微信「微信支付」服务号通知",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.primary
                            )
                            Text(
                                text = "在微信里确保「微信支付」未开启消息免打扰，抖音/小程序等第三方 App 付款时就能通过支付凭证与收银台兜底双保险记账。",
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                item(key = "perm_keep_alive") {
                    Surface(
                        shape = RoundedCornerShape((colors.cardRadiusDp - 3).coerceAtLeast(10).dp),
                        color = colors.card,
                        border = BorderStroke(1.1.dp, colors.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "常驻轻保活守护（可选）",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "保留一条静默低优先级状态栏，减少国产 ROM 清后台概率。",
                                    fontSize = 11.sp,
                                    color = colors.textSecondary
                                )
                            }
                            Switch(
                                checked = settings.keepAliveForegroundEnabled,
                                onCheckedChange = onToggleKeepAliveForeground
                            )
                        }
                    }
                }
            }

            // Sticky footer CTA
            Surface(
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onCompleteGuide,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (allCoreReady) colors.primary else colors.expense
                        )
                    ) {
                        Text(
                            text = if (allCoreReady) {
                                "✦ 全部就绪，进入星汐账本"
                            } else {
                                "先进入账本（已开 $coreGrantedCount/3，稍后可继续补开）"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidePermissionCard(
    stepLabel: String,
    title: String,
    desc: String,
    granted: Boolean,
    actionText: String,
    onClick: () -> Unit
) {
    val colors = LocalStarXiColors.current
    val radius = (colors.cardRadiusDp - 3).coerceAtLeast(10).dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(radius),
        color = colors.card,
        border = BorderStroke(
            width = if (granted) 1.1.dp else 1.3.dp,
            color = if (granted) colors.wechat.copy(alpha = 0.45f) else colors.expense.copy(alpha = 0.38f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (granted) colors.wechat else colors.expense,
                modifier = Modifier.size(22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (granted) colors.wechat.copy(alpha = 0.14f) else colors.primarySoft)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = stepLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (granted) colors.wechat else colors.primary
                        )
                    }
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                }
                Text(
                    text = desc,
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    lineHeight = 16.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (granted) colors.wechat.copy(alpha = 0.14f) else colors.primary)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (granted) "已开启" else actionText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (granted) colors.wechat else Color.White
                )
            }
        }
    }
}
