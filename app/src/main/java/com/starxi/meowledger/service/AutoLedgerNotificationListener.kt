package com.starxi.meowledger.service

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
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
        val bankFallbackEnabled = settings.autoCmbFallbackEnabled
        val firstEnabledAt = settings.firstEnabledAtMillis
        val now = System.currentTimeMillis()
        val active: List<StatusBarNotification> = runCatching {
            activeNotifications?.toList().orEmpty()
        }.getOrDefault(emptyList())

        for (sbn in active) {
            try {
                val pkg = sbn.packageName ?: continue
                if (!isSupportedPackage(pkg, bankFallbackEnabled)) continue
                val postTime = sbn.postTime
                // 仅补抓最近 15 分钟内、且晚于应用首次启用的活跃通知，绝不倒灌装软件前的历史旧账
                if (postTime <= 0L ||
                    now - postTime > BACKFILL_MAX_AGE_MS ||
                    postTime - now > 60_000L ||
                    (firstEnabledAt > 0L && postTime < firstEnabledAt - 60_000L)
                ) continue

                val entries = extractMessages(sbn)
                for ((title, mergedText) in entries) {
                    if (title.isBlank() && mergedText.isBlank()) continue
                    if (PaymentParser.isSmsPackage(pkg) && !PaymentParser.looksLikeBankSms(title, mergedText)) continue

                    val dedupKey = "${sbn.key}@$postTime@${title.hashCode()}_${mergedText.hashCode()}"
                    if (!markIfUnseen(dedupKey, now)) continue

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
        val bankFallbackEnabled = app.preferences.settings.value.autoCmbFallbackEnabled
        if (!isSupportedPackage(pkg, bankFallbackEnabled)) return

        val entries = extractMessages(sbn)
        if (entries.isEmpty()) return

        val postTime = sbn.postTime
        val now = System.currentTimeMillis()
        val eventTime = if (postTime > 0L) postTime else now

        for ((title, mergedText) in entries) {
            if (title.isBlank() && mergedText.isBlank()) continue
            if (PaymentParser.isSmsPackage(pkg) && !PaymentParser.looksLikeBankSms(title, mergedText)) continue

            // 防止同一折叠通知更新时重复处理已经处理过的旧行
            val lineKey = "${sbn.key}@${title.hashCode()}_${mergedText.hashCode()}"
            if (!markIfUnseen(lineKey, now)) continue

            ServiceStatusTracker.recordNotificationEvent(pkg, now)
            serviceScope.launch {
                app.repository.processAutoNotification(
                    packageName = pkg,
                    title = title,
                    text = mergedText,
                    eventTimestampMillis = eventTime,
                    isBackfill = false
                )
            }
        }
    }

    private fun markIfUnseen(key: String, now: Long): Boolean = synchronized(seenLock) {
        pruneSeenLocked(now)
        if (seenKeys.containsKey(key)) {
            false
        } else {
            rememberKeyLocked(key, now)
            true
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

    private fun isSupportedPackage(pkg: String, bankFallbackEnabled: Boolean): Boolean {
        if (pkg == PaymentParser.PKG_WECHAT || pkg == PaymentParser.PKG_ALIPAY) return true
        return bankFallbackEnabled &&
            (PaymentParser.isUnionPayPackage(pkg) || PaymentParser.isCmbOrSmsPackage(pkg))
    }

    /**
     * Extracts one or more (title, text) items from a notification, properly expanding Android
     * InboxStyle (EXTRA_TEXT_LINES) and MessagingStyle (EXTRA_MESSAGES) folded notifications
     * so back-to-back payments are never lost behind a "[2条]" summary.
     */
    @Suppress("DEPRECATION")
    private fun extractMessages(sbn: StatusBarNotification): List<Pair<String, String>> {
        val extras = sbn.notification?.extras ?: return emptyList()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()

        val results = LinkedHashSet<Pair<String, String>>()

        // 1. MessagingStyle messages (Android 7+)
        val parcelables = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        if (parcelables != null && parcelables.isNotEmpty()) {
            for (item in parcelables) {
                val b = item as? Bundle ?: continue
                val msgText = b.getCharSequence("text")?.toString().orEmpty().trim()
                val sender = b.getCharSequence("sender")?.toString().orEmpty().trim()
                if (msgText.isNotBlank() && !SUMMARY_COUNT_PATTERN.matches(msgText)) {
                    results.add(Pair(sender.ifBlank { title }, msgText))
                }
            }
        }

        // 2. InboxStyle multi-line folded notifications (EXTRA_TEXT_LINES)
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (results.isEmpty() && textLines != null && textLines.size >= 2) {
            for (cs in textLines) {
                val line = cs?.toString().orEmpty().trim()
                if (line.isNotBlank() && !SUMMARY_COUNT_PATTERN.matches(line)) {
                    results.add(Pair(title, line))
                }
            }
        }

        // 3. Standard single-message notification
        if (results.isEmpty()) {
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
            if (title.isNotBlank() || mergedText.isNotBlank()) {
                results.add(Pair(title, mergedText))
            }
        }

        return results.toList()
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
        private val SUMMARY_COUNT_PATTERN = Regex("""^\d+\s*条新消息$""")
    }
}
