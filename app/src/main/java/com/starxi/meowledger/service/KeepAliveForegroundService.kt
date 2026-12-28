package com.starxi.meowledger.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.starxi.meowledger.MainActivity
import com.starxi.meowledger.R

class KeepAliveForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        isRunning = startForegroundInternal()
        if (!isRunning) stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        isRunning = startForegroundInternal()
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundInternal(): Boolean {
        return try {
            val notif = buildNotification(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val CHANNEL_ID = "star_xi_keep_alive_guard"
        private const val NOTIFICATION_ID = 886001

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, KeepAliveForegroundService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, KeepAliveForegroundService::class.java))
            }
            isRunning = false
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "后台自动记账守护",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = "保持微信与支付宝自动记账在后台稳定接收（无声音、无震动）"
                    enableVibration(false)
                    setShowBadge(false)
                    setSound(null, null)
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
        }

        private fun buildNotification(context: Context): Notification {
            val tapIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                0,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_star_notif)
                .setContentTitle("星汐账本正在后台守护自动记账")
                .setContentText("点击打开账本；可在设置中随时关闭常驻守护")
                .setContentIntent(pi)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build()
        }
    }
}
