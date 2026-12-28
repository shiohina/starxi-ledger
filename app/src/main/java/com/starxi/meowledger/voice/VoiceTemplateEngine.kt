package com.starxi.meowledger.voice

import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.data.VoiceConfig

object VoiceTemplateEngine {

    private const val CATGIRL_TEMPLATE = "{看板娘}记好啦，{称呼}刚刚{渠道}花了{金额}，分类{分类}喵～"
    private const val TSUNDERE_TEMPLATE = "哼，{看板娘}已经把这笔记下了，{金额}，{分类}……才、才不是特意帮{称呼}看着账呢！"
    private const val MINIMAL_TEMPLATE = "{金额}，{分类}"

    fun presetTemplate(style: String): String = when (style) {
        "catgirl" -> CATGIRL_TEMPLATE
        "tsundere" -> TSUNDERE_TEMPLATE
        "minimal" -> MINIMAL_TEMPLATE
        else -> CATGIRL_TEMPLATE
    }

    fun render(
        template: String,
        companionName: String,
        userTitle: String,
        channelLabel: String,
        amountText: String,
        category: String,
        merchant: String
    ): String {
        return template
            .replace("{看板娘}", companionName)
            .replace("{称呼}", userTitle)
            .replace("{渠道}", channelLabel)
            .replace("{金额}", amountText)
            .replace("{分类}", category)
            .replace("{商户}", merchant)
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    fun isInQuietHours(currentHour: Int, startHour: Int, endHour: Int): Boolean {
        val cur = ((currentHour % 24) + 24) % 24
        val start = ((startHour % 24) + 24) % 24
        val end = ((endHour % 24) + 24) % 24
        if (start == end) return false
        return if (start > end) {
            // 跨午夜，如 23..8：cur >= 23 或 cur < 8
            cur >= start || cur < end
        } else {
            // 同日内，如 1..6：1 <= cur < 6
            cur in start until end
        }
    }

    fun shouldAnnounce(
        voice: VoiceConfig,
        txType: String,
        isAuto: Boolean,
        budgetWarning: Boolean,
        currentHour: Int
    ): Boolean {
        if (voice.quietHoursEnabled &&
            isInQuietHours(currentHour, voice.quietStartHour, voice.quietEndHour)
        ) {
            return false
        }
        val sceneAllowed = (isAuto && voice.triggerAuto) || (!isAuto && voice.triggerManual)
        val alertOverride = budgetWarning && voice.triggerBudgetAlert
        if (!sceneAllowed && !alertOverride) return false
        if (voice.onlyExpense && txType != TransactionType.EXPENSE) return false
        // 不在这里检查 ttsEnabled：关闭 TTS 时自定义角色语音包仍应播放。
        return true
    }
}
