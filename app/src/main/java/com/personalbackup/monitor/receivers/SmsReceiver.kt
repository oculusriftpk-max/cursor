package com.personalbackup.monitor.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.PrefsManager
import com.personalbackup.monitor.utils.RemoteCommandHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Receives incoming SMS broadcasts.
 * - If it's a remote command (#LOCATE, #RING, etc.), handles it
 * - Otherwise emails the SMS content
 */
class SmsReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SmsReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = PrefsManager(context)
        if (!prefs.isEmailConfigured()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages[0].displayOriginatingAddress ?: "Unknown"
        val body = messages.joinToString("") { it.displayMessageBody ?: "" }
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(messages[0].timestampMillis))

        // Check for remote commands
        if (prefs.monitorRemoteCommands && RemoteCommandHandler.isCommand(body)) {
            Log.d(TAG, "Remote command received: ${body.trim()}")
            val handler = RemoteCommandHandler(context, EmailSender(context), null, null)
            handler.handleCommand(body, sender)
            return
        }

        // Normal SMS monitoring
        if (!prefs.monitorSms) return

        val emailBody = buildString {
            appendLine("📱 New SMS Received")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("From: $sender")
            appendLine("Time: $timestamp")
            appendLine()
            appendLine("Message:")
            appendLine(body)
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        Log.d(TAG, "SMS received from $sender, sending email...")

        CoroutineScope(Dispatchers.IO).launch {
            val emailSender = EmailSender(context)
            emailSender.sendTextEmail(
                subject = "SMS from $sender — $timestamp",
                body = emailBody
            )
        }
    }
}
