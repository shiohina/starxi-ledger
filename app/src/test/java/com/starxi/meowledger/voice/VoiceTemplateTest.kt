package com.starxi.meowledger.voice

import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.data.VoiceConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTemplateTest {

    @Test
    fun presetTemplatesCoverThreeStylesAndFallback() {
        assertEquals(
            "{看板娘}记好啦，{称呼}刚刚{渠道}花了{金额}，分类{分类}喵～",
            VoiceTemplateEngine.presetTemplate("catgirl")
        )
        assertEquals(
            "哼，{看板娘}已经把这笔记下了，{金额}，{分类}……才、才不是特意帮{称呼}看着账呢！",
            VoiceTemplateEngine.presetTemplate("tsundere")
        )
        assertEquals("{金额}，{分类}", VoiceTemplateEngine.presetTemplate("minimal"))
        assertEquals(
            VoiceTemplateEngine.presetTemplate("catgirl"),
            VoiceTemplateEngine.presetTemplate("unknown_style")
        )
    }

    @Test
    fun renderReplacesAllPlaceholders() {
        val out = VoiceTemplateEngine.render(
            template = "{看板娘}|{称呼}|{渠道}|{金额}|{分类}|{商户}",
            companionName = "星汐",
            userTitle = "小鱼",
            channelLabel = "微信支付",
            amountText = "28.50元",
            category = "餐饮",
            merchant = "海底捞"
        )
        assertEquals("星汐|小鱼|微信支付|28.50元|餐饮|海底捞", out)
    }

    @Test
    fun renderHandlesBlankChannelAndDefaultCatgirlTemplate() {
        val out = VoiceTemplateEngine.render(
            template = VoiceTemplateEngine.presetTemplate("catgirl"),
            companionName = "汐",
            userTitle = "主人",
            channelLabel = "",
            amountText = "18块5",
            category = "奶茶零食",
            merchant = "瑞幸咖啡"
        )
        assertEquals("汐记好啦，主人刚刚花了18块5，分类奶茶零食喵～", out)
        assertFalse(out.contains("  "))
    }

    @Test
    fun quietHoursAcrossMidnight() {
        assertFalse(VoiceTemplateEngine.isInQuietHours(22, 23, 8))
        assertTrue(VoiceTemplateEngine.isInQuietHours(23, 23, 8))
        assertTrue(VoiceTemplateEngine.isInQuietHours(0, 23, 8))
        assertTrue(VoiceTemplateEngine.isInQuietHours(7, 23, 8))
        assertFalse(VoiceTemplateEngine.isInQuietHours(8, 23, 8))
        assertFalse(VoiceTemplateEngine.isInQuietHours(12, 23, 8))
    }

    @Test
    fun quietHoursSameDayAndEqualEndpoints() {
        assertFalse(VoiceTemplateEngine.isInQuietHours(0, 1, 6))
        assertTrue(VoiceTemplateEngine.isInQuietHours(1, 1, 6))
        assertTrue(VoiceTemplateEngine.isInQuietHours(5, 1, 6))
        assertFalse(VoiceTemplateEngine.isInQuietHours(6, 1, 6))

        assertFalse(VoiceTemplateEngine.isInQuietHours(8, 8, 8))
        assertFalse(VoiceTemplateEngine.isInQuietHours(0, 0, 0))
    }

    @Test
    fun shouldAnnounceRespectsSceneSwitchesAndOnlyExpense() {
        val base = VoiceConfig(quietHoursEnabled = false)

        assertTrue(VoiceTemplateEngine.shouldAnnounce(base, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))
        assertTrue(VoiceTemplateEngine.shouldAnnounce(base, TransactionType.EXPENSE, isAuto = false, budgetWarning = false, currentHour = 12))

        val noAuto = base.copy(triggerAuto = false)
        assertFalse(VoiceTemplateEngine.shouldAnnounce(noAuto, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))
        assertTrue(VoiceTemplateEngine.shouldAnnounce(noAuto, TransactionType.EXPENSE, isAuto = false, budgetWarning = false, currentHour = 12))

        val noManual = base.copy(triggerManual = false)
        assertFalse(VoiceTemplateEngine.shouldAnnounce(noManual, TransactionType.EXPENSE, isAuto = false, budgetWarning = false, currentHour = 12))
        assertTrue(VoiceTemplateEngine.shouldAnnounce(noManual, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))

        val onlyExpense = base.copy(onlyExpense = true)
        assertFalse(VoiceTemplateEngine.shouldAnnounce(onlyExpense, TransactionType.INCOME, isAuto = true, budgetWarning = false, currentHour = 12))
        assertTrue(VoiceTemplateEngine.shouldAnnounce(onlyExpense, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))

        // ttsEnabled=false 时仍应放行（自定义角色语音包优先于 TTS 开关）
        assertFalse(base.ttsEnabled)
        assertTrue(VoiceTemplateEngine.shouldAnnounce(base, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))
    }

    @Test
    fun shouldAnnounceRespectsBudgetAlertSwitchAndQuietHours() {
        val alertOnly = VoiceConfig(quietHoursEnabled = false, triggerAuto = false, triggerManual = false, triggerBudgetAlert = true)
        assertTrue(VoiceTemplateEngine.shouldAnnounce(alertOnly, TransactionType.EXPENSE, isAuto = true, budgetWarning = true, currentHour = 12))
        assertFalse(VoiceTemplateEngine.shouldAnnounce(alertOnly, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))

        val noBudgetAlert = VoiceConfig(quietHoursEnabled = false, triggerAuto = true, triggerBudgetAlert = false)
        assertTrue(VoiceTemplateEngine.shouldAnnounce(noBudgetAlert, TransactionType.EXPENSE, isAuto = true, budgetWarning = true, currentHour = 12))

        val defaultVoice = VoiceConfig()
        assertFalse(VoiceTemplateEngine.shouldAnnounce(defaultVoice, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 23))
        assertFalse(VoiceTemplateEngine.shouldAnnounce(defaultVoice, TransactionType.EXPENSE, isAuto = true, budgetWarning = true, currentHour = 2))
        assertTrue(VoiceTemplateEngine.shouldAnnounce(defaultVoice, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 12))

        val sameDayQuiet = VoiceConfig(quietHoursEnabled = true, quietStartHour = 1, quietEndHour = 6)
        assertFalse(VoiceTemplateEngine.shouldAnnounce(sameDayQuiet, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 2))
        assertTrue(VoiceTemplateEngine.shouldAnnounce(sameDayQuiet, TransactionType.EXPENSE, isAuto = true, budgetWarning = false, currentHour = 6))
    }
}
