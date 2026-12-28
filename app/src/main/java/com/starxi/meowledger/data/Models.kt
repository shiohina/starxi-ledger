package com.starxi.meowledger.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.math.RoundingMode

object TransactionType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
}

object PaymentChannel {
    const val WECHAT = "WECHAT"
    const val ALIPAY = "ALIPAY"
    const val MANUAL = "MANUAL"

    fun label(channel: String): String = when (channel) {
        WECHAT -> "微信支付"
        ALIPAY -> "支付宝"
        else -> "手动记账"
    }
}

object RecordSource {
    const val AUTO_NOTIFICATION = "AUTO_NOTIFICATION"
    const val AUTO_ACCESSIBILITY = "AUTO_ACCESSIBILITY"
    const val VOICE = "VOICE"
    const val MANUAL = "MANUAL"
    const val IMPORTED = "IMPORTED"

    fun label(source: String): String = when (source) {
        AUTO_NOTIFICATION -> "通知自动"
        AUTO_ACCESSIBILITY -> "支付页自动"
        VOICE -> "语音速记"
        IMPORTED -> "备份导入"
        else -> "手动录入"
    }
}

object CaptureStatus {
    const val RECORDED = "RECORDED"
    const val DUPLICATE = "DUPLICATE"
    const val IGNORED = "IGNORED"
    const val UNMATCHED = "UNMATCHED"
}

enum class AutoEntryMode {
    SILENT_NOTIFY,    // 方案B：静默自动入账 + 轻通知（默认）
    FLOATING_CONFIRM  // 方案A：弹浮窗 5 秒确认
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["rawSignature"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val amountCents: Long,
    val type: String = TransactionType.EXPENSE,
    val category: String = "其他",
    val merchant: String = "",
    val note: String = "",
    val channel: String = PaymentChannel.MANUAL,
    val source: String = RecordSource.MANUAL,
    val timestampMillis: Long = System.currentTimeMillis(),
    val rawSignature: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "category_rules",
    indices = [Index(value = ["keyword", "type"], unique = true)]
)
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val keyword: String,
    val category: String,
    val type: String = TransactionType.EXPENSE,
    val isBuiltIn: Boolean = false,
    val priority: Int = 100
)

@Entity(
    tableName = "capture_logs",
    indices = [Index(value = ["timestampMillis"])]
)
data class CaptureLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis(),
    val source: String,
    val packageName: String,
    val rawTitle: String,
    val rawText: String,
    val status: String,
    val detail: String
)

object LedgerCategories {
    val expenseCategories = listOf(
        "餐饮", "奶茶零食", "交通", "购物", "日用",
        "娱乐", "学习", "医疗", "住房", "通讯",
        "宠物", "转账", "其他"
    )

    val incomeCategories = listOf(
        "工资", "兼职", "红包", "退款", "理财", "收款", "其他"
    )

    fun listFor(type: String): List<String> =
        if (type == TransactionType.INCOME) incomeCategories else expenseCategories
}

object MoneyFormat {
    fun formatCents(cents: Long): String {
        val bd = BigDecimal(cents).divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
        return bd.toPlainString()
    }

    fun formatYuanSymbol(cents: Long): String = "¥${formatCents(cents)}"

    fun parseToCents(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("¥", "").replace("￥", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd < BigDecimal.ZERO) return null
            bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun centsToSpokenChinese(cents: Long): String {
        val yuan = cents / 100
        val fen = (cents % 100).toInt()
        return when {
            fen == 0 -> "${yuan}元"
            fen % 10 == 0 -> "${yuan}块${fen / 10}"
            else -> "${yuan}点${fen.toString().padStart(2, '0')}元"
        }
    }
}
