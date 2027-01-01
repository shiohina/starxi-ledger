package com.starxi.meowledger.service

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.starxi.meowledger.MeowLedgerApp
import com.starxi.meowledger.parser.PaymentParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AutoLedgerNotificationListener : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seenLock = Any()
    private val seenKeys = LinkedHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        ServiceStatusTracker.setNotificationConnected(true)

        val app = application as? MeowLedgerApp ?: return
        val settings = app.preferences.settings.value
        if (settings.keepAliveForegroundEnabled) {
            KeepAliveForegroundService.start(this)
        }
        checkAccessibilityHealth(settings.autoAccessibilityEnabled)
        val cmbEnabled = settings.autoCmbFallbackEnabled
        val firstEnabledAt = settings.firstEnabledAtMillis
        val now = System.currentTimeMillis()
        val active: List<StatusBarNotification> = runCatching {
            activeNotifications?.toList().orEmpty()
        }.getOrDefault(emptyList())

        for (sbn in active) {
            try {
                val pkg = sbn.packageName ?: continue
                if (!isSupportedPackage(pkg, cmbEnabled)) continue
                val postTime = sbn.postTime
                // 仅补抓最近 15 分钟内、且晚于应用首次启用的活跃通知，绝不倒灌装软件前的历史旧账
                if (postTime <= 0L ||
                    now - postTime > BACKFILL_MAX_AGE_MS ||
                    postTime - now > 60_000L ||
                    (firstEnabledAt > 0L && postTime < firstEnabledAt - 60_000L)
                ) continue

                val (title, mergedText) = extractText(sbn) ?: continue
                if (title.isBlank() && mergedText.isBlank()) continue
                if (PaymentParser.isSmsPackage(pkg) && !PaymentParser.looksLikeCmbSms(title, mergedText)) continue

                val dedupKey = "${sbn.key}@$postTime"
                val alreadySeen = synchronized(seenLock) {
                    pruneSeenLocked(now)
                    if (seenKeys.containsKey(dedupKey)) {
                        true
                    } else {
                        rememberKeyLocked(dedupKey, now)
                        false
                    }
                }
                if (alreadySeen) continue

                ServiceStatusTracker.recordNotificationEvent(pkg, now)
                serviceScope.launch {
                    app.repository.processAutoNotification(
                        packageName = pkg,
                        title = title,
                        text = mergedText,
                        eventTimestampMillis = postTime,
                        isBackfill = true
                    )
                }
            } catch (_: Exception) {
                // 单条补抓失败不影响其余通知
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ServiceStatusTracker.setNotificationConnected(false)
        runCatching {
            requestRebind(ComponentName(this, AutoLedgerNotificationListener::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val app = application as? MeowLedgerApp ?: return
        val cmbEnabled = app.preferences.settings.value.autoCmbFallbackEnabled
        if (!isSupportedPackage(pkg, cmbEnabled)) return

        val (title, mergedText) = extractText(sbn) ?: return
        if (title.isBlank() && mergedText.isBlank()) return
        if (PaymentParser.isSmsPackage(pkg) && !PaymentParser.looksLikeCmbSms(title, mergedText)) return

        val postTime = sbn.postTime
        val now = System.currentTimeMillis()
        ServiceStatusTracker.recordNotificationEvent(pkg, now)
        synchronized(seenLock) {
            pruneSeenLocked(now)
            rememberKeyLocked("${sbn.key}@$postTime", now)
        }

        serviceScope.launch {
            app.repository.processAutoNotification(
                packageName = pkg,
                title = title,
                text = mergedText,
                eventTimestampMillis = if (postTime > 0L) postTime else now,
                isBackfill = false
            )
        }
    }

    private fun checkAccessibilityHealth(autoAccessibilityEnabled: Boolean) {
        if (!autoAccessibilityEnabled) return
        if (PermissionChecker.isAccessibilityServiceEnabled(this)) {
            LedgerNotificationHelper.cancelAccessibilityDropped(this)
        } else {
            LedgerNotificationHelper.notifyAccessibilityDropped(this)
        }
    }

    private fun isSupportedPackage(pkg: String, cmbEnabled: Boolean): Boolean {
        if (pkg == PaymentParser.PKG_WECHAT || pkg == PaymentParser.PKG_ALIPAY) return true
        return cmbEnabled && PaymentParser.isCmbOrSmsPackage(pkg)
    }

    private fun extractText(sbn: StatusBarNotification): Pair<String, String>? {
        val extras = sbn.notification?.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val mergedText = buildString {
            if (bigText.isNotBlank()) {
                append(bigText)
            } else if (shortText.isNotBlank()) {
                append(shortText)
            }
            if (subText.isNotBlank() && !contains(subText)) {
                if (isNotEmpty()) append(' ')
                append(subText)
            }
        }
        return Pair(title, mergedText)
    }

    private fun pruneSeenLocked(now: Long) {
        val it = seenKeys.entries.iterator()
        while (it.hasNext()) {
            if (now - it.next().value > BACKFILL_MAX_AGE_MS) it.remove()
        }
    }

    private fun rememberKeyLocked(key: String, now: Long) {
        seenKeys[key] = now
        while (seenKeys.size > MAX_SEEN_KEYS) {
            val eldest = seenKeys.keys.firstOrNull() ?: break
            seenKeys.remove(eldest)
        }
    }

    override fun onDestroy() {
        ServiceStatusTracker.setNotificationConnected(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val BACKFILL_MAX_AGE_MS = 15L * 60L * 1000L
        private const val MAX_SEEN_KEYS = 512
    }
}
