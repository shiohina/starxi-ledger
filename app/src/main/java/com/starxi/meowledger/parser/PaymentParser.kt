package com.starxi.meowledger.parser

import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.RecordSource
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
    val isAuthSubmitting: Boolean = false,
    val sourceClassName: String = "",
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
    const val PKG_UNIONPAY = "com.unionpay"
    const val PKG_CMB = "cmb.pb"
    const val PKG_CMB_LIFE = "com.cmbchina.ccd.pluto.cmbActivity"

    val BANK_APP_PACKAGES: Map<String, String> = mapOf(
        PKG_CMB to "招商银行",
        PKG_CMB_LIFE to "招商银行",
        "com.icbc" to "工商银行",
        "com.chinamworld.main" to "建设银行",
        "com.android.bankabc" to "农业银行",
        "com.chinamworld.bocmbci" to "中国银行",
        "com.bankcomm.Bankcomm" to "交通银行",
        "com.yitong.mbank.psbc" to "邮储银行",
        "com.pingan.paces.ccms" to "平安银行",
        "cn.com.spdb.mobilebank.per" to "浦发银行",
        "com.ecitic.bank.mobile" to "中信银行",
        "com.cebbank.mobile.cemb" to "光大银行",
        "cn.com.cmbc.newmbank" to "民生银行",
        "com.cgbchina.xpt" to "广发银行",
        "com.cib.cibmb" to "兴业银行"
    )

    private val BANK_SMS_SIGNATURES: List<Pair<String, List<String>>> = listOf(
        "招商银行" to listOf("95555", "招商银行", "招行"),
        "工商银行" to listOf("95588", "工商银行", "工行"),
        "建设银行" to listOf("95533", "建设银行", "建行"),
        "农业银行" to listOf("95599", "农业银行", "农行"),
        "中国银行" to listOf("95566", "中国银行", "中行"),
        "交通银行" to listOf("95559", "交通银行", "交行"),
        "邮储银行" to listOf("95580", "邮储银行", "邮政储蓄"),
        "平安银行" to listOf("95511", "平安银行"),
        "浦发银行" to listOf("95528", "浦发银行"),
        "中信银行" to listOf("95558", "中信银行"),
        "光大银行" to listOf("95595", "光大银行"),
        "民生银行" to listOf("95568", "民生银行"),
        "广发银行" to listOf("95508", "广发银行"),
        "兴业银行" to listOf("95561", "兴业银行"),
        "农商银行" to listOf("966866", "农商银行", "农村商业银行")
    )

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

    fun isBankAppPackage(packageName: String): Boolean =
        packageName in BANK_APP_PACKAGES

    fun isUnionPayPackage(packageName: String): Boolean =
        packageName == PKG_UNIONPAY

    fun isSmsPackage(packageName: String): Boolean {
        if (packageName in SMS_PACKAGES) return true
        val lower = packageName.lowercase()
        return lower.endsWith(".mms") || lower.contains("messaging") || lower.endsWith(".sms")
    }

    fun isCmbOrSmsPackage(packageName: String): Boolean =
        isBankAppPackage(packageName) || isSmsPackage(packageName)

    fun looksLikeCmbSms(title: String, text: String): Boolean {
        val combined = "$title $text"
        return combined.contains("95555") ||
            combined.contains("招商银行") ||
            combined.contains("招行")
    }

    fun detectBankNameFromSms(title: String, text: String): String? {
        val combined = "$title $text"
        for ((bankName, markers) in BANK_SMS_SIGNATURES) {
            if (markers.any { combined.contains(it) }) return bankName
        }
        return null
    }

    fun looksLikeBankSms(title: String, text: String): Boolean =
        detectBankNameFromSms(title, text) != null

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
        "付款成功", "支付成功", "成功付款", "已完成支付", "支付完成", "付款完成", "已付款给",
        "已支付", "已支出", "已扣款", "已扣费", "自动扣费", "委托代扣",
        "付款金额", "支付金额", "实付", "你已向", "成功收款",
        "收款到账", "扣款", "消费", "免密支付", "花呗付款", "交易提醒",
        "支付凭证", "扣费凭证", "付款给", "转账成功", "已转账",
        "转账到账", "转账已收款", "收到转账", "向你转账", "转账给你",
        "已存入零钱", "已收款", "已退回", "退款到账", "退款成功", "过期退还"
    )

    // 直接带金额的动宾短语（如「付款12.50元（红包抵扣1.00元）」），也算强支付信号
    private val strongPaymentRegex = Regex("""(?:付款|支付|消费|支出|扣款|扣费|收款|转账|转出|入账|转入|退回|退款)\s*(?:人民币)?\s*[¥￥]?\s*[0-9]""")
    private val expenseAmountRegex = Regex("""(?:付款|支付|消费|支出|扣款|扣费|转出|转账给|向[^，。\n]{1,18}?转账)\s*(?:人民币)?\s*[¥￥]?\s*[0-9]""")
    private val incomeAmountRegex = Regex("""(?:收款|入账|转入|退款|退回|退还|到账|收到转账)\s*(?:人民币)?\s*[¥￥]?\s*[0-9]""")

    // 始终属于内部资金划转（还款/提现/充值/理财互转，绝不重复算消费）
    private val strictInternalTransferKeywords = listOf(
        "零钱提现", "提现到账", "提现申请", "银行卡提现", "提现至银行卡",
        "转出到银行卡", "转入银行卡", "余额提现", "余额充值", "零钱充值",
        "亲属卡额度", "信用卡还款", "花呗还款", "花呗自动还款", "自动还款",
        "借呗还款", "白条还款", "账单还款", "还信用卡", "还花呗",
        "余利宝转入", "余利宝转出", "朝朝宝转入", "朝朝宝转出",
        "转入朝朝宝", "从朝朝宝转出"
    )

    // 余额宝/零钱通互转词：无购物/退款语境时算内部划转，避免误杀「用余额宝付款」或「退款转入余额宝」
    private val fundPoolTransferKeywords = listOf(
        "余额宝转入", "余额宝转出", "转入余额宝", "从余额宝转出",
        "零钱通转入", "零钱通转出", "转入零钱通", "从零钱通转出"
    )

    private val internalTransferKeywords = strictInternalTransferKeywords + fundPoolTransferKeywords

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

    // 仅保留单笔历史账单详情页独有词（绝不放「交易单号/商户单号」，因为很多线下聚合码实时支付成功页也会印单号！）
    private val billDetailMarkers = listOf(
        "账单详情", "对订单有疑惑", "对此订单有疑问", "在此商户的交易", "账单服务", "申请电子回单"
    )

    private val blockedAccessibilityClassHints = listOf(
        "launcherui", "chattingui", "walletorderlist", "billlist", "orderlist",
        "timelineui", "snsui", "addressui", "searchui"
    )

    private val groupTitlePattern = Regex(""".+\(\d{2,4}\)$""")
    private val fullDateTimePattern = Regex("""(20\d{2})[-/年](\d{1,2})[-/月](\d{1,2})日?(?:\s+(\d{1,2}):(\d{2})(?::(\d{2}))?)?""")
    private val monthDayTimePattern = Regex("""(?<!\d)(1[0-2]|0?[1-9])[-/月](3[01]|[12]\d|0?[1-9])日?\s+(\d{1,2}):(\d{2})(?::(\d{2}))?""")
    private val waitingPeerConfirmRegex = Regex("""待(?!你)[^\n\r]{1,24}?确认收款""")
    private val othersTransferMarkers = listOf(
        "对方已收款", "对方已收钱", "已被领取", "已被领完", "已退还", "已过期"
    )

    // 明确的「本人收入」信号（剔除裸“已收款/收款”，防止“对方已收款/待对方收款/收款方”把支出误判成收入）
    private val explicitIncomeHints = listOf(
        "收款到账", "收款成功", "成功收款", "你已收款", "收款通知", "收到一笔",
        "收到转账", "向你转账", "转账给你", "收到你的", "向你付款",
        "群收款到账", "群收款已到账", "已收到群收款", "群收款收款", "你发起的群收款",
        "退款成功", "退款到账", "已退款", "已退回", "退回零钱", "退回至", "退回余额", "退回银行卡",
        "过期退还", "已退还", "退货成功",
        "已存入零钱", "已存入余额", "已存入你的零钱",
        "微信收款助手", "收钱码收款", "入账", "转入人民币"
    )

    // 明确的「本人支出」信号
    private val explicitExpenseHints = listOf(
        "待对方收款", "对方已收款", "对方已收钱", "转账给", "转给", "转账汇出",
        "转出", "你已向", "已付款给", "付款给", "向商家付款",
        "付款成功", "支付成功", "成功付款", "已完成支付", "支付完成", "付款完成", "已支付",
        "付款金额", "支付金额", "实付金额", "实际支付", "消费", "支出", "扣款", "扣费", "免密支付", "自动扣费", "委托代扣",
        "花呗付款", "订单支付", "已付款", "转账成功", "已转账",
        "快捷支付", "银联消费"
    )

    private val incomeHints = explicitIncomeHints

    private val expenseHints = explicitExpenseHints + listOf("向", "交易提醒", "支付凭证")

    private val amountPatterns = listOf(
        // 最高优先级：实付金额独立匹配，彻底避免「支付金额：¥15.80，实付金额：¥12.50」被左匹配错抓原价
        Regex("""(?:实付(?:金额|款)?|实际支付|实际付款)\s*[：:]?\s*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        // 次优先：明确带金额标签或动宾短语
        Regex("""(?:付款金额|支付金额|已支付|向[^，。\n]{1,24}?(?:付款|转账)|收款金额|转账金额|消费人民币|支出人民币|扣款人民币|入账人民币|转入人民币|退款人民币|快捷支付人民币)\s*[：:]?\s*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:付款金额|支付金额|收款金额|消费金额|扣款金额|退款金额|金额)[：:\s]*[+-]?\s*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""[¥￥]\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""),
        Regex("""(?:支付|付款|消费|支出|收款|扣款|扣费|退款|退回|退还|到账|转账|实付|入账|转入|转出|人民币|RMB|CNY)\s*(?:\([^)]{1,14}\)|（[^）]{1,14}）)?\s*[¥￥]?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*元?"""),
        Regex("""([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*元""")
    )

    // 已确认支付成功页上，¥/元 缺失时允许的独立金额行（区分正数行与负数行，排除日期/时间/长单号及优惠抵扣行）
    private val positiveStandaloneAmountPattern = Regex("""^([0-9]{1,6}\.[0-9]{2})$""")
    private val negativeStandaloneAmountPattern = Regex("""^-([0-9]{1,6}\.[0-9]{2})$""")
    private val discountLineMarkers = listOf("立减", "优惠", "抵扣", "红包", "满减", "代金券", "优惠券", "折扣")

    private val merchantPatterns = listOf(
        Regex("""(?:商户全称|商户名称|收款商户|退款商户|商家名称|收款方|商户简称|交易对方|商户|商家)[：:\s]+([^\n\r,，。；;]{1,32})"""),
        Regex("""(?:商户|商家)([^\s,，。；;：:]{2,24}?)(?:已退回|已退款|向你退款|退款)"""),
        Regex("""向\s*([^\s,，。；;：:]{1,28}?)\s*(?:付款|支付|转账)"""),
        Regex("""在\s*(?:商户|商家)?([^\s,，。；;：:]{1,28}?)\s*(?:消费|付款|支付)"""),
        Regex("""(?:已付款给|付款给|转账给|转给)\s*([^\s,，。；;：:]{1,28})"""),
        Regex("""来自\s*([^\s,，。；;：:]{1,28}?)\s*(?:的转账|的收款|的付款|的红包|的退款)"""),
        Regex("""([^\s,，。；;：:]{1,24}?)\s*向你(?:转账|付款|退款)"""),
        Regex("""待(?!你|对方)([^\s,，。；;：:]{1,24}?)确认收款"""),
        Regex("""([^\s,，。；;：:]{1,20}?)\s*的红包""")
    )

    private val merchantStopwords = setOf(
        "商家", "商户", "店家", "收款方", "对方", "个人",
        "付款方式", "支付方式", "零钱", "零钱通", "花呗", "余额宝",
        "完成", "账单详情", "付款", "支付", "微信", "支付宝"
    )

    private val completionAnchors = listOf(
        "支付成功", "付款成功", "成功付款", "收款成功", "已完成支付", "支付完成", "付款完成",
        "已支付", "已付款给", "交易完成", "交易成功", "转账成功", "收钱成功"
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
        if (isUnionPayPackage(packageName)) {
            if (!enableCmbFallback) return ParseOutcome.Ignored("银行卡与云闪付兜底已关闭")
            return parseUnionPayNotification(title, text, ignoreZeroAmount, ignoreInternalTransfer)
        }

        if (isCmbOrSmsPackage(packageName)) {
            if (!enableCmbFallback) return ParseOutcome.Ignored("银行卡与云闪付兜底已关闭")
            return parseBankNotification(packageName, title, text, ignoreZeroAmount, ignoreInternalTransfer)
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

        if (isPendingRefundApplication(combined)) {
            return ParseOutcome.Ignored("退款申请或审核中，到账后再自动处理")
        }

        if (hardPromoKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("营销或提醒类通知")
        }

        if (ignoreInternalTransfer && isInternalTransferText(combined)) {
            return ParseOutcome.Ignored("内部资金划转（还款/提现/余额宝零钱通互转）")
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
        } else if (channel == PaymentChannel.ALIPAY) {
            val hasAlipayTxCue = hasStrongPayment ||
                explicitIncomeHints.any { combined.contains(it) } ||
                explicitExpenseHints.any { combined.contains(it) } ||
                isRefundText(combined) ||
                combined.contains("转账")
            if (!hasAlipayTxCue) {
                return ParseOutcome.Ignored("支付宝非交易类通知")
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

    private fun parseUnionPayNotification(
        title: String,
        text: String,
        ignoreZeroAmount: Boolean,
        ignoreInternalTransfer: Boolean
    ): ParseOutcome {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        val combined = "$cleanTitle\n$cleanText".trim()
        if (combined.isBlank()) return ParseOutcome.Unmatched("空通知内容")

        if (isPendingRefundApplication(combined)) {
            return ParseOutcome.Ignored("云闪付退款申请或审核中")
        }
        if (hardPromoKeywords.any { combined.contains(it) } || cmbIgnoreKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("云闪付非交易或营销提醒")
        }
        if (ignoreInternalTransfer && isInternalTransferText(combined)) {
            return ParseOutcome.Ignored("云闪付内部资金划转或还款")
        }

        val amountCents = extractAmountCents(combined)
            ?: return ParseOutcome.Ignored("云闪付通知无有效金额")
        if (ignoreZeroAmount && amountCents <= 0L) {
            return ParseOutcome.Ignored("金额为 0，已按设置忽略")
        }

        val isIncome = listOf("退款", "退货", "退回", "入账", "收款", "到账").any { combined.contains(it) }
        val isExpense = listOf("消费", "付款", "支付", "扣款", "扣费", "支出", "乘车", "转出", "转账").any { combined.contains(it) }
        val type = when {
            isRefundText(combined) || combined.contains("退货") -> TransactionType.INCOME
            isIncome && !isExpense -> TransactionType.INCOME
            isExpense -> TransactionType.EXPENSE
            else -> return ParseOutcome.Ignored("云闪付非交易类通知")
        }

        val merchant = extractMerchant(combined).ifBlank {
            if (type == TransactionType.INCOME) "云闪付入账" else "云闪付消费"
        }
        val isRefund = type == TransactionType.INCOME && (isRefundText(combined) || combined.contains("退货"))
        val signature = "${PaymentChannel.UNIONPAY}_${type}_${amountCents}_${merchant.take(12).lowercase()}"
        return ParseOutcome.Matched(
            ParsedPayment(
                amountCents = amountCents,
                type = type,
                channel = PaymentChannel.UNIONPAY,
                merchant = merchant,
                note = cleanText.replace('\n', ' ').trim().take(60),
                rawSignature = signature,
                isRefund = isRefund
            )
        )
    }

    private fun parseBankNotification(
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

        val bankName = when {
            isSmsPackage(packageName) -> detectBankNameFromSms(cleanTitle, cleanText)
                ?: return ParseOutcome.Ignored("非主流银行动账短信")
            else -> BANK_APP_PACKAGES[packageName] ?: "银行卡"
        }
        val channel = if (bankName == "招商银行" || isCmbPackage(packageName)) {
            PaymentChannel.CMB
        } else {
            PaymentChannel.BANK
        }

        if (isPendingRefundApplication(combined)) {
            return ParseOutcome.Ignored("${bankName}退款申请或审核中")
        }

        if (cmbIgnoreKeywords.any { combined.contains(it) }) {
            return ParseOutcome.Ignored("${bankName}非动账提醒或验证码")
        }

        if (ignoreInternalTransfer && isInternalTransferText(combined)) {
            return ParseOutcome.Ignored("内部资金划转或信用卡还款")
        }

        val amountCents = extractAmountCents(combined)
            ?: return ParseOutcome.Ignored("${bankName}通知无有效金额")

        if (ignoreZeroAmount && amountCents <= 0L) {
            return ParseOutcome.Ignored("金额为 0，已按设置忽略")
        }

        val isIncome = listOf("入账", "转入", "退款", "退货", "收款入账", "收款到账", "退回", "退还", "工资", "代发", "收入").any { combined.contains(it) }
        val isExpense = listOf("消费", "支出", "扣款", "扣费", "付款", "快捷支付", "银联", "转出", "转账汇出", "代扣", "财付通", "支付宝", "美团", "抖音", "网银支付", "POS").any {
            combined.contains(it)
        }
        val type = when {
            isIncome && !isExpense -> TransactionType.INCOME
            isIncome && (combined.contains("入账") || combined.contains("退款") || combined.contains("退回") || combined.contains("退货") || combined.contains("转入") || combined.contains("收入")) -> TransactionType.INCOME
            isExpense -> TransactionType.EXPENSE
            else -> return ParseOutcome.Unmatched("${bankName}通知未命中收支关键词")
        }

        val merchant = extractMerchant(combined).ifBlank {
            when {
                combined.contains("财付通") || combined.contains("微信") -> "${bankName}(微信支付)"
                combined.contains("支付宝") -> "${bankName}(支付宝)"
                combined.contains("云闪付") || combined.contains("银联") -> "${bankName}(云闪付)"
                type == TransactionType.INCOME -> "${bankName}入账"
                else -> "${bankName}消费"
            }
        }
        val isRefund = type == TransactionType.INCOME && (isRefundText(combined) || combined.contains("退货"))
        val signature = "${channel}_${type}_${amountCents}_${merchant.take(12).lowercase()}"
        return ParseOutcome.Matched(
            ParsedPayment(
                amountCents = amountCents,
                type = type,
                channel = channel,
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

        // 0. 严禁把微信/支付宝聊天主界面、群聊窗口、账单列表或单笔历史账单详情页当成新交易入账
        if (isBillDetailScreen(joined)) {
            return ParseOutcome.Ignored("单笔历史账单详情页，非实时交易完成页")
        }
        if (isChatOrBillListScreen(windowClassName, cleaned, joined)) {
            return ParseOutcome.Ignored("聊天窗口或历史账单列表，非独立交易结果页")
        }
        val isPendingReceiveScreen = isPendingSelfReceiveText(joined)
        if (!isPendingReceiveScreen && containsStaleTransactionDate(joined, nowMillis)) {
            return ParseOutcome.Ignored("历史账单或历史交易记录，跳过不记")
        }

        if (ignoreInternalTransfer && isInternalTransferText(joined)) {
            return ParseOutcome.Ignored("内部资金划转页面")
        }

        // 1. 微信/支付宝拆红包入账页（必须含红包/手气最佳且非退款，避免误吞收款码到账或退款页）
        val isRedPacketCompose = joined.contains("塞钱进红包") || (joined.contains("发红包") && !joined.contains("已存入") && !joined.contains("支付成功"))
        val isRedPacketReceived = !isRedPacketCompose &&
            !isRefundText(joined) &&
            (joined.contains("已存入零钱") || joined.contains("已存入余额")) &&
            (joined.contains("红包") || joined.contains("个红包") || joined.contains("手气最佳"))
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

        // 2. 微信/支付宝转账待本人确认收款页不提前入账（严格排除「待对方/待XX确认收款」发出转账页）
        if (isPendingSelfReceiveText(joined)) {
            return ParseOutcome.Unmatched("转账待确认收款，确认后自动入账")
        }

        // 3. 微信/支付宝发出转账完成页（优先判断，防止含「待对方收款 / 待XX确认收款」被后续收款分支误判）
        val isWaitingPeerConfirmResult = waitingPeerConfirmRegex.containsMatchIn(joined) &&
            (cleaned.any { it == "完成" } || joined.contains("支付成功") || joined.contains("付款成功") || joined.contains("转账成功"))
        val isTransferSent = (joined.contains("待对方收款") || joined.contains("转账成功") ||
            isWaitingPeerConfirmResult ||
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

        if (isBillDetailScreen(joined) || isChatOrBillListScreen(windowClassName, cleaned, joined)) {
            return null
        }

        // Already a completion screen or a pending receive screen — never arm as expense cashier
        if (completionAnchors.any { joined.contains(it) } ||
            joined.contains("已存入零钱") ||
            waitingPeerConfirmRegex.containsMatchIn(joined) ||
            isPendingSelfReceiveText(joined) ||
            joined.contains("1天内未确认")
        ) {
            return null
        }
        if (isInternalTransferText(joined)) {
            return null
        }

        val clsLower = windowClassName.lowercase()
        val isCashierClass = clsLower.contains("walletpay") || clsLower.contains("cashier") ||
            clsLower.contains("remittance") || clsLower.contains("luckymoneyprepare") ||
            clsLower.contains("wxaliteapp") || clsLower.contains("liteapp")
        val hasActiveCashierOverlayCue = listOf(
            "使用密码", "请输入支付密码", "确认支付", "立即支付", "确认付款", "立即付款", "付款方式", "使用指纹", "指纹验证"
        ).any { joined.contains(it) }
        // 扫码输金额的聚合码页面（带「添加备注 / 去绑定」且尚未弹起微信/支付宝收银台）不提前挂草稿，防敲数字中途误触发；
        // 一旦真正弹起收银台（含使用密码/付款方式/确认支付），即使底层窗口仍残留「添加备注」也不再拦住收银台草稿
        if (!isCashierClass && !hasActiveCashierOverlayCue && (joined.contains("添加备注") || joined.contains("去绑定"))) {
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
            (clsLower.contains("liteapp") || clsLower.contains("remittance") ||
                clsLower.contains("walletpay") || clsLower.contains("luckymoney")) &&
            (joined.contains("微信支付") || joined.contains("支付宝")) &&
            !joined.contains("付款方式") &&
            !joined.contains("更改") &&
            !joined.contains("添加备注") &&
            !joined.contains("使用密码") &&
            !joined.contains("请输入支付密码") &&
            !joined.contains("确认支付") &&
            !joined.contains("立即支付")
        val sawAuth = cashierAuthHints.any { joined.contains(it) } || isCompactAuthPayState
        return CashierDraft(
            packageName = packageName,
            channel = channel,
            amountCents = amountCents,
            merchant = merchant,
            rawText = cleaned.take(10).joinToString(" | "),
            sawAuthStep = sawAuth,
            isAuthSubmitting = isCompactAuthPayState,
            sourceClassName = windowClassName,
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

        if (!isPendingSelfReceiveText(joined)) return null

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

        // 仅同步「本人作为发起人」的活跃群收款：必须含发起人专属控件（提醒群成员付款 / 停止收款 / 收到的钱将存入零钱），
        // 不再放行裸「已收齐」，防止误把别人发起且已收齐的群收款记成本人收入
        val isInitiatorOwned = joined.contains("提醒群成员付款") ||
            joined.contains("停止收款") ||
            joined.contains("收到的钱将存入零钱")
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

    private fun isPendingSelfReceiveText(joined: String): Boolean {
        if (waitingPeerConfirmRegex.containsMatchIn(joined) ||
            joined.contains("待对方收款") ||
            joined.contains("提醒对方收款") ||
            joined.contains("已收款") ||
            joined.contains("已存入零钱")
        ) {
            return false
        }
        return joined.contains("待你收款") || joined.contains("待你确认收款") ||
            joined.contains("确认收款") || joined.contains("待确认收款")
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
            isRefundText(combined) -> TransactionType.INCOME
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

    private fun isPendingRefundApplication(text: String): Boolean {
        val hasPendingCue = listOf("退款申请", "申请退款", "待退款", "退款审核", "退款处理中").any { text.contains(it) }
        if (!hasPendingCue) return false
        val hasCompletedCue = listOf(
            "退款成功", "退款到账", "已退款", "已退回", "退回零钱", "退回至", "退回余额", "退回银行卡", "退款人民币", "退货成功"
        ).any { text.contains(it) }
        return !hasCompletedCue
    }

    internal fun isInternalTransferText(text: String): Boolean {
        if (strictInternalTransferKeywords.any { text.contains(it) }) return true
        if (fundPoolTransferKeywords.any { text.contains(it) }) {
            // 若是直接购物扣款或退款转入余额宝/零钱通，不按内部资金划转丢弃
            val hasShoppingOrRefundContext = listOf(
                "付款成功", "支付成功", "成功付款", "消费", "商户", "商家", "付款给", "退款", "已退回", "退货"
            ).any { text.contains(it) }
            return !hasShoppingOrRefundContext
        }
        return false
    }

    internal fun isRefundText(text: String): Boolean {
        if (isPendingRefundApplication(text)) return false
        return listOf("退款", "退回", "过期退还", "已退还", "退货成功").any { text.contains(it) }
    }

    /**
     * Picks the best matching original expense to offset when a full refund arrives.
     * - Same channel + overlapping merchant wins first
     * - Bank card refund (CMB/BANK) may offset WeChat/Alipay/UnionPay/Bank expenses
     * - Never deletes a clearly different named merchant (e.g. Refund from Store A will NEVER delete Lunch B)
     * - Generic-merchant fallback only deletes auto-recorded expenses, never manual/imported records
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

            // 2. Compatible channel (e.g. Bank <-> WeChat/Alipay/UnionPay) + merchant overlap
            val crossMerchant = eligible.firstOrNull { tx ->
                merchantsOverlap(refundMerchantNorm, tx.merchant)
            }
            if (crossMerchant != null) return crossMerchant

            // 3. Named refund may ONLY fall back to an auto-recorded expense with a generic merchant,
            //    NEVER to a different named merchant (prevents deleting an unrelated lunch/order!)
            val autoGenericSameChannel = eligible.firstOrNull { tx ->
                tx.channel == refund.channel &&
                    isAutoRecordedSource(tx.source) &&
                    normalizeMerchantForMatch(tx.merchant).isEmpty()
            }
            if (autoGenericSameChannel != null) return autoGenericSameChannel

            return eligible.firstOrNull { tx ->
                isAutoRecordedSource(tx.source) &&
                    normalizeMerchantForMatch(tx.merchant).isEmpty()
            }
        }

        // 4. Generic refund (e.g. CMB SMS "收到财付通退款"): prefer auto-recorded on same channel, then compatible channel
        val autoEligible = eligible.filter { isAutoRecordedSource(it.source) }
        val sameChannelLatest = autoEligible.firstOrNull { it.channel == refund.channel }
        if (sameChannelLatest != null) return sameChannelLatest
        return autoEligible.firstOrNull()
    }

    private fun isAutoRecordedSource(source: String): Boolean =
        source == RecordSource.AUTO_NOTIFICATION || source == RecordSource.AUTO_ACCESSIBILITY

    private fun isRefundChannelCompatible(refundChannel: String, expenseChannel: String): Boolean {
        if (refundChannel == expenseChannel) return true
        return PaymentChannel.isBankFallback(refundChannel) || PaymentChannel.isBankFallback(expenseChannel)
    }

    private val genericBankMerchantRegex = Regex("""^.{2,8}银行(?:\((?:微信支付|支付宝|云闪付)\)|消费|入账)?$""")

    internal fun normalizeMerchantForMatch(name: String): String {
        val generic = setOf(
            "微信支付", "微信收款", "支付宝付款", "支付宝收款",
            "云闪付", "云闪付消费", "云闪付入账", "银行卡", "银行卡消费", "银行卡入账",
            "微信转账", "支付宝转账", "微信转账收款", "支付宝转账收款"
        )
        val trimmed = name.trim()
        if (trimmed in generic || genericBankMerchantRegex.matches(trimmed)) return ""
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

    private fun isBillDetailScreen(joined: String): Boolean =
        billDetailMarkers.any { joined.contains(it) }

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
            completionAnchors.none { joined.contains(it) } &&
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
        if (text.contains("昨天") || text.contains("前天")) return true

        val matches = fullDateTimePattern.findAll(text).toList()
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

        // Also check non-year "MM月DD日 HH:mm" or "MM-DD HH:mm" timestamps on detail screens
        if (latestFoundMillis == Long.MIN_VALUE) {
            val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
            val curYear = nowCal.get(java.util.Calendar.YEAR)
            for (m in monthDayTimePattern.findAll(text)) {
                val month = m.groupValues[1].toIntOrNull() ?: continue
                val day = m.groupValues[2].toIntOrNull() ?: continue
                val hour = m.groupValues[3].toIntOrNull() ?: continue
                val minute = m.groupValues[4].toIntOrNull() ?: continue
                val second = m.groupValues[5].toIntOrNull() ?: 0
                if (month !in 1..12 || day !in 1..31) continue
                val cal = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.YEAR, curYear)
                    set(java.util.Calendar.MONTH, month - 1)
                    set(java.util.Calendar.DAY_OF_MONTH, day)
                    set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                    set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
                    set(java.util.Calendar.SECOND, second.coerceIn(0, 59))
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis - nowMillis > 24L * 60L * 60L * 1000L) {
                    cal.add(java.util.Calendar.YEAR, -1)
                }
                val ts = cal.timeInMillis
                if (ts > latestFoundMillis) latestFoundMillis = ts
            }
        }

        if (latestFoundMillis == Long.MIN_VALUE) return false
        return nowMillis - latestFoundMillis > STALE_TRANSACTION_MS
    }

    private const val STALE_TRANSACTION_MS = 10L * 60L * 1000L

    private fun extractStandaloneAmountLine(lines: List<String>): String? {
        fun isPrecededByDiscountLabel(idx: Int): Boolean {
            if (idx <= 0) return false
            val prev = lines[idx - 1]
            // 仅当上一行是纯优惠标签（本身不含数字，如「立减优惠」+ 下一行「-1.00」）时才跳过，
            // 若上一行本身已带金额（如「立减金抵扣1.00元」），则下一行「12.50」正是实付金额！
            return !prev.any { it.isDigit() } && discountLineMarkers.any { prev.contains(it) }
        }

        // Pass 1: prefer positive unsigned standalone amount lines (not preceded by a bare discount label)
        for (i in lines.indices) {
            val m = positiveStandaloneAmountPattern.find(lines[i].trim()) ?: continue
            if (isPrecededByDiscountLabel(i)) continue
            val cents = MoneyFormat.parseToCents(m.groupValues[1]) ?: continue
            if (cents > 0L && cents <= 100_000_000_00L) return m.groupValues[1]
        }

        // Pass 2: only consider negative standalone lines (e.g. Alipay "-12.50") if page has no explicit ¥/￥ amount
        //         and the line is not preceded by a bare promo/discount label (prevents "-1.00" discount stealing real pay!)
        val hasExplicitCurrency = lines.any { it.contains("¥") || it.contains("￥") }
        if (!hasExplicitCurrency) {
            for (i in lines.indices) {
                val m = negativeStandaloneAmountPattern.find(lines[i].trim()) ?: continue
                if (isPrecededByDiscountLabel(i)) continue
                val cents = MoneyFormat.parseToCents(m.groupValues[1]) ?: continue
                if (cents > 0L && cents <= 100_000_000_00L) return m.groupValues[1]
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
