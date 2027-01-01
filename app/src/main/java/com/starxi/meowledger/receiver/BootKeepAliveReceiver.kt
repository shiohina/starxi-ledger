package com.starxi.meowledger.receiver

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import com.starxi.meowledger.MeowLedgerApp
import com.starxi.meowledger.service.AutoLedgerNotificationListener
import com.starxi.meowledger.service.KeepAliveForegroundService
import com.starxi.meowledger.service.PermissionChecker

/**
 * Restores the local foreground keep-alive service and requests NotificationListener rebind
 * after device reboot or app update so AccessibilityService is less likely to be killed.
 */
class BootKeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val app = context.applicationContext as? MeowLedgerApp
        val keepAliveEnabled = app?.preferences?.settings?.value?.keepAliveForegroundEnabled ?: true
        if (keepAliveEnabled) {
            KeepAliveForegroundService.start(context)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            PermissionChecker.isNotificationListenerEnabled(context)
        ) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, AutoLedgerNotificationListener::class.java)
                )
            }
        }
    }
}
