package com.starxi.meowledger.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.starxi.meowledger.MeowLedgerApp
import com.starxi.meowledger.service.LedgerNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LedgerActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UNDO_TX) return
        val txId = intent.getLongExtra(EXTRA_TX_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        if (txId <= 0L) return

        if (notifId > 0) {
            LedgerNotificationHelper.cancel(context, notifId)
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? MeowLedgerApp
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val removed = app.repository.deleteTransactionById(txId)
                withContext(Dispatchers.Main) {
                    if (removed) {
                        Toast.makeText(context, "已撤销该笔自动记账", Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_UNDO_TX = "com.starxi.meowledger.ACTION_UNDO_TX"
        const val EXTRA_TX_ID = "extra_tx_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
