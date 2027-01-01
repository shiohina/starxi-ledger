package com.starxi.meowledger.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starxi.meowledger.R
import com.starxi.meowledger.data.CustomSkinConfig
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.ui.theme.FourPointStar
import com.starxi.meowledger.ui.theme.LocalStarXiColors
import com.starxi.meowledger.ui.theme.rememberLocalImageBitmap
import kotlin.math.abs

enum class XiHeroMood {
    CHEERFUL, FOOD, ALERT, INCOME
}

@Composable
fun XiHeroStageCard(
    yearMonth: Pair<Int, Int>,
    expenseCents: Long,
    incomeCents: Long,
    budgetCents: Long,
    latestTransaction: TransactionEntity?,
    skin: CustomSkinConfig,
    animeCompanionMode: Boolean,
    onShiftMonth: (Int) -> Unit,
    onClickBudget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStarXiColors.current
    var tapIndex by remember { mutableIntStateOf(0) }
    val customAvatar = rememberLocalImageBitmap(skin.customAvatarPath)

    val balanceCents = incomeCents - expenseCents
    val budgetRatio = if (budgetCents > 0L) expenseCents.toFloat() / budgetCents.toFloat() else 0f
    val clampedProgress = budgetRatio.coerceIn(0f, 1f)
    val animProgress by animateFloatAsState(targetValue = clampedProgress, label = "energy_progress")

    val mood = when {
        budgetRatio >= 0.85f -> XiHeroMood.ALERT
        latestTransaction?.type == TransactionType.INCOME -> XiHeroMood.INCOME
        latestTransaction?.category in setOf("餐饮", "奶茶零食") -> XiHeroMood.FOOD
        else -> XiHeroMood.CHEERFUL
    }

    val companion = skin.companionName.ifBlank { "汐" }
    val userTitle = skin.userTitle.ifBlank { "主人" }

    val messages = remember(mood, expenseCents, budgetCents, latestTransaction?.id, companion, userTitle) {
        when (mood) {
            XiHeroMood.ALERT -> listOf(
                "喂喂${userTitle}！本月星能预算已经用掉 ${(budgetRatio * 100).toInt()}% 啦，钱包君开始冒冷汗咯！",
                "${companion}在死死抱住小钱包，买谷子和奶茶前咱们先深呼吸三秒好不好～",
                "预算槽亮警报灯啦，剩下的日子一起省着点花喵！"
            )
            XiHeroMood.INCOME -> listOf(
                "哇——回血 ${MoneyFormat.formatYuanSymbol(latestTransaction?.amountCents ?: 0L)}！今晚加个鸡腿不过分吧 ✨",
                "进账的声音永远最好听，${companion}已经把星星币稳稳存进账本啦！",
                "${userTitle}辛苦啦，小金库又厚实了一截喵～"
            )
            XiHeroMood.FOOD -> listOf(
                "又干饭或喝奶茶啦？吃饱喝足才有力气继续折腾喵～",
                "刚刚那笔「${latestTransaction?.merchant?.ifBlank { latestTransaction.category } ?: "美食"}」闻着就好香，${companion}记好啦 ✨",
                "快乐投资完全合理，不过记得顺手瞄一眼下面的星能预算槽喔～"
            )
            XiHeroMood.CHEERFUL -> listOf(
                if (expenseCents == 0L) {
                    "新的一月还没破费呢，钱包君今天稳如泰山 ✨"
                } else {
                    "${userTitle}今天也稳稳当当！微信支付宝付完款${companion}都会默默记好喵～"
                },
                "本账本已彻底移除网络权限，所有账单和壁纸都安安静静锁在手机本地 ✨",
                "去底栏「设置」里还能换 6 套二次元皮肤、壁纸模糊度和角色语音包喔！"
            )
        }
    }

    val avatarRes = when (mood) {
        XiHeroMood.CHEERFUL -> R.drawable.xi_avatar_cheerful
        XiHeroMood.FOOD -> R.drawable.xi_avatar_food
        XiHeroMood.ALERT -> R.drawable.xi_avatar_alert
        XiHeroMood.INCOME -> R.drawable.xi_avatar_income
    }

    val pulseAnim = rememberInfiniteTransition(label = "xi_aura")
    val auraScale by pulseAnim.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_scale"
    )

    val stageRadius = (colors.cardRadiusDp + 4).coerceAtMost(30).dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        // Subtle cat ears silhouette on top-left of hero stage
        if (animeCompanionMode) {
            Canvas(
                modifier = Modifier
                    .padding(start = 24.dp)
                    .offset(y = (-9).dp)
                    .size(width = 50.dp, height = 12.dp)
            ) {
                val ear1 = Path().apply {
                    moveTo(9.dp.toPx(), 0f)
                    lineTo(0f, size.height)
                    lineTo(18.dp.toPx(), size.height)
                    close()
                }
                val ear2 = Path().apply {
                    moveTo(39.dp.toPx(), 0f)
                    lineTo(30.dp.toPx(), size.height)
                    lineTo(48.dp.toPx(), size.height)
                    close()
                }
                drawPath(ear1, color = colors.primary.copy(alpha = 0.72f))
                drawPath(ear2, color = colors.primary.copy(alpha = 0.72f))
            }
        }

        val heroTintAlpha = (colors.card.alpha * (if (colors.isDark) 0.24f else 0.16f)).coerceIn(0.04f, 0.22f)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(stageRadius),
            color = colors.card,
            border = BorderStroke(1.4.dp, colors.primary.copy(alpha = 0.34f)),
            shadowElevation = if (colors.card.alpha >= 0.82f) 4.dp else 0.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                colors.primary.copy(alpha = heroTintAlpha),
                                Color.Transparent,
                                colors.expense.copy(alpha = heroTintAlpha * 0.65f)
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Top pill bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = colors.primarySoft,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.28f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                FourPointStar(color = colors.primary, modifier = Modifier.size(11.dp))
                                Text(
                                    text = "星汐账本",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = colors.card.copy(alpha = (colors.card.alpha * 0.92f).coerceIn(0.22f, 0.92f)),
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { onShiftMonth(-1) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上月", tint = colors.textPrimary)
                                }
                                Text(
                                    text = "${yearMonth.first}年${yearMonth.second}月",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                IconButton(
                                    onClick = { onShiftMonth(1) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下月", tint = colors.textPrimary)
                                }
                            }
                        }
                    }

                    // Middle: Big spending numbers + Pop-out Chibi Standee
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("本月累计支出", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                            Text(
                                text = MoneyFormat.formatYuanSymbol(expenseCents),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = colors.expense
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "收入 ${MoneyFormat.formatYuanSymbol(incomeCents)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.income
                                )
                                Text(
                                    text = "结余 ${if (balanceCents >= 0) "+" else "-"}${MoneyFormat.formatYuanSymbol(abs(balanceCents))}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        if (animeCompanionMode) {
                            Box(
                                modifier = Modifier
                                    .size(106.dp)
                                    .clickable { tapIndex++ },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(86.dp)
                                        .scale(auraScale)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                listOf(colors.primary.copy(alpha = 0.30f), Color.Transparent)
                                            )
                                        )
                                )
                                if (customAvatar != null) {
                                    Image(
                                        bitmap = customAvatar,
                                        contentDescription = companion,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(92.dp)
                                            .clip(CircleShape)
                                            .border(2.dp, colors.primary, CircleShape)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = avatarRes),
                                        contentDescription = companion,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(106.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Manga Speech Bubble with pointer triangle
                    if (animeCompanionMode) {
                        val bubbleColor = colors.card.copy(alpha = (colors.card.alpha + 0.08f).coerceIn(0.28f, 0.94f))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { tapIndex++ }
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 42.dp)
                                    .offset(y = (-6).dp)
                                    .size(width = 14.dp, height = 8.dp)
                            ) {
                                val tri = Path().apply {
                                    moveTo(size.width / 2f, 0f)
                                    lineTo(size.width, size.height)
                                    lineTo(0f, size.height)
                                    close()
                                }
                                drawPath(tri, color = bubbleColor)
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = bubbleColor,
                                border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.34f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FourPointStar(
                                            color = if (mood == XiHeroMood.INCOME) colors.income else colors.primary,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "${companion}的账本小抄",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.primary
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        Text(
                                            text = "点我换一句",
                                            fontSize = 10.sp,
                                            color = colors.textSecondary.copy(alpha = 0.72f)
                                        )
                                    }
                                    Text(
                                        text = messages[tapIndex % messages.size],
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Starlight Energy Gauge (Budget Bar)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onClickBudget() }
                            .padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (budgetCents > 0L) {
                                    val remain = budgetCents - expenseCents
                                    if (remain >= 0L) "星能预算剩余 ${MoneyFormat.formatYuanSymbol(remain)}"
                                    else "已超星能预算 ${MoneyFormat.formatYuanSymbol(-remain)}"
                                } else {
                                    "点击设置月度星能预算"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (budgetCents > 0L && budgetRatio >= 0.85f) colors.expense else colors.textSecondary
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (budgetCents > 0L) {
                                Text(
                                    text = "目标 ${MoneyFormat.formatYuanSymbol(budgetCents)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.primary
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(colors.primarySoft)
                                .border(1.dp, colors.primary.copy(alpha = 0.24f), RoundedCornerShape(99.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animProgress.coerceAtLeast(0.03f))
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = if (budgetRatio >= 0.85f) {
                                                listOf(Color(0xFFFF7AA2), Color(0xFFFF4D79), Color(0xFFFFA657))
                                            } else {
                                                listOf(colors.primary, colors.primary.copy(alpha = 0.78f), colors.expense)
                                            }
                                        )
                                    )
                            )
                            // Quarter tick marks
                            Canvas(modifier = Modifier.matchParentSize()) {
                                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                                    val x = size.width * frac
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.42f),
                                        start = Offset(x, 0f),
                                        end = Offset(x, size.height),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
