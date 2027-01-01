package com.starxi.meowledger.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.starxi.meowledger.MainActivity
import com.starxi.meowledger.R
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.receiver.LedgerActionReceiver

object LedgerNotificationHelper {
    const val CHANNEL_ID = "star_xi_auto_ledger"
    const val EXTRA_EDIT_TX_ID = "extra_edit_tx_id"
    private const val ACCESSIBILITY_DROPPED_NOTIF_ID = 886002
    private const val ACCESSIBILITY_ALERT_COOLDOWN_MS = 6L * 60L * 60L * 1000L

    @Volatile
    private var lastAccessibilityAlertMillis: Long = 0L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "自动记账轻提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "微信与支付宝自动入账后的轻提醒，支持一键撤销或修改分类"
                enableVibration(false)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun notifyAutoRecorded(
        context: Context,
        tx: TransactionEntity,
        settings: LedgerSettings,
        budgetWarning: Boolean
    ) {
        if (!PermissionChecker.isPostNotificationsGranted(context)) return
        ensureChannel(context)

        val notifId = (tx.id % Int.MAX_VALUE).toInt().coerceAtLeast(1001)
        val direction = if (tx.type == TransactionType.INCOME) "收入" else "支出"
        val channelText = PaymentChannel.label(tx.channel)
        val money = MoneyFormat.formatYuanSymbol(tx.amountCents)
        val companion = settings.skin.companionName.ifBlank { "汐" }

        val title = if (settings.animeCompanionMode) {
            when {
                budgetWarning -> "${companion}提醒｜本月预算快到线啦！"
                tx.type == TransactionType.INCOME -> "${companion}记好回血啦｜+$money"
                else -> "${companion}记好啦｜$channelText$direction $money"
            }
        } else {
            "已自动记账｜$channelText$direction $money"
        }

        val merchantPart = if (tx.merchant.isNotBlank()) " · ${tx.merchant}" else ""
        val content = "分类：${tx.category}$merchantPart"

        val editIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_EDIT_TX_ID, tx.id)
        }
        val editPi = PendingIntent.getActivity(
            context,
            notifId * 10 + 1,
            editIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val undoIntent = Intent(context, LedgerActionReceiver::class.java).apply {
            action = LedgerActionReceiver.ACTION_UNDO_TX
            putExtra(LedgerActionReceiver.EXTRA_TX_ID, tx.id)
            putExtra(LedgerActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val undoPi = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 2,
            undoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_star_notif)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(editPi)
            .setAutoCancel(true)
            .addAction(0, "改分类", editPi)
            .addAction(0, "撤销", undoPi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun notifyRefundOffset(
        context: Context,
        removedExpense: TransactionEntity,
        settings: LedgerSettings
    ) {
        if (!PermissionChecker.isPostNotificationsGranted(context)) return
        ensureChannel(context)

        val money = MoneyFormat.formatYuanSymbol(removedExpense.amountCents)
        val companion = settings.skin.companionName.ifBlank { "汐" }
        val title = if (settings.animeCompanionMode) {
            "${companion}已帮抵消退款｜$money"
        } else {
            "退款已自动冲销原支出｜$money"
        }
        val merchantPart = removedExpense.merchant.ifBlank { PaymentChannel.label(removedExpense.channel) }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            886003,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_star_notif)
            .setContentTitle(title)
            .setContentText("已自动移除对应支出：${removedExpense.category} · $merchantPart")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(
                (removedExpense.id % 100000L).toInt() + 20000,
                notification
            )
        }
    }

    fun cancel(context: Context, notifId: Int) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
    }

    fun notifyAccessibilityDropped(context: Context) {
        if (!PermissionChecker.isPostNotificationsGranted(context)) return
        val now = System.currentTimeMillis()
        if (now - lastAccessibilityAlertMillis < ACCESSIBILITY_ALERT_COOLDOWN_MS) return
        lastAccessibilityAlertMillis = now

        ensureChannel(context)
        val openIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pi = PendingIntent.getActivity(
            context,
            ACCESSIBILITY_DROPPED_NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_star_notif)
            .setContentTitle("星汐无障碍被系统关闭了")
            .setContentText("点此一键重新开启无障碍；建议顺手在多任务页加锁并允许自启动")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(ACCESSIBILITY_DROPPED_NOTIF_ID, notification)
        }
    }

    fun cancelAccessibilityDropped(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(ACCESSIBILITY_DROPPED_NOTIF_ID)
        }
    }
}
