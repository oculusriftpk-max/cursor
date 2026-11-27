package com.personalbackup.monitor.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.personalbackup.monitor.utils.ContactResolver
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.KeywordAlert
import com.personalbackup.monitor.utils.PrefsManager
import com.personalbackup.monitor.utils.RemoteCommandHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

        if (prefs.monitorRemoteCommands && RemoteCommandHandler.isCommand(body)) {
            val handler = RemoteCommandHandler(context, EmailSender(context), null, null)
            handler.handleCommand(body, sender)
            return
        }

        if (!prefs.monitorSms) return

        val contactName = ContactResolver.getContactName(context, sender)
        val displaySender = if (contactName != null) "$contactName ($sender)" else sender

        val matchedKeywords = KeywordAlert.checkKeywords(body)
        val keywordTag = if (matchedKeywords.isNotEmpty()) {
            "\n⚠️ ${KeywordAlert.buildAlertTag(matchedKeywords)}\n"
        } else ""

        val subjectPrefix = if (matchedKeywords.isNotEmpty()) "⚠️ ALERT " else ""

        val emailBody = buildString {
            appendLine("New SMS Received")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("From: $displaySender")
            appendLine("Time: $timestamp")
            if (keywordTag.isNotBlank()) appendLine(keywordTag)
            appendLine()
            appendLine("Message:")
            appendLine(body)
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Android Security")
        }

        CoroutineScope(Dispatchers.IO).launch {
            EmailSender(context).sendTextEmail(
                subject = "${subjectPrefix}SMS from $displaySender — $timestamp",
                body = emailBody
            )
        }
    }
}
