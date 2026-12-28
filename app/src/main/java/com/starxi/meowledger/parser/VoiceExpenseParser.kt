package com.starxi.meowledger.parser

import com.starxi.meowledger.data.CategoryRuleEntity
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedVoiceExpense(
    val amountCents: Long,
    val type: String,
    val channel: String,
    val category: String,
    val merchant: String,
    val note: String
)

object VoiceExpenseParser {

    private const val MAX_AMOUNT_CENTS = 100_000_000_00L // 1 亿元上限，与 PaymentParser 对齐

    private const val CN_DIGIT_CHARS = "零〇一二两三四五六七八九"
    private const val CN_NUM_CHARS = "零〇一二两三四五六七八九十百千万"

    // 阿拉伯数字部分禁止从小数中间切入（避免 3.5元 被拆成 5元）
    private const val INT_TOKEN = "(?:(?<![\\d.])\\d+(?!\\.\\d)|[$CN_NUM_CHARS]{1,16})"
    private const val DIGIT_ONE_TOKEN = "(?:\\d|[$CN_DIGIT_CHARS])"

    private val amountPattern1Yen = Regex("""[¥￥]\s*($INT_TOKEN(?:\.\d{1,2})?)""")
    private val amountPattern2Point = Regex("""([$CN_NUM_CHARS]{1,16}点[$CN_DIGIT_CHARS]{1,4}|\d+\.\d{1,2})\s*(?:块钱|块|元|圆)?""")
    private val amountPattern3BlockMaoFen = Regex("""($INT_TOKEN)\s*(?:块钱|块|元|圆)\s*(?:零)?($DIGIT_ONE_TOKEN)\s*(?:毛|角)\s*(?:($DIGIT_ONE_TOKEN)\s*分?)?""")
    private val amountPattern4BlockDigit = Regex("""($INT_TOKEN)\s*(?:块钱|块|元|圆)\s*(?:零)?($DIGIT_ONE_TOKEN)(?![\d零〇一二两三四五六七八九十百千万点毛角元块])""")
    private val amountPattern5Block = Regex("""($INT_TOKEN)\s*(?:块钱|块|元|圆)""")
    private val amountPattern6Mao = Regex("""($INT_TOKEN)\s*(?:毛|角)\s*(?:($DIGIT_ONE_TOKEN)\s*分?)?""")
    private val amountPattern7BareCn = Regex(
        """(?<![${CN_NUM_CHARS}点])[$CN_NUM_CHARS]{2,16}(?:点[$CN_DIGIT_CHARS]{1,4})?(?![${CN_NUM_CHARS}点])(?!\s*(?:碗|杯|瓶|个|次|份|张|件|本|双|人|天|号|日|月|年|折|岁|楼|层|分))"""
    )

    private val incomeKeywords = listOf(
        "收到", "收了", "进账", "入账", "到账", "工资", "薪资", "发薪", "薪水",
        "退款", "退回", "报销", "兼职", "稿费", "奖金", "分红", "利息", "收益",
        "进钱", "赚了", "挣钱", "收入"
    )
    private val expenseOverrideKeywords = listOf(
        "发红包", "发了红包", "发一个红包", "发了个红包", "转账给", "转给"
    )

    private val stripDigitsRegex = Regex("(?<=\\d),(?=\\d{3}(?!\\d))")

    fun parse(
        spokenText: String,
        rules: List<CategoryRuleEntity> = CategoryClassifier.defaultBuiltInRules
    ): ParsedVoiceExpense? {
        if (spokenText.isBlank()) return null
        val text = normalize(spokenText)

        val hit = extractAmount(text) ?: return null
        val amountCents = hit.amountCents
        if (amountCents <= 0L || amountCents > MAX_AMOUNT_CENTS) return null

        val type = detectType(text)
        val channel = detectChannel(text)
        val category = CategoryClassifier.classify(
            merchant = "",
            rawText = text,
            type = type,
            rules = rules
        )

        val merchant = extractMerchant(text, hit.range, type, category, rules)
        val categoryRefined = CategoryClassifier.classify(
            merchant = merchant,
            rawText = text,
            type = type,
            rules = rules
        )

        val note = buildNote(text, hit.range, merchant)

        return ParsedVoiceExpense(
            amountCents = amountCents,
            type = type,
            channel = channel,
            category = categoryRefined.ifBlank { category },
            merchant = merchant,
            note = note
        )
    }

    private fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            sb.append(
                when (c) {
                    in '０'..'９' -> ('0'.code + (c.code - '０'.code)).toChar()
                    '．' -> '.'
                    '\u3000' -> ' '
                    else -> c
                }
            )
        }
        return sb.toString().replace(stripDigitsRegex, "").trim()
    }

    private data class AmountHit(val amountCents: Long, val range: IntRange)

    private fun extractAmount(text: String): AmountHit? {
        for (m in amountPattern1Yen.findAll(text)) {
            val cents = yuanTokenToCents(m.groupValues[1])
            if (cents != null && cents > 0L) return AmountHit(cents, m.range)
        }

        for (m in amountPattern2Point.findAll(text)) {
            val whole = m.value
            val endIdx = m.range.last + 1
            val nextChar = text.getOrNull(endIdx)
            // 排除「七点五十」「三点五分」这类时间表达（未带元/块后缀时）
            if (!whole.contains('元') && !whole.contains('块') && !whole.contains('圆')) {
                if (nextChar == '分' || nextChar == '十') continue
                if (nextChar != null && nextChar in "月日号年折") continue
            }
            val cents = yuanTokenToCents(m.groupValues[1])
            if (cents != null && cents > 0L) return AmountHit(cents, m.range)
        }

        for (m in amountPattern3BlockMaoFen.findAll(text)) {
            val yuan = intTokenValue(m.groupValues[1]) ?: continue
            val jiao = digitValue(m.groupValues[2])
            val fen = if (m.groupValues[3].isNotEmpty()) digitValue(m.groupValues[3]) else 0
            val cents = yuan * 100L + jiao * 10L + fen
            if (cents > 0L) return AmountHit(cents, m.range)
        }

        for (m in amountPattern4BlockDigit.findAll(text)) {
            val yuan = intTokenValue(m.groupValues[1]) ?: continue
            val jiao = digitValue(m.groupValues[2])
            val cents = yuan * 100L + jiao * 10L
            if (cents > 0L) return AmountHit(cents, m.range)
        }

        for (m in amountPattern5Block.findAll(text)) {
            val cents = yuanTokenToCents(m.groupValues[1])
            if (cents != null && cents > 0L) return AmountHit(cents, m.range)
        }

        for (m in amountPattern6Mao.findAll(text)) {
            val mao = intTokenValue(m.groupValues[1]) ?: continue
            val fen = if (m.groupValues[2].isNotEmpty()) digitValue(m.groupValues[2]) else 0
            val cents = mao * 10L + fen
            if (cents > 0L) return AmountHit(cents, m.range)
        }

        for (m in amountPattern7BareCn.findAll(text)) {
            val token = m.value.trim()
            val cents = yuanTokenToCents(token)
            if (cents != null && cents > 0L) return AmountHit(cents, m.range)
        }

        return null
    }

    private fun yuanTokenToCents(token: String): Long? {
        val clean = token.trim()
        if (clean.isEmpty()) return null
        return try {
            val bd = if (clean.all { it.isDigit() || it == '.' }) {
                BigDecimal(clean)
            } else if (clean.contains('点')) {
                val parts = clean.split('点')
                val intPart = parseChineseInteger(parts[0]).toBigDecimal()
                val fracDigits = parts.getOrNull(1).orEmpty().mapNotNull { charDigit(it) }.joinToString("")
                if (fracDigits.isEmpty()) intPart
                else BigDecimal("$intPart.$fracDigits")
            } else {
                parseChineseInteger(clean).toBigDecimal()
            }
            if (bd <= BigDecimal.ZERO) return 0L
            bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    private fun intTokenValue(token: String): Long? {
        val clean = token.trim()
        if (clean.isEmpty()) return null
        return if (clean.all { it.isDigit() }) clean.toLongOrNull() else parseChineseInteger(clean)
    }

    private fun charDigit(ch: Char): Int? = when (ch) {
        '零', '〇' -> 0
        '一' -> 1
        '二', '两' -> 2
        '三' -> 3
        '四' -> 4
        '五' -> 5
        '六' -> 6
        '七' -> 7
        '八' -> 8
        '九' -> 9
        in '0'..'9' -> ch - '0'
        else -> null
    }

    private fun digitValue(token: String): Int = token.firstOrNull()?.let { charDigit(it) } ?: 0

    private fun unitValue(ch: Char): Long? = when (ch) {
        '十' -> 10L
        '百' -> 100L
        '千' -> 1000L
        '万' -> 10000L
        else -> null
    }

    /**
     * 中文整数解析，兼容口语省略末位单位：
     * 两百三 = 230、一千二 = 1200、一万二 = 12000、两千三百零五 = 2305、十二 = 12。
     * 约数连读（如「两三」无单位紧邻）只取前一节，避免算成 5。
     */
    internal fun parseChineseInteger(input: String): Long {
        val s = input.filter { it == '点' || unitValue(it) != null || charDigit(it) != null }
            .substringBefore('点')
        if (s.isEmpty()) return 0L

        var i = 0
        var total = 0L
        var section = 0L
        var prevUnit = 0L
        var lastConsumedPlainDigit = false

        while (i < s.length) {
            val ch = s[i]
            val d = charDigit(ch)
            if (d != null) {
                val nextUnit = s.getOrNull(i + 1)?.let { unitValue(it) }
                when {
                    nextUnit == 10000L -> {
                        total += (section + d) * 10000L
                        section = 0L
                        prevUnit = 10000L
                        lastConsumedPlainDigit = false
                        i += 2
                        continue
                    }
                    nextUnit != null -> {
                        section += d * nextUnit
                        prevUnit = if (d == 0) 1L else nextUnit
                        lastConsumedPlainDigit = false
                        i += 2
                        continue
                    }
                    d == 0 -> {
                        prevUnit = 1L
                        lastConsumedPlainDigit = false
                    }
                    prevUnit >= 100L -> {
                        section += d * (prevUnit / 10L)
                        lastConsumedPlainDigit = true
                    }
                    else -> {
                        if (lastConsumedPlainDigit) break
                        section += d
                        lastConsumedPlainDigit = true
                    }
                }
                i++
            } else {
                val u = unitValue(ch)
                if (u == 10000L) {
                    if (section > 0L) {
                        total += section * 10000L
                        section = 0L
                    }
                    prevUnit = 10000L
                } else if (u != null) {
                    section += u
                    prevUnit = u
                }
                lastConsumedPlainDigit = false
                i++
            }
        }
        return total + section
    }

    private fun detectType(text: String): String {
        if (expenseOverrideKeywords.any { text.contains(it) }) return TransactionType.EXPENSE
        if (incomeKeywords.any { text.contains(it) }) return TransactionType.INCOME
        if (text.contains("红包")) return TransactionType.INCOME
        return TransactionType.EXPENSE
    }

    private fun detectChannel(text: String): String = when {
        text.contains("支付宝") || text.contains("花呗") || text.contains("余额宝") -> PaymentChannel.ALIPAY
        text.contains("微信") -> PaymentChannel.WECHAT
        else -> PaymentChannel.MANUAL
    }

    private fun sortedRulesFor(type: String, rules: List<CategoryRuleEntity>): List<CategoryRuleEntity> =
        rules.filter { it.type == type }
            .sortedWith(
                compareBy<CategoryRuleEntity> { it.isBuiltIn }
                    .thenBy { it.priority }
                    .thenByDescending { it.keyword.length }
            )

    private fun extractMerchant(
        text: String,
        amountRange: IntRange,
        type: String,
        category: String,
        rules: List<CategoryRuleEntity>
    ): String {
        // 1. 优先取命中的分类规则关键词作为简洁商户/消费名（海底捞、瑞幸、地铁、工资、房租…）
        val matchedRule = sortedRulesFor(type, rules).firstOrNull {
            val kw = it.keyword.trim()
            kw.isNotEmpty() && text.contains(kw, ignoreCase = true)
        }
        if (matchedRule != null) return matchedRule.keyword.trim()

        // 2. 兜底：去掉金额、渠道与常用动词后的第一个实义片段
        val withoutAmount = text.removeRange(amountRange).replace('，', ' ').replace(',', ' ')
            .replace('。', ' ').replace('！', ' ').replace('!', ' ').replace('、', ' ')
        val cleaned = withoutAmount
            .replace(Regex("微信支付|微信|支付宝|花呗|余额宝"), " ")
            .replace(
                Regex(
                    "帮我记一下|帮我记账|帮我|记一笔|记一下|记账|记录一下|记录|" +
                        "花了|花掉|支出|消费了|消费|收入|进账|入账|到账|收到了|收到|收了|" +
                        "付款给|付款|支付了|支付|付了|付给|买了|请客了|请客|转账了|转账|" +
                        "今天|昨天|明天|刚刚|刚才|早上|早晨|中午|晚上|下午"
                ),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()

        val tokens = cleaned.split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        val first = tokens.firstOrNull().orEmpty()
        val trimmed = trimLeadingVerb(first)
            .trimEnd('的', '了')
            .take(20)
        if (trimmed.isNotBlank() && !trimmed.all { charDigit(it) != null }) {
            return trimmed
        }
        return if (type == TransactionType.INCOME) "收款" else category
    }

    private fun trimLeadingVerb(raw: String): String {
        for (p in listOf("吃", "喝", "买")) {
            if (raw.startsWith(p) && raw.length >= 3) return raw.removePrefix(p)
        }
        return raw
    }

    private fun buildNote(text: String, amountRange: IntRange, merchant: String): String {
        val rest = text.removeRange(amountRange)
            .replace(Regex("微信支付|支付宝"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('，', ',', '。', '.', '：', ':', ' ', '了')
        if (rest.isBlank() || rest == merchant) return ""
        return rest.take(40)
    }
}
