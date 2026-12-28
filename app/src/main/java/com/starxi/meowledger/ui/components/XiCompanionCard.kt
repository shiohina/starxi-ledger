package com.starxi.meowledger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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

enum class XiMood {
    CHEERFUL, FOOD, ALERT, INCOME
}

@Composable
fun XiCompanionCard(
    skin: CustomSkinConfig,
    monthExpenseCents: Long,
    monthBudgetCents: Long,
    latestTransaction: TransactionEntity?,
    modifier: Modifier = Modifier
) {
    val colors = LocalStarXiColors.current
    var tapIndex by remember { mutableIntStateOf(0) }
    val customAvatar = rememberLocalImageBitmap(skin.customAvatarPath)

    val budgetRatio = if (monthBudgetCents > 0L) {
        monthExpenseCents.toFloat() / monthBudgetCents.toFloat()
    } else {
        0f
    }

    val mood = when {
        budgetRatio >= 0.85f -> XiMood.ALERT
        latestTransaction?.type == TransactionType.INCOME -> XiMood.INCOME
        latestTransaction?.category in setOf("餐饮", "奶茶零食") -> XiMood.FOOD
        else -> XiMood.CHEERFUL
    }

    val companion = skin.companionName.ifBlank { "汐" }
    val userTitle = skin.userTitle.ifBlank { "主人" }

    val moodMessages = remember(mood, monthExpenseCents, monthBudgetCents, latestTransaction?.id, companion, userTitle) {
        when (mood) {
            XiMood.ALERT -> listOf(
                "喂喂${userTitle}，本月预算已经用掉 ${(budgetRatio * 100).toInt()}% 啦，钱包君开始冒冷汗咯！",
                "预算条亮红灯啦～买东西前先深呼吸三秒钟喵？",
                "${companion}在帮你死死抱住小钱包，咱们省着点花好不好～"
            )
            XiMood.INCOME -> listOf(
                "哇——回血 ${MoneyFormat.formatYuanSymbol(latestTransaction?.amountCents ?: 0L)}！今晚加个鸡腿不过分吧 ✨",
                "进账的声音最好听啦，${companion}已经帮你把星星币稳稳存进账本喵！",
                "${userTitle}赚钱辛苦啦，小金库又变厚实一点咯～"
            )
            XiMood.FOOD -> listOf(
                "又补充能量啦？吃饱喝足才有力气继续折腾喵～",
                "刚刚那笔「${latestTransaction?.merchant?.ifBlank { latestTransaction.category } ?: "美食"}」看着就好香，${companion}记好啦！",
                "奶茶和干饭都是快乐投资，不过记得盯紧下面的预算条喔～"
            )
            XiMood.CHEERFUL -> listOf(
                if (monthExpenseCents == 0L) {
                    "新的一月还没破费呢，钱包君今天稳如泰山 ✨"
                } else {
                    "${userTitle}今天也稳稳当当！微信支付宝付完款${companion}都会默默记好喵～"
                },
                "悄悄告诉你：点右下角麦克风可以直接张嘴语音记一笔喔！",
                "本账本零网络权限，所有流水都安安静静锁在${userTitle}的手机本地 ✨"
            )
        }
    }

    val message = moodMessages[tapIndex % moodMessages.size]

    val avatarRes = when (mood) {
        XiMood.CHEERFUL -> R.drawable.xi_avatar_cheerful
        XiMood.FOOD -> R.drawable.xi_avatar_food
        XiMood.ALERT -> R.drawable.xi_avatar_alert
        XiMood.INCOME -> R.drawable.xi_avatar_income
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { tapIndex++ },
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(colors.primarySoft)
                    .border(2.dp, colors.primary.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (customAvatar != null) {
                    Image(
                        bitmap = customAvatar,
                        contentDescription = companion,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(58.dp).clip(CircleShape)
                    )
                } else {
                    Image(
                        painter = painterResource(id = avatarRes),
                        contentDescription = companion,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    FourPointStar(
                        color = if (mood == XiMood.INCOME) colors.income else colors.primary,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "$companion 的账本小抄",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "点我换一句",
                        fontSize = 10.sp,
                        color = colors.textSecondary.copy(alpha = 0.7f)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = colors.textPrimary
                )
            }
        }
    }
}
