package com.starxi.meowledger.parser

import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType

data class ParsedPayment(
    val amountCents: Long,
    val type: String,
    val channel: String,
    val merchant: String,
    val note: String,
    val rawSignature: String,
    val isRefund: Boolean = false
)

data class CashierDraft(
    val packageName: String,
    val channel: String,
    val amountCents: Long,
    val merchant: String,
    val rawText: String,
    val sawAuthStep: Boolean,
    val type: String = TransactionType.EXPENSE,
    val capturedAtMillis: Long = System.currentTimeMillis()
)

data class GroupCollectionSnapshot(
    val collectionKey: String,
    val title: String,
    val receivedCents: Long,
    val rawText: String
)

sealed class ParseOutcome {
    data class Matched(val payment: ParsedPayment) : ParseOutcome()
    data class Ignored(val reason: String) : ParseOutcome()
    data class Unmatched(val reason: String) : ParseOutcome()
}

object PaymentParser {

    const val PKG_WECHAT = "com.tencent.mm"
    const val PKG_ALIPAY = "com.eg.android.AlipayGphone"
    const val PKG_CMB = "cmb.pb"
    const val PKG_CMB_LIFE = "com.cmbchina.ccd.pluto.cmbActivity"

    val SMS_PACKAGES: Set<String> = setOf(
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.huawei.message",
        "com.hihonor.mms",
        "com.coloros.mms",
        "com.oplus.mms",
        "com.vivo.mms",
        "com.xiaomi.mms",
        "com.miui.mms",
        "com.meizu.mms"
    )

    fun isCmbPackage(packageName: String): Boolean =
        packageName == PKG_CMB || packageName == PKG_CMB_LIFE

    fun isSmsPackage(packageName: String): Boolean {
        if (packageName in SMS_PACKAGES) return true
        val lower = packageName.lowercase()
        return lower.endsWith(".mms") || lower.contains("messaging") || lower.endsWith(".sms")
    }

    fun isCmbOrSmsPackage(packageName: String): Boolean =
        isCmbPackage(packageName) || isSmsPackage(packageName)

    fun looksLikeCmbSms(title: String, text: String): Boolean {
        val combined = "$title $text"
        return combined.contains("95555") ||
            combined.contains("招商银行") ||
            combined.contains("招行")
    }

    // 纯非支付营销/提醒词：与真实扣款无关，直接过滤
    private val hardPromoKeywords = listOf(
        "蚂蚁森林", "蚂蚁庄园", "芭芭农场", "签到领", "免费领",
        "最高可借", "花呗额度", "借呗", "还款提醒", "账单已出", "账单提醒",
        "会员到期", "即将过期", "去领取", "点击查看详情领取", "抽奖",
        "红包待领取", "领取红包"
    )

    // 软优惠词：真实支付成功页常附带“红包抵扣/立减金”，只有无强支付信号时才过滤
    private val softPromoKeywords = listOf(
        "立减金", "优惠券", "代金券", "红包", "优惠", "满减", "抵扣"
    )

    private val strongPaymentKeywords = listOf(
        "付款成功", "支付成功", "已完成支付", "支付完成", "已付款给",
        "已支付", "付款金额", "支付金额", "实付", "你已向", "成功收款",
        "收款到账", "扣款", "消费", "免密支付", "花呗付款", "交易提醒",
        "支付凭证", "扣费凭证", "付款给", "转账成功", "已转账",
        "转账到账", "转账已收款", "收到转账", "向你转账", "转账给你",
        "已存入零钱", "已收款"
    )

    // 直接带金额的动宾短语（如「付款12.50元（红包抵扣1.00元）」），也算强支付信号
    private val strongPaymentRegex = Regex("""(?:付款|支付|消费|扣款|收款|转账|转出|入账|转入)\s*(?:人民币)?\s*[¥￥]?\s*[0-9]""")
    private val expenseAmountRegex = Regex("""(?:付款|支付|消费|扣款|转出|支出|转账给|向[^，。\n]{1,18}?转账)\s*(?:人民币)?\s*[¥￥]?\s*[0-9]""")
    private val incomeAmountRegex = Regex("""(?:收款|入账|转入|退款|到账|收到转账)\s*(?:人民币)?\s*[¥￥]?\s*[0-9]""")

    private val internalTransferKeywords = listOf(
        "余额宝转入", "余额宝转出", "转入余额宝", "从余额宝转出",
        "零钱通转入", "零钱通转出", "转入零钱通", "零钱提现",
        "提现到账", "提现申请", "余额充值", "零钱充值", "亲属卡额度"
    )

    private val wechatOfficialTitles = listOf(
        "微信支付", "微信收款助手", "服务通知", "服务消息"
    )

    private val chatScreenMarkers = listOf(
        "按住 说话", "按住说话", "切换到按住说话", "切换到键盘",
        "更多功能按钮", "聊天信息", "发消息", "语音通话", "视频通话"
    )

    private val billListMarkers = listOf(
        "全部账单", "月账单", "收支分析", "统计分析", "账单搜索", "筛选账单"
    )

    private val blockedAccessibilityClassHints = listOf(
        "launcherui", "chattingui", "walletorderlist", "billlist", "orderlist",
        "timelineui", "snsui", "addressui", "searchui"
    )

    private val groupTitlePattern = Regex(""".+\(\d{2,4}\)$""")
    private val fullDateTimePattern = Regex("""(20\d{2})[-/年](\d{1,2})[-/月](\d{1,2})日?(?:\s+(\d{1,2}):(\d{2})(?::(\d{2}))?)?""")
    private val othersTransferMarkers = listOf(
        "对方已收款", "对方已收钱", "已被领取", "已被领完", "已退还", "已过期"
    )

    // 明确的「本人收入」信号（剔除裸“已收款/收款”，防止“对方已收款/待对方收款/收款方”把支出误判成收入）
    private val explicitIncomeHints = listOf(
        "收款到账", "收款成功", "成功收款", "你已收款", "收款通知", "收到一笔",
        "收到转账", "向你转账", "转账给你", "收到你的", "向你付款",
        "群收款到账", "群收款已到账", "已收到群收款", "群收款收款", "你发起的群收款",
        "退款成功", "退款到账", "已退款", "已存入零钱", "已存入余额", "已存入你的零钱",
        "微信收款助手", "收钱码收款", "入账", "转入人民币"
    )

    // 明确的「本人支出」信号
    private val explicitExpenseHints = listOf(
        "待对方收款", "对方已收款", "对方已收钱", "转账给", "转给", "转账汇出",
        "转出", "你已向", "已付款给", "付款给", "向商家付款",
        "付款成功", "支付成功", "已完成支付", "支付完成", "已支付",
        "付款金额", "消费", "支出", "扣款", "扣费", "免密支付",
        "花呗付款", "订单支付", "已付款", "转账成功", "已转账",
        "快捷支付", "银联消费"
    )

    private val incomeHints = explicitIncomeHints

    private val expenseHints = explicitExpenseHints + listOf("向", "交易提醒", "支付凭证")

    private val amountPatterns = listOf(
        // 优先实付/付款金额/向X付款/招行消费人民币，避免把红包、立减金抵扣金额当成实付金额
        Regex("""(?:实付(?:金额)?|实际支付|付款金额|支付金额|已支付|向[^，。\n]{1,24}?(?:付款|转账)|收款金额|转账金额|消费人民币|支出人民币|扣款人民币|入账人民币|转入人民币|退款人民币|快捷支付人民币)\s*[：:]?\s*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:付款金额|支付金额|收款金额|消费金额|扣款金额|退款金额|金额)[：:\s]*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""[¥￥]\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:支付|付款|消费|支出|收款|扣款|扣费|退款|到账|转账|实付|入账|转入|转出|人民币|RMB|CNY)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*元?"""),
        Regex("""([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*元""")
    )

    // 已确认支付成功页上，¥/元 缺失时允许的独立金额行（两位小数，可带前导负号，排除日期/时间/长单号）
    private val standaloneAmountPattern = Regex("""^-?([0-9]{1,6}\.[0-9]{2})$""")

    private val merchantPatterns = listOf(
        Regex("""(?:商户全称|商户名称|收款商户|退款商户|商家名称|收款方|商户简称|交易对方|商户|商家)[：:\s]+([^\n\r,，。；;]{1,32})"""),
        Regex("""(?:商户|商家)([^\s,，。；;：:]{2,24}?)(?:已退回|已退款|向你退款|退款)"""),
        Regex("""向\s*([^\s,，。；;：:]{1,28}?)\s*(?:付款|支付|转账)"""),
        Regex("""在\s*([^\s,，。；;：:]{1,28}?)\s*(?:消费|付款|支付)"""),
        Regex("""(?:已付款给|付款给|转账给|转给)\s*([^\s,，。；;：:]{1,28})"""),
        Regex("""来自\s*([^\s,，。；;：:]{1,28}?)\s*(?:的转账|的收款|的付款|的红包|的退款)"""),
        Regex("""([^\s,，。；;：:]{1,24}?)\s*向你(?:转账|付款|退款)"""),
        Regex("""([^\s,，。；;：:]{1,20}?)\s*的红包""")
    )

    private val merchantStopwords = setOf(
        "商家", "商户", "店家", "收款方", "对方", "个人",
        "付款方式", "支付方式", "零钱", "零钱通", "花呗", "余额宝",
        "完成", "账单详情", "付款", "支付", "微信", "支付宝"
    )

    private val completionAnchors = listOf(
        "支付成功", "付款成功", "收款成功", "已完成支付", "支付完成",
        "已付款给", "交易完成", "转账成功", "收钱成功"
    )

    private val cashierHints = listOf(
        "确认支付", "立即支付", "确认付款", "立即付款",
        "请输入支付密码", "使用密码", "使用指纹", "指纹验证", "面容", "刷脸支付",
        "塞钱进红包", "确认转账", "支付中", "正在支付", "付款方式"
    )

    private val cashierAuthHints = listOf(
        "请输入支付密码", "使用密码", "支付密码", "指纹", "面容", "刷脸", "支付中", "正在支付", "验证通过"
    )

    // 微信新版 LiteApp 收银台无障碍读屏金额格式，如 “8点0 0元” / “12点5 0元”
    private val spokenYuanPattern = Regex("""([0-9][0-9,]*)\s*点\s*([0-9])\s*([0-9])?\s*元""")

    private val cmbIgnoreKeywords = listOf(
        "验证码", "动态码", "账单已出", "还款提醒", "最低还款", "积分",
        "抽奖", "福利", "活动", "额度", "分期", "广告", "退订"
    )

    fun parseNotification(
        packageName: String,
        title: String,
        text: String,
        ignoreZeroAmount: Boolean = true,
        ignoreInternalTransfer: Boolean = true,
        enableCmbFallback: Boolean = true
    ): ParseOutcome {
        if (isCmbOrSmsPackage(packageName)) {
            if (!enableCmbFallback) return ParseOutcome.Ignored("招行兜底已关闭")
            return parseCmbNotification(packageName, title, text, ignoreZeroAmount, ignoreInternalTransfer)
        }

        val channel = when (packageName) {
            PKG_WECHAT -> PaymentChannel.WECHAT
            PKG_ALIPAY -> PaymentChannel.ALIPAY
            else -> return ParseOutcome.Ignored("非支持渠道通知")
        }

        val cleanTitle = title.trim()
        val cleanText = text.trim()
        val combined = "$cleanTitle\n$cleanText".trim()
        if (combined.isBlank()) return ParseOutcome.Unmatched("空通知内容")

        // 微信聊天里的 [微信红包] / [转账] 提醒不带金额，不能误判成营销广告
        if (channel == PaymentChannel.WECHAT) {
            val amountInNotif = extractAmountCents(combined)
            if (combined.contains("[微信红包]") && amountInNotif == null) {
                return ParseOutcome.Unmatched("收到微信红包通知（无金额），拆开后将自动记录收款")
            }
            if ((combined.contains("[转账]") || combined.contains("请你确认收钱")) && amountInNotif == null) {
                return ParseOutcome.Unmatched("收到微信转账通知（无金额），收款后将自动记录")
            }
        }

        if (hardPromoKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("营销或提醒类通知")
        }

        if (ignoreInternalTransfer && internalTransferKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("内部资金划转（余额宝/零钱通/提现）")
        }

        val hasStrongPayment = (strongPaymentKeywords.any { combined.contains(it) } ||
            strongPaymentRegex.containsMatchIn(combined)) && extractAmountCents(combined) != null

        if (!hasStrongPayment && softPromoKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("营销或优惠提醒类通知")
        }

        if (channel == PaymentChannel.WECHAT) {
            if (!isOfficialWeChatPaymentNotification(cleanTitle, cleanText)) {
                return ParseOutcome.Ignored("普通微信聊天或群聊消息")
            }
        }

        return extractPayment(
            channel = channel,
            title = cleanTitle,
            text = cleanText,
            combined = combined,
            ignoreZeroAmount = ignoreZeroAmount
        )
    }

    private fun parseCmbNotification(
        packageName: String,
        title: String,
        text: String,
        ignoreZeroAmount: Boolean,
        ignoreInternalTransfer: Boolean
    ): ParseOutcome {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        val combined = "$cleanTitle\n$cleanText".trim()
        if (combined.isBlank()) return ParseOutcome.Unmatched("空通知内容")

        if (isSmsPackage(packageName) && !looksLikeCmbSms(cleanTitle, cleanText)) {
            return ParseOutcome.Ignored("非招行95555短信")
        }

        if (cmbIgnoreKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("招行非动账提醒或验证码")
        }

        if (ignoreInternalTransfer && internalTransferKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("内部资金划转")
        }

        val amountCents = extractAmountCents(combined)
            ?: return ParseOutcome.Ignored("招行通知无有效金额")

        if (ignoreZeroAmount && amountCents <= 0L) {
            return ParseOutcome.Ignored("金额为 0，已按设置忽略")
        }

        val isIncome = listOf("入账", "转入", "退款", "收款入账", "收款到账", "退回", "工资").any { combined.contains(it) }
        val isExpense = listOf("消费", "支出", "扣款", "付款", "快捷支付", "银联消费", "转出", "转账汇出", "代扣", "财付通", "支付宝").any {
            combined.contains(it)
        }
        val type = when {
            isIncome && !isExpense -> TransactionType.INCOME
            isIncome && (combined.contains("入账") || combined.contains("退款") || combined.contains("转入")) -> TransactionType.INCOME
            isExpense -> TransactionType.EXPENSE
            else -> return ParseOutcome.Unmatched("招行通知未命中收支关键词")
        }

        val merchant = extractMerchant(combined).ifBlank {
            when {
                combined.contains("财付通") -> "招商银行(微信支付)"
                combined.contains("支付宝") -> "招商银行(支付宝)"
                type == TransactionType.INCOME -> "招商银行入账"
                else -> "招商银行消费"
            }
        }
        val isRefund = type == TransactionType.INCOME && isRefundText(combined)
        val signature = "${PaymentChannel.CMB}_${type}_${amountCents}_${merchant.take(12).lowercase()}"
        return ParseOutcome.Matched(
            ParsedPayment(
                amountCents = amountCents,
                type = type,
                channel = PaymentChannel.CMB,
                merchant = merchant,
                note = cleanText.replace('\n', ' ').trim().take(60),
                rawSignature = signature,
                isRefund = isRefund
            )
        )
    }

    fun parseAccessibilityScreen(
        packageName: String,
        screenLines: List<String>,
        ignoreZeroAmount: Boolean = true,
        ignoreInternalTransfer: Boolean = true,
        windowClassName: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): ParseOutcome {
        val channel = when (packageName) {
            PKG_WECHAT -> PaymentChannel.WECHAT
            PKG_ALIPAY -> PaymentChannel.ALIPAY
            else -> return ParseOutcome.Ignored("非微信/支付宝界面")
        }

        val rawCleaned = screenLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (rawCleaned.isEmpty()) return ParseOutcome.Unmatched("无有效节点文本")
        val cleaned = mergeSplitCurrencyLines(rawCleaned)
        val joined = cleaned.joinToString("\n")

        // 0. 严禁把微信/支付宝聊天主界面、群聊窗口、账单列表或历史详情页当成新交易入账
        if (isChatOrBillListScreen(windowClassName, cleaned, joined)) {
            return ParseOutcome.Ignored("聊天窗口或历史账单列表，非独立交易结果页")
        }
        val isPendingReceiveScreen = (joined.contains("待你收款") || joined.contains("确认收款") || joined.contains("待确认收款")) &&
            !joined.contains("已收款") && !joined.contains("已存入零钱")
        if (!isPendingReceiveScreen && containsStaleTransactionDate(joined, nowMillis)) {
            return ParseOutcome.Ignored("历史账单或历史交易记录，跳过不记")
        }

        if (ignoreInternalTransfer && internalTransferKeywords.any { joined.contains(it) }) {
            return ParseOutcome.Ignored("内部资金划转页面")
        }

        // 1. 微信/支付宝拆红包入账页（「已存入零钱」/「已存入余额」/「来自XX的红包」）
        val isRedPacketCompose = joined.contains("塞钱进红包") || joined.contains("发红包") && !joined.contains("已存入") && !joined.contains("支付成功")
        val isRedPacketReceived = !isRedPacketCompose && (
            (joined.contains("已存入零钱") || joined.contains("已存入余额")) &&
                (joined.contains("红包") || joined.contains("个红包") || joined.contains("手气最佳") || !joined.contains("转账"))
            )
        if (isRedPacketReceived) {
            val standalone = extractStandaloneAmountLine(cleaned)
            val parserText = if (standalone != null) "金额：$standalone\n$joined" else joined
            val amountCents = extractAmountCents(parserText)
                ?: return ParseOutcome.Unmatched("红包详情页未识别到金额")
            if (ignoreZeroAmount && amountCents <= 0L) {
                return ParseOutcome.Ignored("金额为 0，已按设置忽略")
            }
            val sender = extractMerchant(joined).ifBlank { "微信红包" }
            val merchant = if (sender.contains("红包")) sender else "${sender}的红包"
            return ParseOutcome.Matched(
                ParsedPayment(
                    amountCents = amountCents,
                    type = TransactionType.INCOME,
                    channel = channel,
                    merchant = merchant.take(28),
                    note = "微信红包已存入零钱",
                    rawSignature = "${channel}_${TransactionType.INCOME}_${amountCents}_${merchant.take(12).lowercase()}"
                )
            )
        }

        // 2. 微信/支付宝转账待确认页不提前入账（避免点进对话未收钱就记）
        val isPendingTransferReceive = (joined.contains("待你收款") || joined.contains("确认收款") || joined.contains("待确认收款")) &&
            !joined.contains("已收款") && !joined.contains("已存入零钱")
        if (isPendingTransferReceive) {
            return ParseOutcome.Unmatched("转账待确认收款，确认后自动入账")
        }

        // 3. 微信/支付宝发出转账完成页（优先判断，防止含「待对方收款」被后续收款分支误判）
        val isTransferSent = (joined.contains("待对方收款") || joined.contains("转账成功") ||
            (joined.contains("已转账") && (cleaned.any { it == "完成" } || joined.contains("转给") || joined.contains("转账给")))) &&
            !joined.contains("已存入零钱") && !joined.contains("已存入你的零钱") &&
            !joined.contains("你已收款") && !joined.contains("向你转账") && !joined.contains("转账给你")
        if (isTransferSent) {
            val standalone = extractStandaloneAmountLine(cleaned)
            val parserText = if (standalone != null) "金额：$standalone\n$joined" else joined
            val amountCents = extractAmountCents(parserText)
                ?: return ParseOutcome.Unmatched("转账结果页未识别到金额")
            if (ignoreZeroAmount && amountCents <= 0L) {
                return ParseOutcome.Ignored("金额为 0，已按设置忽略")
            }
            val receiver = extractMerchant(joined).ifBlank {
                inferAccessibilityMerchant(cleaned).ifBlank {
                    if (channel == PaymentChannel.WECHAT) "微信转账" else "支付宝转账"
                }
            }
            return ParseOutcome.Matched(
                ParsedPayment(
                    amountCents = amountCents,
                    type = TransactionType.EXPENSE,
                    channel = channel,
                    merchant = receiver,
                    note = "转账支出",
                    rawSignature = "${channel}_${TransactionType.EXPENSE}_${amountCents}_${receiver.take(12).lowercase()}"
                )
            )
        }

        // 4. 排除“对方已收款 / 已被领取 / 已退还”等非本人新收款详情页
        val isOthersTransfer = othersTransferMarkers.any { joined.contains(it) } &&
            !joined.contains("已存入零钱") && !joined.contains("已存入你的零钱") && !joined.contains("你已收款")
        if (isOthersTransfer) {
            return ParseOutcome.Ignored("他人转账或已退还记录，非本人新收款")
        }

        // 5. 微信/支付宝转账已收款页（仅本人真正入账到零钱/余额，兼容新版仅显示“已收款 + 收款时间/零钱”）
        val isTransferReceived = (joined.contains("你已收款") || joined.contains("你已收钱") ||
            joined.contains("已存入零钱") || joined.contains("已存入你的零钱") ||
            joined.contains("已存入余额") || joined.contains("收钱成功") ||
            (joined.contains("已收款") && !joined.contains("对方已收款") && !joined.contains("待对方收款") &&
                (joined.contains("收款时间") || joined.contains("查看零钱") || joined.contains("零钱") || joined.contains("已存入")))) &&
            (joined.contains("转账") || joined.contains("收款时间") || joined.contains("转账时间") || joined.contains("查看零钱") || joined.contains("零钱"))
        if (isTransferReceived) {
            val standalone = extractStandaloneAmountLine(cleaned)
            val parserText = if (standalone != null) "金额：$standalone\n$joined" else joined
            val amountCents = extractAmountCents(parserText)
                ?: return ParseOutcome.Unmatched("转账收款页未识别到金额")
            if (ignoreZeroAmount && amountCents <= 0L) {
                return ParseOutcome.Ignored("金额为 0，已按设置忽略")
            }
            val sender = extractMerchant(joined).ifBlank {
                if (channel == PaymentChannel.WECHAT) "微信转账收款" else "支付宝转账收款"
            }
            return ParseOutcome.Matched(
                ParsedPayment(
                    amountCents = amountCents,
                    type = TransactionType.INCOME,
                    channel = channel,
                    merchant = sender,
                    note = "转账已收款",
                    rawSignature = "${channel}_${TransactionType.INCOME}_${amountCents}_${sender.take(12).lowercase()}"
                )
            )
        }

        // 5. 常规微信/支付宝支付完成页（严格排除扫码输入金额页，例如带「添加备注 / 付款给」但无完成态）
        val hasExplicitCompletion = cleaned.any { line ->
            completionAnchors.any { line.contains(it) }
        }
        val isAmountInputPage = !hasExplicitCompletion && listOf(
            "添加备注", "请输入金额", "输入金额", "金额输入", "去绑定",
            "确认支付", "立即支付", "确认付款", "立即付款"
        ).any { joined.contains(it) }
        if (isAmountInputPage) {
            return ParseOutcome.Unmatched("扫码输入金额页，等待付款完成")
        }

        val standaloneLine = extractStandaloneAmountLine(cleaned)
        val hasCompletionAnchor = hasExplicitCompletion ||
            (joined.contains("向商家付款") && cleaned.any { it == "完成" || it.contains("支付完成") })
        if (!hasCompletionAnchor) {
            return ParseOutcome.Unmatched("非支付完成页面")
        }

        val fallbackMerchant = inferAccessibilityMerchant(cleaned)
        val isIncomePage = incomeHints.any { joined.contains(it) } &&
            !joined.contains("支付成功") && !joined.contains("付款成功") && !joined.contains("已完成支付")
        val pageTitle = when {
            isIncomePage && channel == PaymentChannel.WECHAT -> "微信收款成功"
            isIncomePage -> "支付宝收款成功"
            channel == PaymentChannel.WECHAT -> "微信支付成功"
            else -> "支付宝付款成功"
        }
        val parserText = if (standaloneLine != null) "金额：$standaloneLine\n$joined" else joined
        return extractPayment(
            channel = channel,
            title = pageTitle,
            text = joined,
            combined = "$pageTitle\n$parserText",
            ignoreZeroAmount = ignoreZeroAmount,
            fallbackMerchant = fallbackMerchant
        )
    }

    /**
     * Detects an active WeChat/Alipay payment cashier sheet (e.g. launched from Douyin or Mini-Program)
     * so the accessibility service can arm a pending draft in case the success screen flashes away.
     */
    fun parseCashierDraft(
        packageName: String,
        screenLines: List<String>,
        windowClassName: String = ""
    ): CashierDraft? {
        val channel = when (packageName) {
            PKG_WECHAT -> PaymentChannel.WECHAT
            PKG_ALIPAY -> PaymentChannel.ALIPAY
            else -> return null
        }

        val rawCleaned = screenLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (rawCleaned.isEmpty()) return null
        val cleaned = mergeSplitCurrencyLines(rawCleaned)
        val joined = cleaned.joinToString("\n")

        if (isChatOrBillListScreen(windowClassName, cleaned, joined)) {
            return null
        }

        // Already a completion screen or a pending receive screen — never arm as expense cashier
        if (completionAnchors.any { joined.contains(it) } ||
            joined.contains("已存入零钱") ||
            joined.contains("待你收款") ||
            joined.contains("确认收款") ||
            joined.contains("待确认收款") ||
            joined.contains("1天内未确认")
        ) {
            return null
        }
        if (internalTransferKeywords.any { joined.contains(it) }) {
            return null
        }

        val clsLower = windowClassName.lowercase()
        val isCashierClass = clsLower.contains("walletpay") || clsLower.contains("cashier") ||
            clsLower.contains("remittance") || clsLower.contains("luckymoneyprepare") ||
            clsLower.contains("wxaliteapp") || clsLower.contains("liteapp")
        // 扫码输金额的聚合码页面（带「添加备注 / 去绑定 / 付款给」且非收银台弹窗）不提前挂草稿，防敲数字中途误触发
        if (!isCashierClass && (joined.contains("添加备注") || joined.contains("去绑定"))) {
            return null
        }
        val hasCashierCue = isCashierClass || cashierHints.any { joined.contains(it) }
        if (!hasCashierCue) return null

        val standalone = extractStandaloneAmountLine(cleaned)
        val parserText = if (standalone != null) "金额：$standalone\n$joined" else joined
        val amountCents = extractAmountCents(parserText) ?: return null
        if (amountCents <= 0L) return null

        val merchant = extractMerchant(joined).ifBlank {
            inferAccessibilityMerchant(cleaned).ifBlank {
                when {
                    joined.contains("红包") -> "微信红包"
                    joined.contains("转账") -> if (channel == PaymentChannel.WECHAT) "微信转账" else "支付宝转账"
                    channel == PaymentChannel.WECHAT -> "微信支付"
                    else -> "支付宝付款"
                }
            }
        }
        val isCompactAuthPayState = isCashierClass &&
            (clsLower.contains("liteapp") || clsLower.contains("remittance") || clsLower.contains("walletpay")) &&
            (joined.contains("微信支付") || joined.contains("支付宝")) &&
            !joined.contains("付款方式") &&
            !joined.contains("更改") &&
            !joined.contains("添加备注")
        val sawAuth = cashierAuthHints.any { joined.contains(it) } || isCompactAuthPayState
        return CashierDraft(
            packageName = packageName,
            channel = channel,
            amountCents = amountCents,
            merchant = merchant,
            rawText = cleaned.take(10).joinToString(" | "),
            sawAuthStep = sawAuth,
            type = TransactionType.EXPENSE
        )
    }

    /**
     * Detects a pending transfer receive page (e.g. WeChat RemittanceDetailUI "待你收款 ¥16.00")
     * so clicking the "收款" button can reliably record INCOME even if the user immediately exits
     * back to chat or the post-confirm page omits "已存入零钱".
     */
    fun parsePendingReceiveDraft(
        packageName: String,
        screenLines: List<String>,
        windowClassName: String = ""
    ): CashierDraft? {
        val channel = when (packageName) {
            PKG_WECHAT -> PaymentChannel.WECHAT
            PKG_ALIPAY -> PaymentChannel.ALIPAY
            else -> return null
        }

        val rawCleaned = screenLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (rawCleaned.isEmpty()) return null
        val cleaned = mergeSplitCurrencyLines(rawCleaned)
        val joined = cleaned.joinToString("\n")

        if (isChatOrBillListScreen(windowClassName, cleaned, joined)) return null

        val isPendingReceive = (joined.contains("待你收款") || joined.contains("确认收款") || joined.contains("待确认收款")) &&
            !joined.contains("已收款") && !joined.contains("已存入零钱") && !joined.contains("待对方收款")
        if (!isPendingReceive) return null

        val standalone = extractStandaloneAmountLine(cleaned)
        val parserText = if (standalone != null) "金额：$standalone\n$joined" else joined
        val amountCents = extractAmountCents(parserText) ?: return null
        if (amountCents <= 0L) return null

        val sender = extractMerchant(joined).ifBlank {
            if (channel == PaymentChannel.WECHAT) "微信转账收款" else "支付宝转账收款"
        }
        return CashierDraft(
            packageName = packageName,
            channel = channel,
            amountCents = amountCents,
            merchant = sender,
            rawText = cleaned.take(10).joinToString(" | "),
            sawAuthStep = false,
            type = TransactionType.INCOME
        )
    }

    /**
     * Parses WeChat's official Group Collection detail screen (PaylistAAUI) initiated by the user.
     * Extracts the cumulative "已收到¥XX.XX" amount and a stable collectionKey so the repository
     * can record only the positive incremental delta without double-counting on repeated views.
     */
    fun parseGroupCollectionScreen(
        packageName: String,
        screenLines: List<String>,
        windowClassName: String = ""
    ): GroupCollectionSnapshot? {
        if (packageName != PKG_WECHAT) return null
        val rawCleaned = screenLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (rawCleaned.isEmpty()) return null
        val cleaned = mergeSplitCurrencyLines(rawCleaned)
        val joined = cleaned.joinToString("\n")

        val clsLower = windowClassName.lowercase()
        val isAaScreen = clsLower.contains("paylistaa") || joined.contains("发起的群收款")
        if (!isAaScreen) return null

        // 仅同步「本人作为发起人」的活跃群收款：支持进行中（提醒群成员付款）与已收齐（收到¥XX.XX / 收到的钱将存入零钱）
        val isInitiatorOwned = joined.contains("提醒群成员付款") ||
            joined.contains("停止收款") ||
            joined.contains("已收齐") ||
            joined.contains("收到的钱将存入零钱") ||
            ((joined.contains("已收到") || joined.contains("收到¥") || joined.contains("收到￥")) &&
                joined.contains("人已支付") && !joined.contains("去支付") && !joined.contains("立即支付"))
        if (!isInitiatorOwned) return null
        if (joined.contains("已停止收款") || joined.contains("已过期")) return null

        val receivedMatch = Regex("""(?:已)?收到\s*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""").find(joined)
            ?: return null
        val receivedCents = MoneyFormat.parseToCents(receivedMatch.groupValues[1]) ?: return null
        if (receivedCents <= 0L) return null

        val initiatorLine = cleaned.firstOrNull { it.contains("发起的群收款") }.orEmpty()
        val totalLine = cleaned.firstOrNull { it.contains("共¥") || it.contains("共￥") || it.contains("需收") }.orEmpty()
        val titleLine = cleaned.firstOrNull { line ->
            line.length in 2..24 &&
                line != "更多" &&
                line != "返回" &&
                line != "提醒群成员付款" &&
                line != "停止收款" &&
                line != "已收齐" &&
                !line.contains("发起的群收款") &&
                !line.contains("收到") &&
                !line.contains("未支付") &&
                !line.contains("已支付") &&
                !line.contains("待支付") &&
                !line.contains("存入零钱") &&
                !line.contains("共¥") &&
                !line.contains("共￥") &&
                !line.contains("需收")
        }.orEmpty().ifBlank { "群收款" }

        val key = listOf(initiatorLine, totalLine, titleLine)
            .filter { it.isNotBlank() }
            .joinToString("|")
            .ifBlank { "wechat_aa|$titleLine" }

        return GroupCollectionSnapshot(
            collectionKey = key.take(120),
            title = titleLine,
            receivedCents = receivedCents,
            rawText = cleaned.take(12).joinToString(" | ")
        )
    }

    private fun mergeSplitCurrencyLines(lines: List<String>): List<String> {
        val out = ArrayList<String>(lines.size)
        var i = 0
        val bareNumber = Regex("""^[0-9][0-9,]*(?:\.[0-9]{1,2})?$""")
        while (i < lines.size) {
            val cur = normalizeSpokenAmount(lines[i])
            if ((cur == "¥" || cur == "￥") && i + 1 < lines.size) {
                val next = lines[i + 1].trim()
                if (bareNumber.matches(next)) {
                    out.add("¥$next")
                    i += 2
                    continue
                }
            }
            out.add(cur)
            i++
        }
        return out
    }

    private fun normalizeSpokenAmount(line: String): String {
        if (!line.contains("点") || !line.contains("元")) return line
        return spokenYuanPattern.replace(line) { m ->
            val intPart = m.groupValues[1]
            val d1 = m.groupValues[2]
            val d2 = m.groupValues[3]
            if (d2.isNotEmpty()) "¥$intPart.$d1$d2" else "¥$intPart.$d1"
        }
    }

    private fun extractPayment(
        channel: String,
        title: String,
        text: String,
        combined: String,
        ignoreZeroAmount: Boolean,
        fallbackMerchant: String = ""
    ): ParseOutcome {
        val amountCents = extractAmountCents(combined)
            ?: return ParseOutcome.Unmatched("未识别到有效金额")

        if (ignoreZeroAmount && amountCents <= 0L) {
            return ParseOutcome.Ignored("金额为 0，已按设置忽略")
        }

        val isExplicitIncome = explicitIncomeHints.any { combined.contains(it) } || incomeAmountRegex.containsMatchIn(combined)
        val isExplicitExpense = explicitExpenseHints.any { combined.contains(it) } || expenseAmountRegex.containsMatchIn(combined)
        val isIncome = isExplicitIncome || incomeHints.any { combined.contains(it) }
        val isExpense = isExplicitExpense || expenseHints.any { combined.contains(it) }

        val isGroupCollectionIncome = combined.contains("群收款") &&
            listOf("收到", "到账", "你发起", "已存入", "收齐").any { combined.contains(it) } &&
            !combined.contains("你已向") && !combined.contains("支付成功")

        val type = when {
            combined.contains("退款") -> TransactionType.INCOME
            isGroupCollectionIncome -> TransactionType.INCOME
            isExplicitExpense && !isExplicitIncome -> TransactionType.EXPENSE
            isExplicitIncome && !isExplicitExpense -> TransactionType.INCOME
            isExpense && !isIncome -> TransactionType.EXPENSE
            isIncome && !isExpense -> TransactionType.INCOME
            isExpense -> TransactionType.EXPENSE
            else -> return ParseOutcome.Unmatched("未命中明确的收支关键词")
        }

        val merchant = extractMerchant(combined).ifBlank {
            fallbackMerchant.ifBlank {
                if (channel == PaymentChannel.WECHAT) {
                    if (type == TransactionType.INCOME) "微信收款" else "微信支付"
                } else {
                    if (type == TransactionType.INCOME) "支付宝收款" else "支付宝付款"
                }
            }
        }

        val isRefund = type == TransactionType.INCOME && isRefundText(combined)
        val signature = "${channel}_${type}_${amountCents}_${merchant.take(12).lowercase()}"
        val shortNote = text.replace('\n', ' ').trim().take(60)
        return ParseOutcome.Matched(
            ParsedPayment(
                amountCents = amountCents,
                type = type,
                channel = channel,
                merchant = merchant,
                note = if (shortNote == merchant || shortNote == title) "" else shortNote,
                rawSignature = signature,
                isRefund = isRefund
            )
        )
    }

    internal fun isRefundText(text: String): Boolean {
        if (listOf("退款申请", "申请退款", "待退款", "退款审核").any { text.contains(it) } &&
            !listOf("退款成功", "退款到账", "已退款", "退回", "退款人民币").any { text.contains(it) }
        ) {
            return false
        }
        return listOf("退款", "退回").any { text.contains(it) }
    }

    /**
     * Picks the best matching original expense to offset when a full refund arrives.
     * - Same channel + overlapping merchant wins first
     * - CMB bank refund may offset WeChat/Alipay/CMB expenses (bank card bound in WeChat/Alipay)
     * - WeChat refund will not cross-delete an Alipay expense (and vice versa)
     */
    fun pickRefundTargetExpense(
        refund: ParsedPayment,
        candidates: List<TransactionEntity>
    ): TransactionEntity? {
        if (!refund.isRefund || candidates.isEmpty()) return null

        val eligible = candidates.filter { tx ->
            tx.type == TransactionType.EXPENSE &&
                tx.amountCents == refund.amountCents &&
                isRefundChannelCompatible(refund.channel, tx.channel)
        }
        if (eligible.isEmpty()) return null

        val refundMerchantNorm = normalizeMerchantForMatch(refund.merchant)
        if (refundMerchantNorm.length >= 2) {
            // 1. Same channel + merchant overlap
            val exactSameChannel = eligible.firstOrNull { tx ->
                tx.channel == refund.channel && merchantsOverlap(refundMerchantNorm, tx.merchant)
            }
            if (exactSameChannel != null) return exactSameChannel

            // 2. Compatible channel (e.g. CMB <-> WeChat/Alipay) + merchant overlap
            val crossMerchant = eligible.firstOrNull { tx ->
                merchantsOverlap(refundMerchantNorm, tx.merchant)
            }
            if (crossMerchant != null) return crossMerchant
        }

        // 3. Most recent expense on the exact same channel
        val sameChannelLatest = eligible.firstOrNull { it.channel == refund.channel }
        if (sameChannelLatest != null) return sameChannelLatest

        // 4. Fallback for CMB card refund offsetting recent WeChat/Alipay card spend
        return eligible.firstOrNull()
    }

    private fun isRefundChannelCompatible(refundChannel: String, expenseChannel: String): Boolean {
        if (refundChannel == expenseChannel) return true
        return refundChannel == PaymentChannel.CMB || expenseChannel == PaymentChannel.CMB
    }

    private fun normalizeMerchantForMatch(name: String): String {
        val generic = setOf(
            "微信支付", "微信收款", "支付宝付款", "支付宝收款",
            "招商银行入账", "招商银行消费", "招商银行(微信支付)", "招商银行(支付宝)"
        )
        val trimmed = name.trim()
        if (trimmed in generic) return ""
        return trimmed.lowercase().replace(Regex("""[\s()（）\-_·]"""), "")
    }

    private fun merchantsOverlap(refundNorm: String, expenseMerchant: String): Boolean {
        val expNorm = normalizeMerchantForMatch(expenseMerchant)
        if (expNorm.length < 2 || refundNorm.length < 2) return false
        return expNorm.contains(refundNorm) || refundNorm.contains(expNorm)
    }

    internal fun extractAmountCents(text: String): Long? {
        for (pattern in amountPatterns) {
            val m = pattern.find(text)
            if (m != null) {
                val raw = m.groupValues[1]
                val cents = MoneyFormat.parseToCents(raw)
                if (cents != null && cents >= 0L && cents <= 100_000_000_00L) {
                    return cents
                }
            }
        }
        return null
    }

    private fun isOfficialWeChatPaymentNotification(title: String, text: String): Boolean {
        val t = title.trim()
        val body = text.trim()
        if (wechatOfficialTitles.any { t.contains(it) }) return true
        // 系统折叠通知偶见标题为“微信”，但正文必须是官方支付凭证且非群聊/私聊发言格式
        if (t == "微信" || t.isBlank()) {
            val looksLikeChatMsg = body.startsWith("[") && body.contains(":")
            if (looksLikeChatMsg) return false
            return listOf("微信支付凭证", "微信支付收款", "付款金额", "支付成功", "扣费凭证", "收款到账").any {
                body.contains(it)
            }
        }
        return false
    }

    private fun isChatOrBillListScreen(
        windowClassName: String,
        cleaned: List<String>,
        joined: String
    ): Boolean {
        val cls = windowClassName.lowercase()
        if (cls.isNotBlank() && blockedAccessibilityClassHints.any { cls.contains(it) }) {
            return true
        }
        if (chatScreenMarkers.any { joined.contains(it) }) {
            return true
        }
        if (billListMarkers.any { joined.contains(it) }) {
            return true
        }
        // 群聊窗口标题通常在最顶部带人数括号，如 “相亲相爱一家人(28)”，需排除银行卡尾号如 “招商银行储蓄卡(1234)”
        val hasGroupTitle = cleaned.take(3).any { line ->
            groupTitlePattern.matches(line) &&
                !line.contains("银行") &&
                !line.contains("储蓄卡") &&
                !line.contains("信用卡") &&
                !line.contains("尾号")
        }
        if (hasGroupTitle &&
            !joined.contains("支付成功") &&
            !joined.contains("付款成功") &&
            !joined.contains("已存入零钱") &&
            cashierHints.none { joined.contains(it) }
        ) {
            return true
        }
        return false
    }

    /**
     * Returns true when a screen contains an explicit transaction date/time older than 10 minutes
     * (e.g. user is browsing historical bill details, old transfer details, or old red packets).
     */
    internal fun containsStaleTransactionDate(text: String, nowMillis: Long): Boolean {
        val matches = fullDateTimePattern.findAll(text).toList()
        if (matches.isEmpty()) return false
        var latestFoundMillis = Long.MIN_VALUE
        for (m in matches) {
            val year = m.groupValues[1].toIntOrNull() ?: continue
            val month = m.groupValues[2].toIntOrNull() ?: continue
            val day = m.groupValues[3].toIntOrNull() ?: continue
            if (month !in 1..12 || day !in 1..31) continue
            val hour = m.groupValues[4].toIntOrNull()
            val minute = m.groupValues[5].toIntOrNull()
            val second = m.groupValues[6].toIntOrNull() ?: 0
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.YEAR, year)
                set(java.util.Calendar.MONTH, month - 1)
                set(java.util.Calendar.DAY_OF_MONTH, day)
                if (hour != null && minute != null) {
                    set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                    set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
                    set(java.util.Calendar.SECOND, second.coerceIn(0, 59))
                } else {
                    // Date-only timestamp: treat end of that day so "today" isn't falsely flagged
                    set(java.util.Calendar.HOUR_OF_DAY, 23)
                    set(java.util.Calendar.MINUTE, 59)
                    set(java.util.Calendar.SECOND, 59)
                }
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val ts = cal.timeInMillis
            if (ts > latestFoundMillis) latestFoundMillis = ts
        }
        if (latestFoundMillis == Long.MIN_VALUE) return false
        return nowMillis - latestFoundMillis > STALE_TRANSACTION_MS
    }

    private const val STALE_TRANSACTION_MS = 10L * 60L * 1000L

    private fun extractStandaloneAmountLine(lines: List<String>): String? {
        for (raw in lines) {
            val m = standaloneAmountPattern.find(raw.trim()) ?: continue
            val cents = MoneyFormat.parseToCents(m.groupValues[1]) ?: continue
            if (cents > 0L && cents <= 100_000_000_00L) return m.groupValues[1]
        }
        return null
    }

    internal fun extractMerchant(text: String): String {
        for (pattern in merchantPatterns) {
            val m = pattern.find(text)
            if (m != null) {
                val candidate = m.groupValues[1]
                    .trim()
                    .trimEnd('。', '，', ',', '.', '!', '！', ')', '）', ']')
                    .removePrefix("「").removeSuffix("」")
                    .removePrefix("【").removeSuffix("】")
                    .trim()
                if (candidate.isNotEmpty() &&
                    candidate !in merchantStopwords &&
                    !candidate.endsWith("方式") &&
                    !candidate.endsWith("时间") &&
                    !candidate.contains("：") &&
                    !candidate.contains(":") &&
                    !candidate.matches(Regex("""^[0-9:\-/年月日\s]+$""")) &&
                    !candidate.matches(Regex("""^[¥￥0-9.,元\s]+$"""))
                ) {
                    return candidate.take(28)
                }
            }
        }
        return ""
    }

    private fun inferAccessibilityMerchant(lines: List<String>): String {
        val skipExact = setOf(
            "支付成功", "付款成功", "收款成功", "已完成支付", "支付完成", "交易完成",
            "完成", "确定", "返回", "账单详情", "确认支付", "立即支付", "确认付款", "立即付款",
            "付款方式", "零钱", "零钱通", "花呗", "余额宝", "商家服务", "请输入支付密码",
            "使用密码", "支付", "付款",
            "支付方式", "微信支付", "支付宝", "全部账单", "查看详情", "电子发票",
            "商户全称", "商户名称", "收款方", "收款商户", "商品", "商品说明",
            "金额", "实付", "支付时间", "付款时间", "交易时间", "取消", "关闭"
        )
        val skipContains = listOf(
            "支付成功", "付款成功", "收款成功", "已完成支付", "支付完成", "交易完成",
            "向商家付款", "付款给", "付款方式", "支付方式", "支付时间", "交易时间",
            "交易单号", "商户单号", "立减", "优惠", "抵扣", "摇一摇", "推荐",
            "指纹", "密码", "面容", "优先使用", "已存入", "查看零钱",
            "单指双击", "已选择", "按钮"
        )
        for (line in lines) {
            if (line.length in 2..28 &&
                line !in skipExact &&
                !skipContains.any { line.contains(it) } &&
                !line.startsWith("¥") &&
                !line.startsWith("￥") &&
                !line.matches(Regex("""^-?[0-9.,]+元?$""")) &&
                !line.matches(Regex("""^[0-9:\-/年月日\s]+$"""))
            ) {
                return line
            }
        }
        return ""
    }
}
