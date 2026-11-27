package com.personalbackup.monitor.receivers

import android.content.BroadcastReceiver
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
 * Detects app installs and uninstalls.
 */
class AppInstallReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AppInstallReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = PrefsManager(context)
        if (!prefs.monitorAppInstalls || !prefs.isEmailConfigured()) return

        val packageName = intent.data?.schemeSpecificPart ?: return
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        val (action, emoji) = when (intent.action) {
            Intent.ACTION_PACKAGE_ADDED -> "Installed" to "📥"
            Intent.ACTION_PACKAGE_REMOVED -> "Uninstalled" to "📤"
            Intent.ACTION_PACKAGE_REPLACED -> "Updated" to "🔄"
            else -> return
        }

        // Try to get app name
        val appName = try {
            if (action != "Uninstalled") {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(appInfo).toString()
            } else packageName
        } catch (e: Exception) {
            packageName
        }

        val body = buildString {
            appendLine("$emoji App $action")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("App: $appName")
            appendLine("Package: $packageName")
            appendLine("Action: $action")
            appendLine("Time: $dateStr")
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        CoroutineScope(Dispatchers.IO).launch {
            EmailSender(context).sendTextEmail(
                "$emoji App $action: $appName — $dateStr",
                body
            )
        }
    }
}
