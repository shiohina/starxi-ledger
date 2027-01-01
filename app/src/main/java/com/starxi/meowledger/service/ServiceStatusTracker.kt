package com.starxi.meowledger.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ServiceRuntimeSnapshot(
    val notificationListenerConnected: Boolean = false,
    val lastNotificationEventMillis: Long = 0L,
    val lastNotificationPackage: String = "",
    val accessibilityConnected: Boolean = false,
    val lastAccessibilityEventMillis: Long = 0L,
    val lastAccessibilityPackage: String = "",
    val pendingCashierSummary: String = ""
)

/**
 * In-memory live heartbeat tracker for NotificationListenerService & AccessibilityService,
 * surfaced at the top of the Capture Log screen so the user can immediately tell whether
 * an OS background kill happened vs. a parser mismatch.
 */
object ServiceStatusTracker {

    private val _status = MutableStateFlow(ServiceRuntimeSnapshot())
    val status: StateFlow<ServiceRuntimeSnapshot> = _status.asStateFlow()

    fun setNotificationConnected(connected: Boolean) {
        _status.value = _status.value.copy(notificationListenerConnected = connected)
    }

    fun recordNotificationEvent(packageName: String, nowMillis: Long = System.currentTimeMillis()) {
        _status.value = _status.value.copy(
            notificationListenerConnected = true,
            lastNotificationEventMillis = nowMillis,
            lastNotificationPackage = packageName
        )
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _status.value = _status.value.copy(accessibilityConnected = connected)
    }

    fun recordAccessibilityEvent(packageName: String, nowMillis: Long = System.currentTimeMillis()) {
        _status.value = _status.value.copy(
            accessibilityConnected = true,
            lastAccessibilityEventMillis = nowMillis,
            lastAccessibilityPackage = packageName
        )
    }

    fun setPendingCashierSummary(summary: String) {
        _status.value = _status.value.copy(pendingCashierSummary = summary)
    }
}
