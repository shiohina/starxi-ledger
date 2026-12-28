package com.starxi.meowledger.parser

import com.starxi.meowledger.data.CategoryRuleEntity
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceExpenseParserTest {

    @Test
    fun parseArabicDecimalAndYuan() {
        val p1 = VoiceExpenseParser.parse("瑞幸咖啡 28.5")
        assertNotNull(p1)
        assertEquals(2850L, p1!!.amountCents)
        assertEquals(TransactionType.EXPENSE, p1.type)
        assertEquals(PaymentChannel.MANUAL, p1.channel)
        assertEquals("奶茶零食", p1.category)
        assertTrue(p1.merchant.contains("瑞幸"))

        val p2 = VoiceExpenseParser.parse("微信支付 19.9元 奶茶")
        assertNotNull(p2)
        assertEquals(1990L, p2!!.amountCents)
        assertEquals(PaymentChannel.WECHAT, p2.channel)
        assertEquals("奶茶零食", p2.category)

        // 防止把 3.5元 拆成 5元
        val p3 = VoiceExpenseParser.parse("支付宝买水3.5元")
        assertNotNull(p3)
        assertEquals(350L, p3!!.amountCents)
        assertEquals(PaymentChannel.ALIPAY, p3.channel)
    }

    @Test
    fun parseChineseSpokenNumbers() {
        assertEquals(2850L, VoiceExpenseParser.parse("午饭花了二十八块五")!!.amountCents)
        assertEquals("餐饮", VoiceExpenseParser.parse("午饭花了二十八块五")!!.category)

        assertEquals(23000L, VoiceExpenseParser.parse("打车两百三")!!.amountCents)
        assertEquals("交通", VoiceExpenseParser.parse("打车两百三")!!.category)

        assertEquals(1990L, VoiceExpenseParser.parse("咖啡十九块九")!!.amountCents)
        assertEquals(850000L, VoiceExpenseParser.parse("八千五百元")!!.amountCents)
        assertEquals(350L, VoiceExpenseParser.parse("冰棍三块五毛")!!.amountCents)

        assertEquals(2850L, VoiceExpenseParser.parse("午饭二十八点五")!!.amountCents)
        assertEquals(1200L, VoiceExpenseParser.parse("地铁十二块")!!.amountCents)
        assertEquals(85L, VoiceExpenseParser.parse("辣条八毛五")!!.amountCents)
        assertEquals(230500L, VoiceExpenseParser.parse("两千三百零五块")!!.amountCents)
        assertEquals(1200000L, VoiceExpenseParser.parse("赚了一万二")!!.amountCents)
        assertEquals(123456L, VoiceExpenseParser.parse("花了 1,234.56 元")!!.amountCents)
    }

    @Test
    fun parseIncomeAndChannels() {
        val salary = VoiceExpenseParser.parse("微信收到工资八千五百元")
        assertNotNull(salary)
        assertEquals(850000L, salary!!.amountCents)
        assertEquals(TransactionType.INCOME, salary.type)
        assertEquals(PaymentChannel.WECHAT, salary.channel)
        assertEquals("工资", salary.category)

        val redPacket = VoiceExpenseParser.parse("支付宝收到红包两百三")
        assertNotNull(redPacket)
        assertEquals(23000L, redPacket!!.amountCents)
        assertEquals(TransactionType.INCOME, redPacket.type)
        assertEquals(PaymentChannel.ALIPAY, redPacket.channel)
        assertEquals("红包", redPacket.category)

        val refund = VoiceExpenseParser.parse("退款到账 59.9")
        assertNotNull(refund)
        assertEquals(5990L, refund!!.amountCents)
        assertEquals(TransactionType.INCOME, refund.type)
        assertEquals(PaymentChannel.MANUAL, refund.channel)
        assertEquals("退款", refund.category)

        val partTime = VoiceExpenseParser.parse("兼职赚了三百块")
        assertEquals(TransactionType.INCOME, partTime!!.type)
        assertEquals(30000L, partTime.amountCents)
        assertEquals("兼职", partTime.category)

        val reimburse = VoiceExpenseParser.parse("老板报销了三百五十元")
        assertEquals(TransactionType.INCOME, reimburse!!.type)
        assertEquals(35000L, reimburse.amountCents)

        val sendRedPacket = VoiceExpenseParser.parse("微信发红包 50 元")
        assertEquals(TransactionType.EXPENSE, sendRedPacket!!.type)
        assertEquals(5000L, sendRedPacket.amountCents)
    }

    @Test
    fun customRulesAndFallbackMerchant() {
        val custom = listOf(
            CategoryRuleEntity(keyword = "猫砂", category = "宠物", type = TransactionType.EXPENSE, isBuiltIn = false, priority = 1)
        ) + CategoryClassifier.defaultBuiltInRules
        val p = VoiceExpenseParser.parse("拼多多买了猫砂 39.9", custom)
        assertNotNull(p)
        assertEquals(3990L, p!!.amountCents)
        assertEquals("宠物", p.category)
    }

    @Test
    fun returnsNullWhenNoAmount() {
        assertNull(VoiceExpenseParser.parse(""))
        assertNull(VoiceExpenseParser.parse("   "))
        assertNull(VoiceExpenseParser.parse("今天喝了一杯奶茶，没花钱"))
        assertNull(VoiceExpenseParser.parse("三个人吃一碗面"))
        assertNull(VoiceExpenseParser.parse("晚上七点五十去食堂吃饭"))
        assertNull(VoiceExpenseParser.parse("hello world"))
    }
}
