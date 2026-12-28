package com.starxi.meowledger.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.starxi.meowledger.MainActivity
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType

/**
 * Optional Scheme A lightweight floating banner (5s auto-dismiss with quick Edit / Undo).
 * Falls back cleanly to Scheme B notification if overlay permission is not granted.
 */
object FloatingConfirmOverlay {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var dismissRunnable: Runnable? = null

    fun showOrFallback(
        context: Context,
        tx: TransactionEntity,
        settings: LedgerSettings,
        budgetWarning: Boolean,
        onUndo: (Long) -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) {
            LedgerNotificationHelper.notifyAutoRecorded(context, tx, settings, budgetWarning)
            return
        }
        mainHandler.post {
            showInternal(context.applicationContext, tx, settings, onUndo)
        }
    }

    private fun showInternal(
        context: Context,
        tx: TransactionEntity,
        settings: LedgerSettings,
        onUndo: (Long) -> Unit
    ) {
        dismiss(context)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return

        val dp = { value: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value.toFloat(),
                context.resources.displayMetrics
            ).toInt()
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F5FFFFFF"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), settings.skin.effectivePrimaryHex.toInt())
            }
            elevation = dp(8).toFloat()
        }

        val companion = settings.skin.companionName.ifBlank { "汐" }
        val sign = if (tx.type == TransactionType.INCOME) "+" else "-"
        val money = MoneyFormat.formatYuanSymbol(tx.amountCents)
        val titleText = TextView(context).apply {
            text = if (settings.animeCompanionMode) {
                "✦ ${companion}已自动记账：$sign$money"
            } else {
                "已自动记账：$sign$money"
            }
            setTextColor(Color.parseColor("#241E38"))
            textSize = 15f
            paint.isFakeBoldText = true
        }

        val subText = TextView(context).apply {
            text = "${PaymentChannel.label(tx.channel)} · ${tx.category}" +
                if (tx.merchant.isNotBlank()) " · ${tx.merchant}" else ""
            setTextColor(Color.parseColor("#6E658B"))
            textSize = 13f
            setPadding(0, dp(3), 0, dp(8))
        }

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val editBtn = TextView(context).apply {
            text = "改分类"
            setTextColor(settings.skin.effectivePrimaryHex.toInt())
            textSize = 13f
            paint.isFakeBoldText = true
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                dismiss(context)
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(LedgerNotificationHelper.EXTRA_EDIT_TX_ID, tx.id)
                }
                context.startActivity(intent)
            }
        }

        val undoBtn = TextView(context).apply {
            text = "撤销"
            setTextColor(settings.skin.effectiveExpenseHex.toInt())
            textSize = 13f
            paint.isFakeBoldText = true
            setPadding(dp(12), dp(6), dp(8), dp(6))
            setOnClickListener {
                dismiss(context)
                onUndo(tx.id)
            }
        }

        actions.addView(editBtn)
        actions.addView(undoBtn)
        root.addView(titleText)
        root.addView(subText)
        root.addView(actions)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(42)
            horizontalMargin = 0.04f
        }

        runCatching {
            wm.addView(root, params)
            currentView = root
            val runnable = Runnable { dismiss(context) }
            dismissRunnable = runnable
            mainHandler.postDelayed(runnable, 5000L)
        }
    }

    fun dismiss(context: Context) {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        val view = currentView ?: return
        currentView = null
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        runCatching { wm.removeView(view) }
    }
}
