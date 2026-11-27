package com.personalbackup.monitor.receivers

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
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
 * Device Admin receiver that detects wrong password attempts.
 * User must enable this as Device Administrator in Settings.
 */
class MonitorDeviceAdminReceiver : DeviceAdminReceiver() {

    companion object {
        private const val TAG = "DeviceAdmin"
        private var failCount = 0
        private const val ALERT_THRESHOLD = 3
    }

    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        failCount++
        Log.d(TAG, "Password failed attempt #$failCount")

        val prefs = PrefsManager(context)
        if (!prefs.monitorWrongPassword || !prefs.isEmailConfigured()) return

        if (failCount >= ALERT_THRESHOLD) {
            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

            val body = buildString {
                appendLine("🔐 WRONG PASSWORD ALERT")
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Failed attempts: $failCount")
                appendLine("Time: $dateStr")
                appendLine()
                appendLine("⚠️ Someone may be trying to unlock your phone!")
                appendLine()
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Sent by Personal Backup Monitor")
            }

            CoroutineScope(Dispatchers.IO).launch {
                EmailSender(context).sendTextEmail(
                    "🔐 Wrong Password — $failCount attempts — $dateStr",
                    body
                )
            }

            failCount = 0 // Reset after alert
        }
    }

    override fun onPasswordSucceeded(context: Context, intent: Intent) {
        super.onPasswordSucceeded(context, intent)
        failCount = 0
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d(TAG, "Device admin enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.d(TAG, "Device admin disabled")
    }
}
