package com.starxi.meowledger.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupPayload(
    val transactions: List<TransactionEntity>,
    val customRules: List<CategoryRuleEntity>,
    val skin: CustomSkinConfig? = null,
    val exportedAtMillis: Long = System.currentTimeMillis()
)

object BackupCodec {

    private const val FORMAT_VERSION = 1
    private val csvTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun exportCsv(transactions: List<TransactionEntity>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("时间,收支类型,金额(元),分类,商户,支付渠道,记录来源,备注,原始签名")
        for (tx in transactions) {
            val timeText = Instant.ofEpochMilli(tx.timestampMillis)
                .atZone(ZoneId.systemDefault())
                .format(csvTimeFormatter)
            val typeLabel = if (tx.type == TransactionType.INCOME) "收入" else "支出"
            val row = listOf(
                timeText,
                typeLabel,
                MoneyFormat.formatCents(tx.amountCents),
                tx.category,
                tx.merchant,
                PaymentChannel.label(tx.channel),
                RecordSource.label(tx.source),
                tx.note,
                tx.rawSignature
            )
            sb.append("\r\n").append(row.joinToString(",") { csvEscape(it) })
        }
        return sb.toString()
    }

    private fun csvEscape(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        val needQuote = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needQuote) "\"$escaped\"" else escaped
    }

    fun exportJson(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("formatVersion", FORMAT_VERSION)
        root.put("app", "meow-ledger")
        root.put("exportedAtMillis", payload.exportedAtMillis)

        val txArr = JSONArray()
        for (tx in payload.transactions) {
            txArr.put(
                JSONObject()
                    .put("id", tx.id)
                    .put("amountCents", tx.amountCents)
                    .put("type", tx.type)
                    .put("category", tx.category)
                    .put("merchant", tx.merchant)
                    .put("note", tx.note)
                    .put("channel", tx.channel)
                    .put("source", tx.source)
                    .put("timestampMillis", tx.timestampMillis)
                    .put("rawSignature", tx.rawSignature)
                    .put("createdAtMillis", tx.createdAtMillis)
            )
        }
        root.put("transactions", txArr)

        val ruleArr = JSONArray()
        for (r in payload.customRules) {
            ruleArr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("keyword", r.keyword)
                    .put("category", r.category)
                    .put("type", r.type)
                    .put("isBuiltIn", r.isBuiltIn)
                    .put("priority", r.priority)
            )
        }
        root.put("customRules", ruleArr)

        val skin = payload.skin
        if (skin != null) {
            root.put(
                "skin",
                JSONObject()
                    .put("presetId", skin.presetId)
                    .put("useCustomColors", skin.useCustomColors)
                    .put("customPrimaryHex", skin.customPrimaryHex)
                    .put("customExpenseHex", skin.customExpenseHex)
                    .put("customIncomeHex", skin.customIncomeHex)
                    .put("customLightBgHex", skin.customLightBgHex)
                    .put("customDarkBgHex", skin.customDarkBgHex)
                    .put("wallpaperPath", skin.wallpaperPath)
                    .put("wallpaperAlpha", skin.wallpaperAlpha.toDouble())
                    .put("customAvatarPath", skin.customAvatarPath)
                    .put("companionName", skin.companionName)
                    .put("userTitle", skin.userTitle)
                    .put("cardAlpha", skin.cardAlpha.toDouble())
                    .put("cornerRadiusDp", skin.cornerRadiusDp)
                    .put("fontScale", skin.fontScale.toDouble())
                    .put("stardustEnabled", skin.stardustEnabled)
                    .put("wallpaperBlurDp", skin.wallpaperBlurDp.toDouble())
            )
        } else {
            root.put("skin", JSONObject.NULL)
        }

        return root.toString()
    }

    fun importJson(jsonText: String): BackupPayload {
        val root = JSONObject(jsonText)

        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        val transactions = ArrayList<TransactionEntity>(txArr.length())
        for (i in 0 until txArr.length()) {
            val o = txArr.getJSONObject(i)
            transactions.add(
                TransactionEntity(
                    id = o.optLong("id", 0L),
                    amountCents = o.optLong("amountCents", 0L),
                    type = o.optStr("type", TransactionType.EXPENSE),
                    category = o.optStr("category", "其他"),
                    merchant = o.optStr("merchant", ""),
                    note = o.optStr("note", ""),
                    channel = o.optStr("channel", PaymentChannel.MANUAL),
                    source = o.optStr("source", RecordSource.IMPORTED),
                    timestampMillis = o.optLong("timestampMillis", System.currentTimeMillis()),
                    rawSignature = o.optStr("rawSignature", ""),
                    createdAtMillis = o.optLong("createdAtMillis", o.optLong("timestampMillis", System.currentTimeMillis()))
                )
            )
        }

        val ruleArr = root.optJSONArray("customRules") ?: JSONArray()
        val customRules = ArrayList<CategoryRuleEntity>(ruleArr.length())
        for (i in 0 until ruleArr.length()) {
            val o = ruleArr.getJSONObject(i)
            customRules.add(
                CategoryRuleEntity(
                    id = o.optLong("id", 0L),
                    keyword = o.optStr("keyword", ""),
                    category = o.optStr("category", "其他"),
                    type = o.optStr("type", TransactionType.EXPENSE),
                    isBuiltIn = o.optBoolean("isBuiltIn", false),
                    priority = o.optInt("priority", 100)
                )
            )
        }

        val skin: CustomSkinConfig? = if (!root.has("skin") || root.isNull("skin")) {
            null
        } else {
            val s = root.getJSONObject("skin")
            val def = CustomSkinConfig()
            CustomSkinConfig(
                presetId = s.optStr("presetId", def.presetId),
                useCustomColors = s.optBoolean("useCustomColors", def.useCustomColors),
                customPrimaryHex = s.optLong("customPrimaryHex", def.customPrimaryHex),
                customExpenseHex = s.optLong("customExpenseHex", def.customExpenseHex),
                customIncomeHex = s.optLong("customIncomeHex", def.customIncomeHex),
                customLightBgHex = s.optLong("customLightBgHex", def.customLightBgHex),
                customDarkBgHex = s.optLong("customDarkBgHex", def.customDarkBgHex),
                wallpaperPath = s.optStr("wallpaperPath", def.wallpaperPath),
                wallpaperAlpha = s.optDouble("wallpaperAlpha", def.wallpaperAlpha.toDouble()).toFloat(),
                customAvatarPath = s.optStr("customAvatarPath", def.customAvatarPath),
                companionName = s.optStr("companionName", def.companionName),
                userTitle = s.optStr("userTitle", def.userTitle),
                cardAlpha = s.optDouble("cardAlpha", def.cardAlpha.toDouble()).toFloat(),
                cornerRadiusDp = s.optInt("cornerRadiusDp", def.cornerRadiusDp),
                fontScale = s.optDouble("fontScale", def.fontScale.toDouble()).toFloat(),
                stardustEnabled = s.optBoolean("stardustEnabled", def.stardustEnabled),
                wallpaperBlurDp = s.optDouble("wallpaperBlurDp", def.wallpaperBlurDp.toDouble()).toFloat()
            )
        }

        return BackupPayload(
            transactions = transactions,
            customRules = customRules,
            skin = skin,
            exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis())
        )
    }

    private fun JSONObject.optStr(key: String, fallback: String): String =
        if (!has(key) || isNull(key)) fallback else optString(key, fallback)
}
