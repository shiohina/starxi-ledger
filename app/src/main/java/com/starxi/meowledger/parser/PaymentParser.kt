package com.starxi.meowledger.parser

import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionType

data class ParsedPayment(
    val amountCents: Long,
    val type: String,
    val channel: String,
    val merchant: String,
    val note: String,
    val rawSignature: String
)

sealed class ParseOutcome {
    data class Matched(val payment: ParsedPayment) : ParseOutcome()
    data class Ignored(val reason: String) : ParseOutcome()
    data class Unmatched(val reason: String) : ParseOutcome()
}

object PaymentParser {

    const val PKG_WECHAT = "com.tencent.mm"
    const val PKG_ALIPAY = "com.eg.android.AlipayGphone"

    private val promoKeywords = listOf(
        "立减金", "红包待领取", "领取红包", "蚂蚁森林", "蚂蚁庄园", "芭芭农场",
        "签到领", "免费领", "最高可借", "花呗额度", "借呗", "还款提醒",
        "账单已出", "账单提醒", "优惠券", "代金券", "会员到期", "即将过期",
        "去领取", "点击查看详情领取", "福利来袭", "抽奖"
    )

    private val internalTransferKeywords = listOf(
        "余额宝转入", "余额宝转出", "转入余额宝", "从余额宝转出",
        "零钱通转入", "零钱通转出", "转入零钱通", "零钱提现",
        "提现到账", "提现申请", "余额充值", "零钱充值", "亲属卡额度"
    )

    private val wechatVoucherHints = listOf(
        "微信支付", "微信收款助手", "服务通知",
        "已支付", "付款金额", "支付凭证", "扣费凭证", "支付成功",
        "收款到账", "微信支付收款", "免密支付", "退款到账", "转账已收款"
    )

    private val incomeHints = listOf(
        "收款到账", "成功收款", "已收款", "收款通知", "收到一笔",
        "收到转账", "转账已收款", "退款成功", "退款到账", "已退款",
        "微信收款助手", "收钱码收款", "收款金额", "入账"
    )

    private val expenseHints = listOf(
        "付款成功", "支付成功", "已支付", "付款金额", "消费",
        "支出", "扣款", "扣费", "免密支付", "向", "付款给",
        "花呗付款", "交易提醒", "支付凭证", "订单支付", "已付款"
    )

    private val amountPatterns = listOf(
        Regex("""(?:付款金额|支付金额|收款金额|消费金额|扣款金额|退款金额|金额)[：:\s]*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""[¥￥]\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:支付|付款|消费|支出|收款|扣款|扣费|退款|到账|转账|RMB|CNY)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*元?"""),
        Regex("""([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*元""")
    )

    private val merchantPatterns = listOf(
        Regex("""(?:收款方|商户名称|收款商户|商户|商家|交易对方)[：:\s]+([^\n\r,，。；;]{1,32})"""),
        Regex("""向\s*([^\s,，。；;：:]{1,28}?)\s*(?:付款|支付|转账)"""),
        Regex("""在\s*([^\s,，。；;：:]{1,28}?)\s*(?:消费|付款|支付)"""),
        Regex("""付款给\s*([^\s,，。；;：:]{1,28})"""),
        Regex("""来自\s*([^\s,，。；;：:]{1,28}?)\s*(?:的转账|的收款|的付款)"""),
        Regex("""([^\s,，。；;：:]{1,24}?)\s*向你(?:转账|付款)""")
    )

    fun parseNotification(
        packageName: String,
        title: String,
        text: String,
        ignoreZeroAmount: Boolean = true,
        ignoreInternalTransfer: Boolean = true
    ): ParseOutcome {
        val channel = when (packageName) {
            PKG_WECHAT -> PaymentChannel.WECHAT
            PKG_ALIPAY -> PaymentChannel.ALIPAY
            else -> return ParseOutcome.Ignored("非微信/支付宝通知")
        }

        val cleanTitle = title.trim()
        val cleanText = text.trim()
        val combined = "$cleanTitle\n$cleanText".trim()
        if (combined.isBlank()) return ParseOutcome.Unmatched("空通知内容")

        if (promoKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("营销或提醒类通知")
        }

        if (ignoreInternalTransfer && internalTransferKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("内部资金划转（余额宝/零钱通/提现）")
        }

        if (channel == PaymentChannel.WECHAT) {
            val isPaymentRelated = wechatVoucherHints.any { combined.contains(it) }
            if (!isPaymentRelated) {
                return ParseOutcome.Ignored("普通微信聊天或非支付通知")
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

    fun parseAccessibilityScreen(
        packageName: String,
        screenLines: List<String>,
        ignoreZeroAmount: Boolean = true,
        ignoreInternalTransfer: Boolean = true
    ): ParseOutcome {
        val channel = when (packageName) {
            PKG_WECHAT -> PaymentChannel.WECHAT
            PKG_ALIPAY -> PaymentChannel.ALIPAY
            else -> return ParseOutcome.Ignored("非微信/支付宝界面")
        }

        val cleaned = screenLines.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return ParseOutcome.Unmatched("无有效节点文本")

        val joined = cleaned.joinToString("\n")
        val hasCompletionAnchor = cleaned.any { line ->
            line == "支付成功" || line == "付款成功" || line == "收款成功" ||
                line.contains("支付成功") || line.contains("付款成功")
        }
        if (!hasCompletionAnchor) {
            return ParseOutcome.Unmatched("非支付完成页面")
        }

        if (ignoreInternalTransfer && internalTransferKeywords.any { joined.contains(it) }) {
            return ParseOutcome.Ignored("内部资金划转页面")
        }

        // Try to infer merchant from lines immediately adjacent to "支付成功" / amount line
        val fallbackMerchant = inferAccessibilityMerchant(cleaned)
        return extractPayment(
            channel = channel,
            title = if (channel == PaymentChannel.WECHAT) "微信支付成功" else "支付宝付款成功",
            text = joined,
            combined = joined,
            ignoreZeroAmount = ignoreZeroAmount,
            fallbackMerchant = fallbackMerchant
        )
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

        val isIncome = incomeHints.any { combined.contains(it) }
        val isExpense = expenseHints.any { combined.contains(it) }

        val type = when {
            isIncome && !isExpense -> TransactionType.INCOME
            isIncome && combined.contains("退款") -> TransactionType.INCOME
            isIncome && (combined.contains("收款") || combined.contains("收到")) -> TransactionType.INCOME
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

        val signature = "${channel}_${type}_${amountCents}_${merchant.take(12).lowercase()}"
        val shortNote = text.replace('\n', ' ').trim().take(60)
        return ParseOutcome.Matched(
            ParsedPayment(
                amountCents = amountCents,
                type = type,
                channel = channel,
                merchant = merchant,
                note = if (shortNote == merchant || shortNote == title) "" else shortNote,
                rawSignature = signature
            )
        )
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
                if (candidate.isNotEmpty() && !candidate.matches(Regex("""^[¥￥0-9.,元\s]+$"""))) {
                    return candidate.take(28)
                }
            }
        }
        return ""
    }

    private fun inferAccessibilityMerchant(lines: List<String>): String {
        val skipExact = setOf(
            "支付成功", "付款成功", "完成", "确定", "返回", "账单详情",
            "付款方式", "零钱", "零钱通", "花呗", "余额宝", "商家服务",
            "微信支付", "支付宝", "全部账单", "查看详情", "电子发票"
        )
        for (line in lines) {
            if (line.length in 2..24 &&
                line !in skipExact &&
                !line.startsWith("¥") &&
                !line.startsWith("￥") &&
                !line.matches(Regex("""^[0-9.,]+元?$""")) &&
                !line.contains("立减") &&
                !line.contains("优惠") &&
                !line.contains("摇一摇") &&
                !line.contains("推荐")
            ) {
                return line
            }
        }
        return ""
    }
}
