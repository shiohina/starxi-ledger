package com.starxi.meowledger.parser

import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.RecordSource
import com.starxi.meowledger.data.TransactionEntity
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

    @Test
    fun alipayPaymentWithRedPacketDiscountIsNotKilledAndUsesActualPaid() {
        val r1 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝交易提醒",
            text = "你已向学校第一食堂付款12.50元，红包抵扣1.00元"
        )
        assertTrue(r1 is ParseOutcome.Matched)
        assertEquals(1250L, (r1 as ParseOutcome.Matched).payment.amountCents)
        assertEquals(TransactionType.EXPENSE, r1.payment.type)

        val r2 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付成功",
            text = "立减金抵扣1.00元，实付12.50元"
        )
        assertTrue(r2 is ParseOutcome.Matched)
        assertEquals(1250L, (r2 as ParseOutcome.Matched).payment.amountCents)

        val r3 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "付款12.50元（优惠券抵扣1.00元）"
        )
        assertTrue(r3 is ParseOutcome.Matched)
        assertEquals(1250L, (r3 as ParseOutcome.Matched).payment.amountCents)

        val r4 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "立减金抵扣1.00元，实付12.50元，支付成功"
        )
        assertTrue(r4 is ParseOutcome.Matched)
        assertEquals(1250L, (r4 as ParseOutcome.Matched).payment.amountCents)

        val wxVoucher = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "已支付¥12.50，立减金抵扣1.00元，收款方：第一食堂"
        )
        assertTrue(wxVoucher is ParseOutcome.Matched)
        assertEquals(1250L, (wxVoucher as ParseOutcome.Matched).payment.amountCents)
        assertEquals("第一食堂", wxVoucher.payment.merchant)

        // 商户名含「农场」的真实扣款不能被营销词误杀
        val farmMerchant = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "你已向光明农场乳品店付款8.50元"
        )
        assertTrue(farmMerchant is ParseOutcome.Matched)
        assertEquals(850L, (farmMerchant as ParseOutcome.Matched).payment.amountCents)
    }

    @Test
    fun pureMarketingRedPacketAndPromoStillIgnored() {
        val p1 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "恭喜你有8.88元红包待领取，点击去领取"
        )
        assertTrue(p1 is ParseOutcome.Ignored)

        val p2 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "蚂蚁森林",
            text = "签到领能量，免费领5元优惠券"
        )
        assertTrue(p2 is ParseOutcome.Ignored)

        val p3 = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "你有一张满20减5优惠券即将过期"
        )
        assertTrue(p3 is ParseOutcome.Ignored)
    }

    @Test
    fun wechatCanteenSuccessPageSplitYuanSymbolAndBareDecimal() {
        val splitSymbol = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("微信支付", "支付成功", "¥", "12.50", "第一食堂", "付款方式", "零钱", "完成")
        )
        assertTrue(splitSymbol is ParseOutcome.Matched)
        assertEquals(1250L, (splitSymbol as ParseOutcome.Matched).payment.amountCents)
        assertEquals("第一食堂", splitSymbol.payment.merchant)
        assertEquals(TransactionType.EXPENSE, splitSymbol.payment.type)

        // 无 ¥ 也无“元”的独立金额行 + 新锚点“已完成支付”
        val bareDecimal = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("已完成支付", "星汐大食堂", "12.50", "付款方式", "零钱", "完成")
        )
        assertTrue(bareDecimal is ParseOutcome.Matched)
        assertEquals(1250L, (bareDecimal as ParseOutcome.Matched).payment.amountCents)
        assertEquals("星汐大食堂", bareDecimal.payment.merchant)
        assertEquals(TransactionType.EXPENSE, bareDecimal.payment.type)

        // 有「立减金抵扣1.00元」小字干扰、无 ¥/元 时，独立实付行不能被 1.00 抢走
        val sampleNow = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 12, 6, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val withDiscountNoise = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("已完成支付", "第一食堂", "立减金抵扣1.00元", "12.50", "支付时间", "2026-12-28 12:05:33", "完成"),
            nowMillis = sampleNow
        )
        assertTrue(withDiscountNoise is ParseOutcome.Matched)
        assertEquals(1250L, (withDiscountNoise as ParseOutcome.Matched).payment.amountCents)
        assertEquals("第一食堂", withDiscountNoise.payment.merchant)
    }

    @Test
    fun newAccessibilityAnchorsPaidToMerchantAndTradeDone() {
        val paidTo = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("已付款给", "学校第二食堂", "￥8.00", "完成")
        )
        assertTrue(paidTo is ParseOutcome.Matched)
        assertEquals(800L, (paidTo as ParseOutcome.Matched).payment.amountCents)
        assertEquals("学校第二食堂", paidTo.payment.merchant)
        assertEquals(TransactionType.EXPENSE, paidTo.payment.type)

        val toMerchant = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("向商家付款", "风味餐厅档口", "9.50", "完成")
        )
        assertTrue(toMerchant is ParseOutcome.Matched)
        assertEquals(950L, (toMerchant as ParseOutcome.Matched).payment.amountCents)
        assertEquals("风味餐厅档口", toMerchant.payment.merchant)

        val tradeDone = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_ALIPAY,
            screenLines = listOf("交易完成", "商户全称：南区食堂", "实付金额：15.80", "完成")
        )
        assertTrue(tradeDone is ParseOutcome.Matched)
        assertEquals(1580L, (tradeDone as ParseOutcome.Matched).payment.amountCents)
        assertEquals("南区食堂", tradeDone.payment.merchant)
    }

    @Test
    fun wechatRedPacketNotificationNotIgnoredAsPromoAndOpenedScreenRecordsIncome() {
        val notif = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "小星",
            text = "[2条]小星: [微信红包] 恭喜发财，大吉大利"
        )
        assertTrue(notif is ParseOutcome.Unmatched)
        assertTrue((notif as ParseOutcome.Unmatched).reason.contains("微信红包"))

        val opened = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("小星的红包", "恭喜发财，大吉大利", "6.66", "元", "已存入零钱，可直接消费")
        )
        assertTrue(opened is ParseOutcome.Matched)
        val p = (opened as ParseOutcome.Matched).payment
        assertEquals(666L, p.amountCents)
        assertEquals(TransactionType.INCOME, p.type)
        assertTrue(p.merchant.contains("红包"))
    }

    @Test
    fun wechatAndAlipayTransfersReceivedPendingAndSent() {
        val pendingReceive = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("待你收款", "¥50.00", "确认收款")
        )
        assertTrue(pendingReceive is ParseOutcome.Unmatched)

        val transferNow = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 29, 14, 1, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val received = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("已收款", "¥50.00", "已存入零钱", "转账时间", "2026-12-29 14:00"),
            nowMillis = transferNow
        )
        assertTrue(received is ParseOutcome.Matched)
        assertEquals(5000L, (received as ParseOutcome.Matched).payment.amountCents)
        assertEquals(TransactionType.INCOME, received.payment.type)

        val sent = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("待对方收款", "转账给 小明", "¥88.00", "完成")
        )
        assertTrue(sent is ParseOutcome.Matched)
        assertEquals(8800L, (sent as ParseOutcome.Matched).payment.amountCents)
        assertEquals(TransactionType.EXPENSE, sent.payment.type)
        assertEquals("小明", sent.payment.merchant)
    }

    @Test
    fun cashierDraftDetectsDouyinWechatCashier() {
        val draft = PaymentParser.parseCashierDraft(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("请输入支付密码", "抖音商城", "¥", "29.90", "招商银行储蓄卡(1234)", "确认支付"),
            windowClassName = "com.tencent.mm.plugin.wallet.pay.ui.WalletPayUI"
        )
        assertTrue(draft != null)
        assertEquals(2990L, draft!!.amountCents)
        assertEquals("抖音商城", draft.merchant)
        assertTrue(draft.sawAuthStep)
    }

    @Test
    fun cmbSmsAndAppNotificationParsedAndOtpIgnored() {
        val smsExpense = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95555",
            text = "【招商银行】您账户1234于12月29日14:05在财付通消费人民币18.80元，余额1000.00元。"
        )
        assertTrue(smsExpense is ParseOutcome.Matched)
        val p = (smsExpense as ParseOutcome.Matched).payment
        assertEquals(1880L, p.amountCents)
        assertEquals(TransactionType.EXPENSE, p.type)
        assertEquals(PaymentChannel.CMB, p.channel)

        val smsOtp = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95555",
            text = "【招商银行】验证码123456，您正在进行消费人民币18.80元验证，切勿泄露。"
        )
        assertTrue(smsOtp is ParseOutcome.Ignored)

        val otherSms = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "10086",
            text = "您本月消费人民币39.00元"
        )
        assertTrue(otherSms is ParseOutcome.Ignored)
    }

    @Test
    fun groupChatTransfersAndChatScreensAreIgnored() {
        // 群聊文字通知带「转账/已收款/金额」不能当成本人记账
        val groupNotif = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "寝室一家人(6)",
            text = "[3条]张三: 刚才已收款 50.00元 转账给你了"
        )
        assertTrue(groupNotif is ParseOutcome.Ignored)

        // 微信聊天主界面（LauncherUI）里别人之间的转账气泡不能入账
        val groupBubble = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("寝室一家人(6)", "张三", "¥88.00", "已被领取", "微信转账", "按住 说话"),
            windowClassName = "com.tencent.mm.ui.LauncherUI"
        )
        assertTrue(groupBubble is ParseOutcome.Ignored)

        // 独立转账详情页但显示“对方已收款 / 已被领取”（非本人收款）也不能记成收入
        val othersReceived = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("对方已收款", "¥66.00", "微信转账", "转给 李四"),
            windowClassName = "com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI"
        )
        assertTrue(othersReceived is ParseOutcome.Ignored)
    }

    @Test
    fun historicalBillAndOldTransferDetailsAreIgnored() {
        val now = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 30, 19, 10, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 翻看软件做出来之前（例如 12 月 20 日）的历史转账详情页，必须跳过
        val oldTransfer = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("已收款", "¥120.00", "已存入零钱", "转账时间", "2026-12-20 10:15:00"),
            windowClassName = "com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI",
            nowMillis = now
        )
        assertTrue(oldTransfer is ParseOutcome.Ignored)

        // 翻看历史账单列表页必须跳过
        val billList = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("全部账单", "2026年12月", "支出¥520.00", "收支分析", "第一食堂", "-12.50"),
            windowClassName = "com.tencent.mm.plugin.mall.ui.WalletOrderListUI",
            nowMillis = now
        )
        assertTrue(billList is ParseOutcome.Ignored)
    }

    @Test
    fun outgoingTransferWithRecipientLabelIsAlwaysExpense() {
        // 微信支付转出通知带「收款方」字样，绝对不能被判成收入
        val wxOut = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "你已向张三转账50.00元，对方已收款，收款方：张三"
        )
        assertTrue(wxOut is ParseOutcome.Matched)
        assertEquals(TransactionType.EXPENSE, (wxOut as ParseOutcome.Matched).payment.type)
        assertEquals(5000L, wxOut.payment.amountCents)

        // 支付宝转账转出通知带「收款方」字样
        val aliOut = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "转账成功，收款方：李四，付款金额100.00元"
        )
        assertTrue(aliOut is ParseOutcome.Matched)
        assertEquals(TransactionType.EXPENSE, (aliOut as ParseOutcome.Matched).payment.type)
        assertEquals(10000L, aliOut.payment.amountCents)

        // 招行转账汇出短信带「收款方」字样
        val cmbOut = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95555",
            text = "【招商银行】您账户1234转账汇出人民币200.00元，收款方王五。"
        )
        assertTrue(cmbOut is ParseOutcome.Matched)
        assertEquals(TransactionType.EXPENSE, (cmbOut as ParseOutcome.Matched).payment.type)
        assertEquals(20000L, cmbOut.payment.amountCents)
    }

    @Test
    fun cashierDraftDetectsWeChatLiteAppSpokenAmount() {
        val draft = PaymentParser.parseCashierDraft(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf(
                "关闭", "使用密码", "哔哩哔哩弹幕网", "8点0 0元",
                "付款方式，已选择零钱，更改，按钮，单指双击即可执行", "支付"
            ),
            windowClassName = "com.tencent.mm.plugin.lite.ui.WxaLiteAppTransparentLiteUI"
        )
        assertTrue(draft != null)
        assertEquals(800L, draft!!.amountCents)
        assertEquals("哔哩哔哩弹幕网", draft.merchant)
        assertTrue(draft.sawAuthStep)
    }

    @Test
    fun cashierDraftDetectsDouyinLiteAppCompactAuthState() {
        val draft = PaymentParser.parseCashierDraft(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("抖音生活服务商家", "￥59.90", "微信支付", "关闭"),
            windowClassName = "com.tencent.mm.plugin.lite.ui.WxaLiteAppTransparentLiteUI"
        )
        assertTrue(draft != null)
        assertEquals(5990L, draft!!.amountCents)
        assertEquals("抖音生活服务商家", draft.merchant)
        assertTrue(draft.sawAuthStep)
    }

    @Test
    fun fullRefundMatchesAndOffsetsOriginalExpenseAcrossWechatAndCmb() {
        val wxRefund = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "退款到账通知：商户抖音生活服务商家已退回¥59.90至零钱"
        )
        assertTrue(wxRefund is ParseOutcome.Matched)
        val refundPayment = (wxRefund as ParseOutcome.Matched).payment
        assertTrue(refundPayment.isRefund)
        assertEquals(5990L, refundPayment.amountCents)

        val alipayOther = TransactionEntity(
            id = 1L,
            amountCents = 5990L,
            type = TransactionType.EXPENSE,
            category = "购物",
            merchant = "淘宝店铺",
            channel = PaymentChannel.ALIPAY,
            source = RecordSource.AUTO_NOTIFICATION,
            timestampMillis = 1_700_000_200_000L
        )
        val douyinWechat = TransactionEntity(
            id = 2L,
            amountCents = 5990L,
            type = TransactionType.EXPENSE,
            category = "餐饮",
            merchant = "抖音生活服务商家",
            channel = PaymentChannel.WECHAT,
            source = RecordSource.AUTO_ACCESSIBILITY,
            timestampMillis = 1_700_000_100_000L
        )
        val otherWechat = TransactionEntity(
            id = 3L,
            amountCents = 5990L,
            type = TransactionType.EXPENSE,
            category = "餐饮",
            merchant = "瑞幸咖啡",
            channel = PaymentChannel.WECHAT,
            source = RecordSource.AUTO_NOTIFICATION,
            timestampMillis = 1_700_000_300_000L
        )

        // 商户优先匹配抖音生活服务商家，不会误删更新的瑞幸咖啡或支付宝订单
        val pickedWx = PaymentParser.pickRefundTargetExpense(
            refundPayment,
            listOf(otherWechat, alipayOther, douyinWechat)
        )
        assertEquals(2L, pickedWx?.id)

        // 微信退款绝不跨渠道误删支付宝支出
        val noCrossDelete = PaymentParser.pickRefundTargetExpense(refundPayment, listOf(alipayOther))
        assertEquals(null, noCrossDelete)

        // 招行 95555 银行卡退款短信可以跨渠道冲销当初微信/支付宝刷卡记下的同金额支出
        val cmbRefund = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95555",
            text = "【招商银行】您账户1234于12月31日收到财付通退款人民币59.90元。"
        )
        assertTrue(cmbRefund is ParseOutcome.Matched)
        val cmbPayment = (cmbRefund as ParseOutcome.Matched).payment
        assertTrue(cmbPayment.isRefund)
        val pickedCmb = PaymentParser.pickRefundTargetExpense(cmbPayment, listOf(douyinWechat))
        assertEquals(2L, pickedCmb?.id)
    }

    @Test
    fun pendingTransferReceiveArmsIncomeDraftAndPostConfirmScreenRecordsIncome() {
        val pendingLines = listOf(
            "待你收款¥16.00", "待你收款", "¥16.00",
            "转账时间", "2027年01月01日 15:24:33", "收款",
            "1天内未确认，将退还给对方。退还"
        )
        val cls = "com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI"

        // 待收款页绝不能误挂载成支出收银台草稿
        assertEquals(null, PaymentParser.parseCashierDraft(PaymentParser.PKG_WECHAT, pendingLines, cls))

        // 应挂载成待确认的 INCOME 草稿，等用户点「收款」后触发
        val receiveDraft = PaymentParser.parsePendingReceiveDraft(PaymentParser.PKG_WECHAT, pendingLines, cls)
        assertTrue(receiveDraft != null)
        assertEquals(1600L, receiveDraft!!.amountCents)
        assertEquals(TransactionType.INCOME, receiveDraft.type)
        assertTrue(!receiveDraft.sawAuthStep)

        // 点完收款后即使对方是前一天转的、页面只显示「已收款 + 收款时间」无「查看零钱」，也必须正常记收入
        val now = java.util.Calendar.getInstance().apply {
            set(2027, java.util.Calendar.JANUARY, 1, 15, 25, 10)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val confirmedLines = listOf(
            "已收款", "¥16.00",
            "转账时间", "2026年12月31日 22:10:00",
            "收款时间", "2027年01月01日 15:25:01"
        )
        val confirmedOutcome = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = confirmedLines,
            windowClassName = cls,
            nowMillis = now
        )
        assertTrue(confirmedOutcome is ParseOutcome.Matched)
        val p = (confirmedOutcome as ParseOutcome.Matched).payment
        assertEquals(1600L, p.amountCents)
        assertEquals(TransactionType.INCOME, p.type)
    }

    @Test
    fun wechatGroupCollectionScreenAndNotificationParsedAccurately() {
        val aaLines = listOf(
            "更多", "星汐发起的群收款", "共¥125.12，需收¥93.84", "活动收款",
            "已收到¥31.28", "提醒群成员付款", "2人未支付，1人已支付",
            "好友甲", "待支付¥31.28", "好友乙", "好友丙", "已支付¥31.28"
        )
        val snap = PaymentParser.parseGroupCollectionScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = aaLines,
            windowClassName = "com.tencent.mm.plugin.aa.ui.PaylistAAUI"
        )
        assertTrue(snap != null)
        assertEquals(3128L, snap!!.receivedCents)
        assertEquals("活动收款", snap.title)
        assertTrue(snap.collectionKey.contains("星汐发起的群收款"))

        // 全部收齐后文案变为「已收齐 | 收到¥93.84」，且 collectionKey 必须与进行中状态完全一致以保证增量扣减
        val completedAaLines = listOf(
            "更多", "星汐发起的群收款", "共¥125.12，需收¥93.84", "活动收款",
            "已收齐", "收到¥93.84", "3人已支付", "好友甲", "已支付¥31.28",
            "好友乙", "好友丙", "收到的钱将存入零钱"
        )
        val completedSnap = PaymentParser.parseGroupCollectionScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = completedAaLines,
            windowClassName = "com.tencent.mm.plugin.aa.ui.PaylistAAUI"
        )
        assertTrue(completedSnap != null)
        assertEquals(9384L, completedSnap!!.receivedCents)
        assertEquals("活动收款", completedSnap.title)
        assertEquals(snap.collectionKey, completedSnap.collectionKey)

        // 他人发起、需要本人去支付的群收款页绝不能当成本人收入
        val othersAa = PaymentParser.parseGroupCollectionScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("张三发起的群收款", "共¥100.00", "待支付¥25.00", "立即支付"),
            windowClassName = "com.tencent.mm.plugin.aa.ui.PaylistAAUI"
        )
        assertEquals(null, othersAa)

        // 微信支付群收款到账通知（含「已付款」字样）仍必须判成 INCOME
        val aaNotif = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "你发起的群收款，好友丙已付款31.28元，已存入零钱"
        )
        assertTrue(aaNotif is ParseOutcome.Matched)
        val np = (aaNotif as ParseOutcome.Matched).payment
        assertEquals(3128L, np.amountCents)
        assertEquals(TransactionType.INCOME, np.type)
    }

    @Test
    fun qrCodeAmountInputScreenNeverRecordsWhileTyping() {
        val typingLines = listOf(
            "示例农商银行", "付款给", "星汐早餐店", "￥", "28",
            "添加备注", "微信支付", "银行卡", "去绑定", "绑卡支付享优惠", "云闪付", "1"
        )
        val cls = "com.tencent.mm.plugin.appbrand.ui.AppBrandUI00"
        val outcome = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = typingLines,
            windowClassName = cls
        )
        assertTrue(outcome is ParseOutcome.Unmatched)
        assertEquals(null, PaymentParser.parseCashierDraft(PaymentParser.PKG_WECHAT, typingLines, cls))
    }

    @Test
    fun wechatOfflinePayCodeResultPageAndWhitelistMatched() {
        val kindaCls = "com.tencent.mm.framework.app.UIPageFragmentActivity"
        val purseCls = "com.tencent.mm.plugin.offline.ui.WalletOfflineCoinPurseUI"
        assertTrue(com.starxi.meowledger.service.AutoLedgerAccessibilityService.isWhitelistedPaymentClass(kindaCls))
        assertTrue(com.starxi.meowledger.service.AutoLedgerAccessibilityService.isWhitelistedPaymentClass(purseCls))
        assertTrue(!com.starxi.meowledger.service.AutoLedgerAccessibilityService.isWhitelistedPaymentClass("com.tencent.mm.ui.LauncherUI"))
        assertTrue(!com.starxi.meowledger.service.AutoLedgerAccessibilityService.isWhitelistedPaymentClass("com.tencent.mm.plugin.sns.ui.SnsTimeLineUI"))
        assertTrue(com.starxi.meowledger.service.AutoLedgerAccessibilityService.isTransientWidgetClass("com.tencent.mm.ui.widget.dialog.h2"))

        val outcome = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("支付成功", "星汐便利店", "￥", "15.50", "完成"),
            windowClassName = kindaCls
        )
        assertTrue(outcome is ParseOutcome.Matched)
        val p = (outcome as ParseOutcome.Matched).payment
        assertEquals(1550L, p.amountCents)
        assertEquals(TransactionType.EXPENSE, p.type)
        assertEquals(PaymentChannel.WECHAT, p.channel)
        assertEquals("星汐便利店", p.merchant)
    }

    @Test
    fun wechatTransferResultWaitingPeerConfirmAndCompactAuthState() {
        val remitCls = "com.tencent.mm.plugin.remittance.ui.RemittanceUI"
        val kindaCls = "com.tencent.mm.framework.app.UIPageFragmentActivity"

        // 1. 初始转账密码页（含付款方式）不应直接标记 isAuthSubmitting，防按返回取消误记
        val initialDraft = PaymentParser.parseCashierDraft(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("关闭", "使用密码", "向星汐好友转账", "¥48.00", "付款方式，已选择零钱"),
            windowClassName = remitCls
        )
        assertTrue(initialDraft != null)
        assertEquals(4800L, initialDraft!!.amountCents)
        assertTrue(!initialDraft.isAuthSubmitting)

        // 2. 指纹验证通过后的精简提交态（无付款方式/关闭）必须标记 isAuthSubmitting=true
        val compactDraft = PaymentParser.parseCashierDraft(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("向星汐好友转账", "¥48.00", "微信支付"),
            windowClassName = remitCls
        )
        assertTrue(compactDraft != null)
        assertEquals(4800L, compactDraft!!.amountCents)
        assertTrue(compactDraft.isAuthSubmitting)

        // 3. 转账完成页「待XX确认收款 + 完成」直接识别为 EXPENSE 并提取收款人，且绝不能被误判为待本人收款
        val resultLines = listOf("待星汐好友确认收款", "¥48.00", "完成")
        assertEquals(null, PaymentParser.parsePendingReceiveDraft(PaymentParser.PKG_WECHAT, resultLines, kindaCls))
        val resultOutcome = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = resultLines,
            windowClassName = kindaCls
        )
        assertTrue(resultOutcome is ParseOutcome.Matched)
        val rp = (resultOutcome as ParseOutcome.Matched).payment
        assertEquals(4800L, rp.amountCents)
        assertEquals(TransactionType.EXPENSE, rp.type)
        assertEquals("星汐好友", rp.merchant)

        // 4. 从聊天再次点开未收款转账详情（无「完成」按钮）绝不误重记
        val revisitDetail = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("待星汐好友确认收款", "¥48.00", "1天内对方未收款，将退还给你", "提醒对方收款"),
            windowClassName = "com.tencent.mm.plugin.remittance.ui.RemittanceDetailUI"
        )
        assertTrue(revisitDetail is ParseOutcome.Unmatched)
    }

    @Test
    fun actualPaidAmountBeatsOriginalAmountAndNegativeDiscountNeverStealsAmount() {
        // 1. 实付金额排在支付金额之后，依然必须优先提取实付 12.50，绝不能左匹配错抓原价 15.80
        val notif = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "支付金额：¥15.80，优惠抵扣¥3.30，实付金额：¥12.50，商户星汐面馆"
        )
        assertTrue(notif is ParseOutcome.Matched)
        assertEquals(1250L, (notif as ParseOutcome.Matched).payment.amountCents)

        // 2. 页面含独立负号优惠抵扣行 "-1.00" 与实付 "12.50"，绝不能被 "-1.00" 抢走金额
        val screen = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_ALIPAY,
            screenLines = listOf("支付成功", "星汐便利店", "立减优惠", "-1.00", "12.50", "完成"),
            windowClassName = "com.alipay.android.msp.ui.views.MspContainerActivity"
        )
        assertTrue(screen is ParseOutcome.Matched)
        assertEquals(1250L, (screen as ParseOutcome.Matched).payment.amountCents)
    }

    @Test
    fun billDetailScreenAndNonYearStaleDateNeverDoubleRecord() {
        val now = java.util.Calendar.getInstance().apply {
            set(2027, java.util.Calendar.JANUARY, 1, 18, 25, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 付完款 3 分钟后在 UIPageFragmentActivity 里点开单笔账单详情页，必须拦截绝不重记
        val billDetail = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf(
                "账单详情", "星汐早餐店", "-15.50", "当前状态", "支付成功",
                "支付时间", "2027年01月01日 18:22:00", "交易单号", "4200001234567890", "对订单有疑惑"
            ),
            windowClassName = "com.tencent.mm.framework.app.UIPageFragmentActivity",
            nowMillis = now
        )
        assertTrue(billDetail is ParseOutcome.Ignored)

        // 无年份月日（超过 10 分钟）与「昨天」必须判定为历史交易
        assertTrue(PaymentParser.containsStaleTransactionDate("付款时间 昨天 19:10", now))
        assertTrue(PaymentParser.containsStaleTransactionDate("付款时间 12月30日 19:10", now))
        assertTrue(!PaymentParser.containsStaleTransactionDate("付款时间 01月01日 18:22", now))
    }

    @Test
    fun refundOffsetNeverDeletesUnrelatedNamedMerchantOrManualRecord() {
        val refundA = ParsedPayment(
            amountCents = 3000L,
            type = TransactionType.INCOME,
            channel = PaymentChannel.WECHAT,
            merchant = "淘宝数码店",
            note = "退款到账",
            rawSignature = "sig_refund_a",
            isRefund = true
        )
        val unrelatedLunch = TransactionEntity(
            id = 10L,
            amountCents = 3000L,
            type = TransactionType.EXPENSE,
            category = "餐饮",
            merchant = "食堂二楼面馆",
            channel = PaymentChannel.WECHAT,
            source = RecordSource.AUTO_NOTIFICATION,
            timestampMillis = 1_700_000_000_000L
        )
        // 具名商户 A 退款找不到 A 原账时，绝不能误删同金额的具名商户 B（食堂二楼面馆）
        assertEquals(null, PaymentParser.pickRefundTargetExpense(refundA, listOf(unrelatedLunch)))

        // 通用商户退款（无具名商户）绝不能误删手动记的账
        val genericRefund = refundA.copy(merchant = "微信支付")
        val manualExpense = unrelatedLunch.copy(id = 11L, source = RecordSource.MANUAL)
        assertEquals(null, PaymentParser.pickRefundTargetExpense(genericRefund, listOf(manualExpense)))
    }

    @Test
    fun refundApplicationIgnoredWhileReturnedWithoutRefundWordParsedAsIncome() {
        // 退款申请/审核中绝不能提前记收入
        val pendingRefund = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "退款申请已提交，退款金额¥50.00，请等待商家审核"
        )
        assertTrue(pendingRefund is ParseOutcome.Ignored)

        // 不含「退款」二字、只写「已退回」或「过期退还」的真实到账通知必须判为退款 INCOME
        val returned = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "商户星汐潮玩已退回¥59.90至零钱"
        )
        assertTrue(returned is ParseOutcome.Matched)
        val rp = (returned as ParseOutcome.Matched).payment
        assertEquals(TransactionType.INCOME, rp.type)
        assertTrue(rp.isRefund)
        assertEquals(5990L, rp.amountCents)

        val expiredTransfer = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "转账过期退还50.00元至零钱"
        )
        assertTrue(expiredTransfer is ParseOutcome.Matched)
        val ep = (expiredTransfer as ParseOutcome.Matched).payment
        assertEquals(TransactionType.INCOME, ep.type)
        assertTrue(ep.isRefund)
        assertEquals(5000L, ep.amountCents)
    }

    @Test
    fun repaymentFilteredAsInternalTransferWhileYuebaoShoppingKept() {
        val huabeiRepay = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "花呗自动还款成功，扣款¥1200.00"
        )
        assertTrue(huabeiRepay is ParseOutcome.Ignored)

        val ccRepay = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_WECHAT,
            title = "微信支付",
            text = "信用卡还款成功¥3000.00"
        )
        assertTrue(ccRepay is ParseOutcome.Ignored)

        // 用余额宝直接购物扣款绝不能被内部划转误杀
        val yuebaoSpend = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "你已向星汐便利店付款成功12.50元（余额宝转出）"
        )
        assertTrue(yuebaoSpend is ParseOutcome.Matched)
        val sp = (yuebaoSpend as ParseOutcome.Matched).payment
        assertEquals(TransactionType.EXPENSE, sp.type)
        assertEquals(1250L, sp.amountCents)
    }

    @Test
    fun nonRedPacketSavedToBalanceAndOthersCompletedGroupCollectionHandledSafely() {
        // 普通二维码收款页（含「已存入零钱」但无「红包」）绝不能被误判成微信红包
        val qrIncome = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("收款成功", "已存入零钱", "¥18.00", "完成"),
            windowClassName = "com.tencent.mm.framework.app.UIPageFragmentActivity"
        )
        assertTrue(qrIncome is ParseOutcome.Matched)
        val qp = (qrIncome as ParseOutcome.Matched).payment
        assertEquals(TransactionType.INCOME, qp.type)
        assertTrue(!qp.merchant.contains("红包"))

        // 他人发起且「已收齐」的群收款（无「收到的钱将存入零钱」/「提醒群成员付款」）绝不能同步成本人收入
        val othersDone = PaymentParser.parseGroupCollectionScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf("张三发起的群收款", "共¥125.12", "已收齐", "收到¥93.84", "3人已支付"),
            windowClassName = "com.tencent.mm.plugin.aa.ui.PaylistAAUI"
        )
        assertEquals(null, othersDone)
    }

    @Test
    fun merchantAwareDuplicateGuardAllowsDifferentNamedMerchantsWithin60s() {
        val guard = DuplicateGuard()
        val t0 = 1_700_000_000_000L
        val normA = PaymentParser.normalizeMerchantForMatch("食堂一楼快餐")
        val normB = PaymentParser.normalizeMerchantForMatch("蜜雪冰城")

        guard.markSeen(PaymentChannel.WECHAT, TransactionType.EXPENSE, 1200L, t0, normA, RecordSource.AUTO_NOTIFICATION)

        // 30 秒内不同具名商户的正式通知：放行（不误吞）
        assertTrue(
            !guard.isMemoryDuplicate(
                PaymentChannel.WECHAT, TransactionType.EXPENSE, 1200L, t0 + 30_000L, 60, normB, RecordSource.AUTO_NOTIFICATION
            )
        )
        // 30 秒内通知+无障碍双引擎同金额：依然拦截去重
        assertTrue(
            guard.isMemoryDuplicate(
                PaymentChannel.WECHAT, TransactionType.EXPENSE, 1200L, t0 + 5_000L, 60, normB, RecordSource.AUTO_ACCESSIBILITY
            )
        )
        // 30 秒内同一商户重发通知：依然拦截去重
        assertTrue(
            guard.isMemoryDuplicate(
                PaymentChannel.WECHAT, TransactionType.EXPENSE, 1200L, t0 + 10_000L, 60, normA, RecordSource.AUTO_NOTIFICATION
            )
        )
    }

    @Test
    fun unionPayAndMajorChineseBankSmsParsedAndPromoIgnored() {
        // 1. 云闪付消费与退款
        val upSpend = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_UNIONPAY,
            title = "云闪付",
            text = "您尾号1234银联卡在商户星汐超市消费¥36.50元"
        )
        assertTrue(upSpend is ParseOutcome.Matched)
        val usp = (upSpend as ParseOutcome.Matched).payment
        assertEquals(PaymentChannel.UNIONPAY, usp.channel)
        assertEquals(TransactionType.EXPENSE, usp.type)
        assertEquals(3650L, usp.amountCents)
        assertEquals("星汐超市", usp.merchant)

        val upRefund = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_UNIONPAY,
            title = "云闪付",
            text = "您尾号1234银联卡收到商户星汐超市退款¥36.50元"
        )
        assertTrue(upRefund is ParseOutcome.Matched)
        assertTrue((upRefund as ParseOutcome.Matched).payment.isRefund)

        // 2. 工商银行 95588 动账短信（含末尾余额，必须提取消费额 25.80 而非余额 800.00）
        val icbc = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95588",
            text = "【工商银行】您尾号1234卡1月1日18:10消费(支付宝)25.80元，余额800.00元。"
        )
        assertTrue(icbc is ParseOutcome.Matched)
        val ip = (icbc as ParseOutcome.Matched).payment
        assertEquals(PaymentChannel.BANK, ip.channel)
        assertEquals(TransactionType.EXPENSE, ip.type)
        assertEquals(2580L, ip.amountCents)
        assertEquals("工商银行(支付宝)", ip.merchant)

        // 3. 建设银行 95533 & 农业银行 95599（含负号金额）
        val ccb = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95533",
            text = "【建设银行】您尾号5678账户01月01日18时15分支出人民币38.50元（微信支付），活期余额1200.00元。"
        )
        assertTrue(ccb is ParseOutcome.Matched)
        assertEquals(3850L, (ccb as ParseOutcome.Matched).payment.amountCents)

        val abc = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95599",
            text = "【中国农业银行】您尾号9988账户完成一笔快捷支付交易，金额-45.00，余额500.00。"
        )
        assertTrue(abc is ParseOutcome.Matched)
        assertEquals(4500L, (abc as ParseOutcome.Matched).payment.amountCents)

        // 4. 银行验证码短信 & 支付宝非交易提醒必须忽略
        val icbcOtp = PaymentParser.parseNotification(
            packageName = "com.android.mms",
            title = "95588",
            text = "【工商银行】验证码882211，您正在进行消费25.80元验证。"
        )
        assertTrue(icbcOtp is ParseOutcome.Ignored)

        val alipayPromo = PaymentParser.parseNotification(
            packageName = PaymentParser.PKG_ALIPAY,
            title = "支付宝",
            text = "恭喜获得会员权益，本月最高立省15.00元"
        )
        assertTrue(alipayPromo is ParseOutcome.Ignored)
    }

    @Test
    fun canteenQrSuccessPageWithOrderNumberAndMiniProgramCashierRecorded() {
        // 1. 食堂/银行聚合码实时支付成功页带「交易单号 / 商户单号」绝不能被历史账单详情规则误杀
        val canteenSuccess = PaymentParser.parseAccessibilityScreen(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf(
                "支付成功", "第一食堂(02)", "¥14.50",
                "交易单号", "4200001234567890", "商户单号", "M20270102001", "完成"
            ),
            windowClassName = "com.tencent.mm.plugin.appbrand.ui.AppBrandUI00"
        )
        assertTrue(canteenSuccess is ParseOutcome.Matched)
        val cp = (canteenSuccess as ParseOutcome.Matched).payment
        assertEquals(1450L, cp.amountCents)
        assertEquals(TransactionType.EXPENSE, cp.type)
        assertEquals("第一食堂(02)", cp.merchant)

        // 2. 小程序扫码页弹起微信收银台（底层窗口残留「添加备注/去绑定」）仍必须正常挂载草稿
        val miniProgCashier = PaymentParser.parseCashierDraft(
            packageName = PaymentParser.PKG_WECHAT,
            screenLines = listOf(
                "关闭", "使用密码", "第一食堂", "¥14.50", "付款方式，已选择零钱", "支付",
                "添加备注", "去绑定"
            ),
            windowClassName = "com.tencent.mm.plugin.appbrand.ui.AppBrandUI00"
        )
        assertTrue(miniProgCashier != null)
        assertEquals(1450L, miniProgCashier!!.amountCents)
        assertEquals("第一食堂", miniProgCashier.merchant)
    }
}
