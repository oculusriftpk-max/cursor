package com.personalbackup.monitor.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Manages all app preferences: email config + toggle states.
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("monitor_prefs", Context.MODE_PRIVATE)

    // --- Email settings ---

    var senderEmail: String
        get() = prefs.getString("sender_email", "") ?: ""
        set(value) = prefs.edit { putString("sender_email", value) }

    var senderPassword: String
        get() = prefs.getString("sender_password", "") ?: ""
        set(value) = prefs.edit { putString("sender_password", value) }

    var recipientEmail: String
        get() = prefs.getString("recipient_email", "") ?: ""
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

    var serviceRunning: Boolean
        get() = prefs.getBoolean("service_running", false)
        set(value) = prefs.edit { putBoolean("service_running", value) }

    // --- Last-seen timestamps (to avoid re-sending old items) ---

    var lastCallTimestamp: Long
        get() = prefs.getLong("last_call_ts", System.currentTimeMillis())
        set(value) = prefs.edit { putLong("last_call_ts", value) }

    var lastMediaId: Long
        get() = prefs.getLong("last_media_id", 0L)
        set(value) = prefs.edit { putLong("last_media_id", value) }

    fun isEmailConfigured(): Boolean {
        return senderEmail.isNotBlank()
                && senderPassword.isNotBlank()
                && recipientEmail.isNotBlank()
    }
}
