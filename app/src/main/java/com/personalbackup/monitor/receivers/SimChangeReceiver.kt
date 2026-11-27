package com.personalbackup.monitor.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detects SIM card changes and sends an alert email.
 */
class SimChangeReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SimChangeReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.intent.action.SIM_STATE_CHANGED") return

        val simState = intent.getStringExtra("ss") ?: return
        if (simState != "LOADED" && simState != "READY") return

        val prefs = PrefsManager(context)
        if (!prefs.monitorSim || !prefs.isEmailConfigured()) return

        try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val operator = tm.networkOperatorName ?: "Unknown"
            val simOperator = tm.simOperatorName ?: "Unknown"
            val countryIso = tm.networkCountryIso ?: "Unknown"

            val storedOperator = prefs.lastSimOperator
            if (storedOperator.isNotBlank() && storedOperator == simOperator) return

            prefs.lastSimOperator = simOperator
            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

            val body = buildString {
                appendLine("⚠️ SIM CARD CHANGE DETECTED")
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Time: $dateStr")
                appendLine("SIM Operator: $simOperator")
                appendLine("Network Operator: $operator")
                appendLine("Country: ${countryIso.uppercase()}")
                if (storedOperator.isNotBlank()) {
                    appendLine()
                    appendLine("Previous SIM: $storedOperator")
                }
                appendLine()
                appendLine("⚠️ If you did NOT change SIM cards, your phone may have been compromised!")
                appendLine()
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Sent by Personal Backup Monitor")
            }

            CoroutineScope(Dispatchers.IO).launch {
                EmailSender(context).sendTextEmail(
                    "⚠️ SIM CARD CHANGED — $simOperator — $dateStr",
                    body
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting SIM change", e)
        }
    }
}
