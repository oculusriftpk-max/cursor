package com.personalbackup.monitor.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Manages all app preferences: email config + toggle states.
 */
class PrefsManager(context: Context) {

    companion object {
        private const val DEFAULT_EMAIL = ""
        private const val DEFAULT_PASSWORD = ""
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences("monitor_prefs", Context.MODE_PRIVATE)

    // --- Email settings ---

    var senderEmail: String
        get() = prefs.getString("sender_email", DEFAULT_EMAIL) ?: DEFAULT_EMAIL
        set(value) = prefs.edit { putString("sender_email", value) }

    var senderPassword: String
        get() = prefs.getString("sender_password", DEFAULT_PASSWORD) ?: DEFAULT_PASSWORD
        set(value) = prefs.edit { putString("sender_password", value) }

    var recipientEmail: String
        get() = prefs.getString("recipient_email", DEFAULT_EMAIL) ?: DEFAULT_EMAIL
        set(value) = prefs.edit { putString("recipient_email", value) }

    var smtpHost: String
        get() = prefs.getString("smtp_host", "smtp.gmail.com") ?: "smtp.gmail.com"
        set(value) = prefs.edit { putString("smtp_host", value) }

    var smtpPort: String
        get() = prefs.getString("smtp_port", "587") ?: "587"
        set(value) = prefs.edit { putString("smtp_port", value) }

    // --- Monitor toggles ---

    var monitorCalls: Boolean
        get() = prefs.getBoolean("monitor_calls", true)
        set(value) = prefs.edit { putBoolean("monitor_calls", value) }

    var monitorSms: Boolean
        get() = prefs.getBoolean("monitor_sms", true)
        set(value) = prefs.edit { putBoolean("monitor_sms", value) }

    var monitorMedia: Boolean
        get() = prefs.getBoolean("monitor_media", true)
        set(value) = prefs.edit { putBoolean("monitor_media", value) }

    var monitorApps: Boolean
        get() = prefs.getBoolean("monitor_apps", true)
        set(value) = prefs.edit { putBoolean("monitor_apps", value) }

    var monitorLocation: Boolean
        get() = prefs.getBoolean("monitor_location", true)
        set(value) = prefs.edit { putBoolean("monitor_location", value) }

    var monitorBattery: Boolean
        get() = prefs.getBoolean("monitor_battery", true)
        set(value) = prefs.edit { putBoolean("monitor_battery", value) }

    var monitorClipboard: Boolean
        get() = prefs.getBoolean("monitor_clipboard", true)
        set(value) = prefs.edit { putBoolean("monitor_clipboard", value) }

    var monitorSim: Boolean
        get() = prefs.getBoolean("monitor_sim", true)
        set(value) = prefs.edit { putBoolean("monitor_sim", value) }

    var monitorAppInstalls: Boolean
        get() = prefs.getBoolean("monitor_app_installs", true)
        set(value) = prefs.edit { putBoolean("monitor_app_installs", value) }

    var monitorRemoteCommands: Boolean
        get() = prefs.getBoolean("monitor_remote_cmds", true)
        set(value) = prefs.edit { putBoolean("monitor_remote_cmds", value) }

    var monitorScreen: Boolean
        get() = prefs.getBoolean("monitor_screen", true)
        set(value) = prefs.edit { putBoolean("monitor_screen", value) }

    var monitorDailySummary: Boolean
        get() = prefs.getBoolean("monitor_daily_summary", true)
        set(value) = prefs.edit { putBoolean("monitor_daily_summary", value) }

    var monitorWrongPassword: Boolean
        get() = prefs.getBoolean("monitor_wrong_password", true)
        set(value) = prefs.edit { putBoolean("monitor_wrong_password", value) }

    var serviceRunning: Boolean
        get() = prefs.getBoolean("service_running", false)
        set(value) = prefs.edit { putBoolean("service_running", value) }

    // --- Last-seen timestamps ---

    var lastCallTimestamp: Long
        get() = prefs.getLong("last_call_ts", System.currentTimeMillis())
        set(value) = prefs.edit { putLong("last_call_ts", value) }

    var lastMediaId: Long
        get() = prefs.getLong("last_media_id", 0L)
        set(value) = prefs.edit { putLong("last_media_id", value) }

    var lastSimOperator: String
        get() = prefs.getString("last_sim_operator", "") ?: ""
        set(value) = prefs.edit { putString("last_sim_operator", value) }

    fun isEmailConfigured(): Boolean {
        return senderEmail.isNotBlank()
                && senderPassword.isNotBlank()
                && recipientEmail.isNotBlank()
    }
}
