package com.starxi.meowledger.parser

import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentParserTest {

    @Test
    fun parseWechatExpenseNotification() {
        val res = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "已支付¥18.50，收款方：瑞幸咖啡"
        )
        assertTrue(res is ParseOutcome.Matched)
        val p = (res as ParseOutcome.Matched).payment
        assertEquals(1850L, p.amountCents)
        assertEquals(TransactionType.EXPENSE, p.type)
        assertEquals(PaymentChannel.WECHAT, p.channel)
        assertEquals("瑞幸咖啡", p.merchant)

        val category = CategoryClassifier.classify(
            p.merchant,
            p.note,
            p.type,
            CategoryClassifier.defaultBuiltInRules
        )
        assertEquals("奶茶零食", category)
    }

    @Test
    fun parseAlipayExpenseAndIncome() {
        val exp = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝交易提醒",
            text = "你已向美团外卖付款32.80元"
        )
        assertTrue(exp is ParseOutcome.Matched)
        val p1 = (exp as ParseOutcome.Matched).payment
        assertEquals(3280L, p1.amountCents)
        assertEquals(TransactionType.EXPENSE, p1.type)
        assertEquals("美团外卖", p1.merchant)

        val inc = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "收款通知",
            text = "你已成功收款120.00元，来自张三的转账"
        )
        assertTrue(inc is ParseOutcome.Matched)
        val p2 = (inc as ParseOutcome.Matched).payment
        assertEquals(12000L, p2.amountCents)
        assertEquals(TransactionType.INCOME, p2.type)
        assertEquals("张三", p2.merchant)
    }

    @Test
    fun ignoreWechatNormalChatAndAlipayPromoAndInternalTransfer() {
        val chat = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "小明",
            text = "今天晚饭AA转你25元"
        )
        assertTrue(chat is ParseOutcome.Ignored)

        val promo = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝福利",
            text = "你有5.00元立减金红包待领取"
        )
        assertTrue(promo is ParseOutcome.Ignored)

        val transfer = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝交易提醒",
            text = "你已从余额宝转出500.00元"
        )
        assertTrue(transfer is ParseOutcome.Ignored)
    }

    @Test
    fun parseWechatAccessibilityPaymentSuccessPage() {
        val res = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("支付成功", "霸王茶姬重庆店", "￥22.00", "付款方式", "零钱", "完成")
        )
        assertTrue(res is ParseOutcome.Matched)
        val p = (res as ParseOutcome.Matched).payment
        assertEquals(2200L, p.amountCents)
        assertEquals("霸王茶姬重庆店", p.merchant)
        assertEquals(TransactionType.EXPENSE, p.type)
    }

    @Test
    fun duplicateGuardBlocksWithinWindow() {
        val guard = DuplicateGuard()
        val t0 = 1_700_000_000_000L
        guard.markSeen(PaymentChannel.WECHAT, TransactionType.EXPENSE, 1850L, t0)
        assertTrue(guard.isMemoryDuplicate(PaymentChannel.WECHAT, TransactionType.EXPENSE, 1850L, t0 + 5_000L, 15))
        assertTrue(!guard.isMemoryDuplicate(PaymentChannel.WECHAT, TransactionType.EXPENSE, 1850L, t0 + 20_000L, 15))
    }
}
