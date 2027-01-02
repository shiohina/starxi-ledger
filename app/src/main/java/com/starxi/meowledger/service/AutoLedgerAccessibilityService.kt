package com.starxi.meowledger.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.starxi.meowledger.MeowLedgerApp
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.parser.CashierDraft
import com.starxi.meowledger.parser.PaymentParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fallback AccessibilityService scoped strictly to WeChat & Alipay:
 * - Reads payment completion screens, red packet "已存入零钱" screens, and transfer results
 * - Arms a pending CashierDraft when a third-party app (e.g. Douyin / Mini-Program) launches
 *   WeChat/Alipay cashier and flashes straight back after biometric/password confirmation.
 */
class AutoLedgerAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanExecutor = Executors.newSingleThreadExecutor()
    private val scanRunning = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastClassNameByPkg = ConcurrentHashMap<String, String>()

    @Volatile
    private var pendingDraft: CashierDraft? = null
    @Volatile
    private var pendingUserConfirmed = false
    @Volatile
    private var lastCancelClickAt: Long = 0L
    @Volatile
    private var lastRecordedScreenKey: String = ""
    @Volatile
    private var lastRecordedScreenAt: Long = 0L

    private val debounceRunnable = Runnable { scheduleScanOnWorker() }
    @Volatile
    private var rescanScheduled = false
    private val rescanRunnable = Runnable {
        rescanScheduled = false
        scheduleScanOnWorker()
    }
    private val cashierExitCheckRunnable = Runnable { checkCashierExitOnMainThread() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        ServiceStatusTracker.setAccessibilityConnected(true)
        LedgerNotificationHelper.cancelAccessibilityDropped(this)
        val app = application as? MeowLedgerApp
        if (app?.preferences?.settings?.value?.keepAliveForegroundEnabled == true) {
            KeepAliveForegroundService.start(this)
        }
    }

    @Suppress("DEPRECATION")
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != PaymentParser.PKG_WECHAT && pkg != PaymentParser.PKG_ALIPAY) return

        ServiceStatusTracker.recordAccessibilityEvent(pkg)

        val app = application as? MeowLedgerApp ?: return
        if (!app.preferences.settings.value.autoAccessibilityEnabled) return

        // Handle user clicks on Cashier confirm / cancel buttons (inspect both event & source node)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val sourceNode = runCatching { event.source }.getOrNull()
            val clickedText = buildString {
                event.text?.forEach { append(it).append(' ') }
                event.contentDescription?.let { append(it).append(' ') }
                sourceNode?.text?.let { append(it).append(' ') }
                sourceNode?.contentDescription?.let { append(it) }
            }.trim()
            runCatching { sourceNode?.recycle() }

            if (clickedText.isNotEmpty()) {
                if (CANCEL_BUTTON_HINTS.any { clickedText.contains(it) }) {
                    lastCancelClickAt = System.currentTimeMillis()
                    clearPendingDraft()
                } else if (CONFIRM_BUTTON_HINTS.any { clickedText.contains(it) }) {
                    pendingUserConfirmed = true
                    val activeDraft = pendingDraft
                    if (activeDraft != null && activeDraft.type == com.starxi.meowledger.data.TransactionType.INCOME) {
                        // 转账待收款页点击「收款」后可能原地刷新也可能秒退回聊天页，1.5 秒后若未由结果页直接记账则自动补录
                        scheduleIncomeConfirmFallback(activeDraft)
                    }
                    scheduleCashierExitCheck()
                }
            }
        }

        // 只在窗口切换时记录 Activity/窗口类名：忽略短暂的 Dialog/PopupWindow/Toast，避免覆盖底下的支付页类名
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val cls = event.className?.toString()?.trim().orEmpty()
            if (cls.isNotEmpty() && (!isTransientWidgetClass(cls) || lastClassNameByPkg[pkg].isNullOrBlank())) {
                lastClassNameByPkg[pkg] = cls
            }
        }

        val currentCls = lastClassNameByPkg[pkg].orEmpty()
        // 严格白名单模式：非支付/转账/红包/群收款/收银台页面直接忽略，零节点遍历、零日志、省电防查杀
        if (!isWhitelistedPaymentClass(currentCls)) {
            if (pendingDraft != null) {
                scheduleCashierExitCheck()
            }
            return
        }

        // 白名单交易页面全速 250ms 尾沿防抖 + 950ms 复扫
        mainHandler.removeCallbacks(debounceRunnable)
        mainHandler.postDelayed(debounceRunnable, DEBOUNCE_MS)
        if (!rescanScheduled) {
            rescanScheduled = true
            mainHandler.postDelayed(rescanRunnable, RESCAN_MS)
        }
    }

    private fun scheduleScanOnWorker() {
        if (!scanRunning.compareAndSet(false, true)) return
        runCatching {
            scanExecutor.execute {
                try {
                    runScanInternal()
                } finally {
                    scanRunning.set(false)
                }
            }
        }.onFailure {
            scanRunning.set(false)
        }
    }

    @Suppress("DEPRECATION")
    private fun runScanInternal() {
        val app = application as? MeowLedgerApp ?: return
        if (!app.preferences.settings.value.autoAccessibilityEnabled) return

        val pending = ArrayList<Triple<String, String, List<String>>>()
        val pendingAa = ArrayList<Pair<String, com.starxi.meowledger.parser.GroupCollectionSnapshot>>()
        var rootsByPkg: Map<String, List<Pair<AccessibilityNodeInfo, String>>> = emptyMap()
        try {
            rootsByPkg = collectTargetRoots()
            val targets = listOf(PaymentParser.PKG_WECHAT, PaymentParser.PKG_ALIPAY)
            for (pkg in targets) {
                val entries = rootsByPkg[pkg].orEmpty()
                if (entries.isEmpty()) continue

                val merged = LinkedHashSet<String>()
                var activeWindowLines: List<String> = emptyList()
                var rootClassName = ""
                for ((idx, entry) in entries.withIndex()) {
                    val (root, cls) = entry
                    if (rootClassName.isBlank() && cls.isNotBlank()) rootClassName = cls
                    val local = ArrayList<String>(64)
                    collectNodeTexts(root, local, maxDepth = 28, maxItems = 180)
                    if (idx == 0) activeWindowLines = local
                    for (line in local) {
                        if (merged.size >= 360) break
                        merged.add(line)
                    }
                }
                val lines = merged.toList()
                if (lines.isEmpty()) continue

                val className = lastClassNameByPkg[pkg].orEmpty().ifBlank { rootClassName }
                // 双重白名单校验：仅在支付、转账、红包、群收款、扫码小程序等白名单页才解析
                if (!isWhitelistedPaymentClass(className)) {
                    continue
                }

                // 0. 微信官方群收款详情页（PaylistAAUI）走累计增量同步，不误记总额、不重复记账
                val aaSnapshot = PaymentParser.parseGroupCollectionScreen(pkg, lines, className)
                if (aaSnapshot != null) {
                    pendingAa.add(pkg to aaSnapshot)
                    continue
                }

                // 微信/支付宝自带指纹或密码弹窗（如 RemittanceUI "返回 | 请验证指纹"）不带金额，直接确认已挂起的草稿并跳过噪音诊断日志
                val isAuthOverlayFrame = lines.any { l -> IN_APP_AUTH_HINTS.any { l.contains(it) } }
                if (isAuthOverlayFrame && pendingDraft != null) {
                    pendingUserConfirmed = true
                    scheduleCashierExitCheck()
                    continue
                }

                // 优先用顶层活跃窗口单独识别收银台草稿，防止底层扫码小程序残留的「添加备注/去绑定」污染精简提交态
                val draft = (if (activeWindowLines.isNotEmpty()) PaymentParser.parseCashierDraft(pkg, activeWindowLines, className) else null)
                    ?: PaymentParser.parseCashierDraft(pkg, lines, className)
                    ?: PaymentParser.parsePendingReceiveDraft(pkg, lines, className)
                if (draft != null) {
                    armPendingDraft(draft)
                    // 已被识别为收银台/待收款草稿的正常中间页，不再刷屏写入「未匹配(非支付完成页面)」诊断日志
                    continue
                }

                if (!hasPaymentFeature(className, lines)) continue
                val screenKey = "$pkg|$className|${lines.take(10).joinToString("|")}"
                val now = System.currentTimeMillis()
                if (screenKey == lastRecordedScreenKey && now - lastRecordedScreenAt < SAME_SCREEN_DEDUP_MS) {
                    continue
                }
                pending.add(Triple(pkg, className, lines))
            }
        } catch (_: Exception) {
            // 页面切换瞬间节点失效时跳过本轮，交给下一次防抖/复扫
        } finally {
            for (entries in rootsByPkg.values) {
                for ((root, _) in entries) {
                    runCatching { root.recycle() }
                }
            }
        }

        if (pendingAa.isNotEmpty()) {
            serviceScope.launch {
                for ((pkg, snapshot) in pendingAa) {
                    runCatching {
                        app.repository.processGroupCollectionSnapshot(snapshot, pkg)
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            serviceScope.launch {
                for ((pkg, className, lines) in pending) {
                    runCatching {
                        val recorded = app.repository.processAutoAccessibility(
                            packageName = pkg,
                            screenLines = lines,
                            windowClassName = className
                        )
                        if (recorded) {
                            lastRecordedScreenKey = "$pkg|$className|${lines.take(10).joinToString("|")}"
                            lastRecordedScreenAt = System.currentTimeMillis()
                            clearPendingDraft()
                        }
                    }
                }
            }
        }
    }

    private fun armPendingDraft(draft: CashierDraft) {
        if (System.currentTimeMillis() - lastCancelClickAt < CANCEL_COOLDOWN_MS) return
        val prev = pendingDraft
        val mergedAuth = draft.sawAuthStep || (prev != null && prev.amountCents == draft.amountCents && prev.sawAuthStep)
        val mergedSubmitting = draft.isAuthSubmitting || (prev != null && prev.amountCents == draft.amountCents && prev.isAuthSubmitting)
        pendingDraft = draft.copy(sawAuthStep = mergedAuth, isAuthSubmitting = mergedSubmitting)
        if (mergedSubmitting) {
            pendingUserConfirmed = true
        }
        ServiceStatusTracker.setPendingCashierSummary(
            "待确认：${draft.merchant} ${MoneyFormat.formatYuanSymbol(draft.amountCents)}"
        )
        scheduleCashierExitCheck()
    }

    private fun scheduleCashierExitCheck() {
        mainHandler.removeCallbacks(cashierExitCheckRunnable)
        mainHandler.postDelayed(cashierExitCheckRunnable, CASHIER_EXIT_CHECK_MS)
    }

    private fun scheduleIncomeConfirmFallback(draft: CashierDraft) {
        val app = application as? MeowLedgerApp ?: return
        mainHandler.postDelayed({
            if (System.currentTimeMillis() - lastCancelClickAt < CANCEL_COOLDOWN_MS) return@postDelayed
            // If result screen already recorded & cleared pendingDraft, skip
            val current = pendingDraft
            if (current != null &&
                current.type == com.starxi.meowledger.data.TransactionType.INCOME &&
                current.amountCents == draft.amountCents &&
                pendingUserConfirmed
            ) {
                clearPendingDraft()
                serviceScope.launch {
                    runCatching {
                        app.repository.processCashierFallback(draft)
                    }
                }
            }
        }, CASHIER_COMMIT_GRACE_MS)
    }

    private fun clearPendingDraft() {
        pendingDraft = null
        pendingUserConfirmed = false
        mainHandler.removeCallbacks(cashierExitCheckRunnable)
        ServiceStatusTracker.setPendingCashierSummary("")
    }

    @Suppress("DEPRECATION")
    private fun checkCashierExitOnMainThread() {
        val draft = pendingDraft ?: return
        val app = application as? MeowLedgerApp ?: return
        val now = System.currentTimeMillis()
        if (now - draft.capturedAtMillis > CASHIER_DRAFT_TTL_MS) {
            clearPendingDraft()
            return
        }

        val activeRoot = runCatching { rootInActiveWindow }.getOrNull()
        val activePkg = activeRoot?.packageName?.toString().orEmpty()
        runCatching { activeRoot?.recycle() }

        // Still inside WeChat/Alipay — check if cashier already exited back to chat or QR mini-program/WebView after confirming auth
        if (activePkg == draft.packageName) {
            val curCls = lastClassNameByPkg[draft.packageName].orEmpty().lowercase()
            val draftCls = draft.sourceClassName.lowercase()
            val fromCashierSheet = draftCls.contains("liteapp") || draftCls.contains("walletpay") ||
                draftCls.contains("cashier") || draftCls.contains("remittance")
            val exitedCashierInsideApp =
                curCls.contains("launcherui") ||
                curCls.contains("chattingui") ||
                (fromCashierSheet && (curCls.contains("appbrand") || curCls.contains("webview") || curCls.contains("scanui")))
            if (exitedCashierInsideApp && (pendingUserConfirmed || draft.isAuthSubmitting) && now - lastCancelClickAt >= CANCEL_COOLDOWN_MS) {
                clearPendingDraft()
                mainHandler.postDelayed({
                    if (System.currentTimeMillis() - lastCancelClickAt < CANCEL_COOLDOWN_MS) return@postDelayed
                    serviceScope.launch {
                        runCatching { app.repository.processCashierFallback(draft) }
                    }
                }, CASHIER_COMMIT_GRACE_MS)
                return
            }
            if (now - draft.capturedAtMillis < CASHIER_DRAFT_TTL_MS - 2_000L) {
                scheduleCashierExitCheck()
            } else {
                clearPendingDraft()
            }
            return
        }

        // System biometric / fingerprint / face auth dialog overlaid on top of WeChat/Alipay
        val activeLower = activePkg.lowercase()
        if (BIOMETRIC_OVERLAY_HINTS.any { activeLower.contains(it) }) {
            pendingUserConfirmed = true
            if (now - draft.capturedAtMillis < CASHIER_DRAFT_TTL_MS - 2_000L) {
                scheduleCashierExitCheck()
            } else {
                clearPendingDraft()
            }
            return
        }

        // Exited WeChat/Alipay back to another app (e.g. Douyin / Bilibili / caller app)
        if (now - lastCancelClickAt < CANCEL_COOLDOWN_MS) {
            clearPendingDraft()
            return
        }
        // 严禁仅因初始密码页出现过「使用密码/请输入支付密码」就自动补录，必须经过真实确认/生物识别/精简提交态
        val confirmed = pendingUserConfirmed || draft.isAuthSubmitting
        clearPendingDraft()
        if (!confirmed) return

        // Avoid committing if the user just went to home launcher without active submitting confirmation
        if (activeLower.contains("launcher") && !draft.isAuthSubmitting) return

        // Delay briefly so official WeChat/CMB notification (if any) wins first; Mutex + dedup avoids double entry
        mainHandler.postDelayed({
            if (System.currentTimeMillis() - lastCancelClickAt < CANCEL_COOLDOWN_MS) return@postDelayed
            serviceScope.launch {
                runCatching {
                    app.repository.processCashierFallback(draft)
                }
            }
        }, CASHIER_COMMIT_GRACE_MS)
    }

    private fun hasPaymentFeature(className: String, lines: List<String>): Boolean {
        val cls = className.lowercase()
        if (CLASS_NAME_HINTS.any { cls.contains(it) }) return true
        return lines.any { line -> TEXT_HINTS.any { line.contains(it) } }
    }

    @Suppress("DEPRECATION")
    private fun collectTargetRoots(): Map<String, List<Pair<AccessibilityNodeInfo, String>>> {
        val result = LinkedHashMap<String, MutableList<Pair<AccessibilityNodeInfo, String>>>()
        val seenWindowIds = HashSet<Int>()
        val seenRoots = HashSet<AccessibilityNodeInfo>()

        fun putRoot(root: AccessibilityNodeInfo?, windowId: Int?) {
            if (root == null) return
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg != PaymentParser.PKG_WECHAT && pkg != PaymentParser.PKG_ALIPAY) {
                runCatching { root.recycle() }
                return
            }
            if (windowId != null && !seenWindowIds.add(windowId)) {
                runCatching { root.recycle() }
                return
            }
            if (!seenRoots.add(root)) {
                runCatching { root.recycle() }
                return
            }
            val cls = root.className?.toString().orEmpty()
            result.getOrPut(pkg) { ArrayList() }.add(Pair(root, cls))
        }

        runCatching {
            putRoot(rootInActiveWindow, null)
        }

        val wins: List<AccessibilityWindowInfo> = runCatching {
            windows?.toList().orEmpty()
        }.getOrDefault(emptyList())

        for (win in wins) {
            runCatching {
                putRoot(win.root, win.id)
            }
        }
        return result
    }

    @Suppress("DEPRECATION")
    private fun collectNodeTexts(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxDepth: Int,
        maxItems: Int
    ) {
        if (node == null || maxDepth <= 0 || out.size >= maxItems) return

        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty() && text.length <= 80) {
            out.add(text)
        } else {
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty() && desc.length <= 80) {
                out.add(desc)
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= maxItems) break
            val child = node.getChild(i)
            if (child != null) {
                try {
                    collectNodeTexts(child, out, maxDepth - 1, maxItems)
                } finally {
                    runCatching { child.recycle() }
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        ServiceStatusTracker.setAccessibilityConnected(false)
        val app = application as? MeowLedgerApp
        if (app != null &&
            app.preferences.settings.value.autoAccessibilityEnabled &&
            !PermissionChecker.isAccessibilityServiceEnabled(this)
        ) {
            LedgerNotificationHelper.notifyAccessibilityDropped(this)
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ServiceStatusTracker.setAccessibilityConnected(false)
        clearPendingDraft()
        rescanScheduled = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { scanExecutor.shutdownNow() }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DEBOUNCE_MS = 250L
        private const val RESCAN_MS = 950L
        private const val CASHIER_EXIT_CHECK_MS = 900L
        private const val CASHIER_COMMIT_GRACE_MS = 1_500L
        private const val CASHIER_DRAFT_TTL_MS = 25_000L
        private const val CANCEL_COOLDOWN_MS = 4_000L
        private const val SAME_SCREEN_DEDUP_MS = 45_000L

        private val BLOCKED_CLASS_HINTS = listOf(
            "launcherui", "chattingui", "walletorderlist", "billlist", "orderlist",
            "timelineui", "snsui", "addressui", "searchui", "webview"
        )

        private val BIOMETRIC_OVERLAY_HINTS = listOf(
            "systemui", "biometric", "fingerprint", "face", "keyguard"
        )

        private val CLASS_NAME_HINTS = listOf(
            "wallet", "pay", "remittance", "cashier", "order", "result", "luckymoney",
            "wxaliteapp", "liteapp", "paylistaa", "aaui",
            "uipagefragmentactivity", "kinda", "offline", "collect",
            "msp", "flybird", "onsite", "nebula"
        )
        private val TRANSIENT_WIDGET_CLASS_HINTS = listOf(
            ".dialog", "alertdialog", "popupwindow", "toast", "bottomsheet",
            "framelayout", "linearlayout", "relativelayout", "viewgroup", "progressbar"
        )

        internal fun isWhitelistedPaymentClass(className: String): Boolean {
            if (className.isBlank()) return false
            val cls = className.lowercase()
            if (BLOCKED_CLASS_HINTS.any { cls.contains(it) }) return false
            return CLASS_NAME_HINTS.any { cls.contains(it) } || cls.contains("appbrand")
        }

        internal fun isTransientWidgetClass(className: String): Boolean {
            if (className.isBlank()) return false
            val cls = className.lowercase()
            return TRANSIENT_WIDGET_CLASS_HINTS.any { cls.contains(it) }
        }
        private val TEXT_HINTS = listOf(
            "支付", "付款", "收款", "转账", "红包", "已存入", "¥", "￥", "元", "完成"
        )
        private val CONFIRM_BUTTON_HINTS = listOf(
            "确认支付", "立即支付", "确认付款", "立即付款", "塞钱进红包", "确认转账", "支付",
            "确认收款", "收款", "转账"
        )
        private val IN_APP_AUTH_HINTS = listOf(
            "请验证指纹", "验证指纹", "指纹验证", "验证面容", "面容验证", "正在支付", "支付中"
        )
        private val CANCEL_BUTTON_HINTS = listOf(
            "取消", "放弃", "关闭", "暂不支付", "放弃付款", "退还", "立即退还"
        )
    }
}
