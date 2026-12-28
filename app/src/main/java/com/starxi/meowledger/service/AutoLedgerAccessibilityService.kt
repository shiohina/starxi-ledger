package com.starxi.meowledger.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.starxi.meowledger.MeowLedgerApp
import com.starxi.meowledger.parser.PaymentParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Lightweight optional fallback AccessibilityService strictly scoped to WeChat & Alipay
 * payment completion screens (e.g. WeChat offline QR payment where no notification is pushed).
 */
class AutoLedgerAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var lastScanMillis = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != PaymentParser.PKG_WECHAT && pkg != PaymentParser.PKG_ALIPAY) return

        val app = application as? MeowLedgerApp ?: return
        if (!app.preferences.settings.value.autoAccessibilityEnabled) return

        val now = System.currentTimeMillis()
        if (now - lastScanMillis < 450L) return
        lastScanMillis = now

        val root = rootInActiveWindow ?: return
        val lines = ArrayList<String>(24)
        collectNodeTexts(root, lines, maxDepth = 10, maxItems = 36)
        if (lines.isEmpty()) return

        // Fast pre-check before touching coroutine / parser
        val hasAnchor = lines.any {
            it.contains("支付成功") || it.contains("付款成功") || it.contains("收款成功")
        }
        if (!hasAnchor) return

        serviceScope.launch {
            app.repository.processAutoAccessibility(pkg, lines)
        }
    }

    private fun collectNodeTexts(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxDepth: Int,
        maxItems: Int
    ) {
        if (node == null || maxDepth <= 0 || out.size >= maxItems) return

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty() && text.length <= 48) {
            out.add(text)
        } else {
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty() && desc.length <= 48) {
                out.add(desc)
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= maxItems) break
            val child = node.getChild(i)
            if (child != null) {
                collectNodeTexts(child, out, maxDepth - 1, maxItems)
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
