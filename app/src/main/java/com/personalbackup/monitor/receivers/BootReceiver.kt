package com.personalbackup.monitor.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.personalbackup.monitor.services.MonitorService
import com.personalbackup.monitor.utils.PrefsManager

/**
 * Restarts the monitoring service after device reboot.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = PrefsManager(context)
        if (prefs.serviceRunning && prefs.isEmailConfigured()) {
            Log.d(TAG, "Boot completed — restarting monitor service")
            MonitorService.start(context)
        }
    }
}
