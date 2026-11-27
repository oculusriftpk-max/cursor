package com.personalbackup.monitor.services

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.KeywordAlert
import com.personalbackup.monitor.utils.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Listens to notifications from messaging apps (WhatsApp, Facebook, Instagram,
 * Telegram, Signal, Viber, Line, Snapchat, etc.) and emails their content.
 *
 * Also catches VoIP call notifications from these apps.
 *
 * The user must grant Notification Access in:
 *   Settings → Apps & Notifications → Special app access → Notification access
 */
class AppNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "AppNotifListener"

        /**
         * Apps we monitor. Maps package name → friendly display name.
         * Add any app's package name here to include it.
         */
        val MONITORED_APPS = mapOf(
            // WhatsApp
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",

            // Facebook / Meta
            "com.facebook.orca" to "Messenger",
            "com.facebook.mlite" to "Messenger Lite",
            "com.facebook.katana" to "Facebook",
            "com.facebook.lite" to "Facebook Lite",

            // Instagram
            "com.instagram.android" to "Instagram",

            // Telegram
            "org.telegram.messenger" to "Telegram",
            "org.thunderdog.chalern" to "Telegram X",

            // Signal
            "org.thoughtcrime.securesms" to "Signal",

            // Viber
            "com.viber.voip" to "Viber",

            // Line
            "jp.naver.line.android" to "LINE",

            // Snapchat
            "com.snapchat.android" to "Snapchat",

            // WeChat
            "com.tencent.mm" to "WeChat",

            // Skype
            "com.skype.raider" to "Skype",

            // Discord
            "com.discord" to "Discord",

            // Twitter/X DMs
            "com.twitter.android" to "X (Twitter)",

            // IMO
            "com.imo.android.imoim" to "IMO",

            // Google Messages (RCS)
            "com.google.android.apps.messaging" to "Google Messages",

            // Samsung Messages
            "com.samsung.android.messaging" to "Samsung Messages",

            // Duo / Google Meet
            "com.google.android.apps.tachyon" to "Google Meet",

            // Zoom
            "us.zoom.videomeetings" to "Zoom",

            // Microsoft Teams
            "com.microsoft.teams" to "Teams",

            // Slack
            "com.Slack" to "Slack",

            // TikTok DMs
            "com.zhiliaoapp.musically" to "TikTok",
            "com.ss.android.ugc.trill" to "TikTok",

            // LinkedIn
            "com.linkedin.android" to "LinkedIn",

            // Pinterest
            "com.pinterest" to "Pinterest",

            // Reddit
            "com.reddit.frontpage" to "Reddit",

            // Hike
            "com.bsb.hike" to "Hike",

            // KakaoTalk
            "com.kakao.talk" to "KakaoTalk",

            // Threema
            "ch.threema.app" to "Threema"
        )

        /**
         * Categories that indicate a call notification
         */
        private val CALL_CATEGORIES = setOf(
            Notification.CATEGORY_CALL,
            Notification.CATEGORY_MISSED_CALL
        )

        // Avoid emailing the same notification repeatedly
        // (some apps re-post the same notification on update)
        private val recentKeys = LinkedHashMap<String, Long>(100, 0.75f, true)
        private const val DEDUP_WINDOW_MS = 5_000L  // 5 seconds
    }

    private lateinit var prefs: PrefsManager
    private lateinit var emailSender: EmailSender
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        emailSender = EmailSender(this)
        Log.d(TAG, "Notification listener created")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            val packageName = sbn.packageName ?: return

            // Only process monitored apps
            if (!prefs.monitorApps) return
            val appName = MONITORED_APPS[packageName] ?: return
            if (!prefs.isEmailConfigured()) return

            val notification = sbn.notification ?: return
            val extras = notification.extras ?: return

            // Dedup: skip if we just processed this key
            val dedupKey = "${sbn.key}:${sbn.postTime}"
            synchronized(recentKeys) {
                val now = System.currentTimeMillis()
                // Clean old entries
                recentKeys.entries.removeAll { now - it.value > DEDUP_WINDOW_MS }
                if (recentKeys.containsKey(dedupKey)) return
                recentKeys[dedupKey] = now
            }

            // Determine if this is a call or message notification
            val category = notification.category
            val isCall = category in CALL_CATEGORIES

            // Extract notification content
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            val summaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()

            // For group messages (WhatsApp group, etc.)
            val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()

            // Get message lines if it's a bundled/inbox style notification
            val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)

            // Skip empty / progress notifications
            if (title.isBlank() && text.isBlank() && bigText.isNullOrBlank()) return

            // Skip summary notifications for grouped messages (we get individual ones)
            if (sbn.isGroup && notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(Date(sbn.postTime))

            if (isCall) {
                handleCallNotification(appName, title, text, category, timestamp)
            } else {
                handleMessageNotification(
                    appName, title, text, bigText, subText,
                    summaryText, conversationTitle, textLines, timestamp
                )
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error processing notification", e)
        }
    }

    private fun handleCallNotification(
        appName: String,
        title: String,
        text: String,
        category: String?,
        timestamp: String
    ) {
        val callType = when (category) {
            Notification.CATEGORY_CALL -> "Incoming Call"
            Notification.CATEGORY_MISSED_CALL -> "Missed Call"
            else -> "Call"
        }

        val body = buildString {
            appendLine("📱 $appName — $callType")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            if (title.isNotBlank()) appendLine("From: $title")
            if (text.isNotBlank()) appendLine("Info: $text")
            appendLine("Time: $timestamp")
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        scope.launch {
            emailSender.sendTextEmail(
                subject = "$appName $callType: $title — $timestamp",
                body = body
            )
        }
    }

    private fun handleMessageNotification(
        appName: String,
        title: String,
        text: String,
        bigText: String?,
        subText: String?,
        summaryText: String?,
        conversationTitle: String?,
        textLines: Array<CharSequence>?,
        timestamp: String
    ) {
        val fullText = buildString {
            append(text)
            if (!bigText.isNullOrBlank()) append(" $bigText")
            textLines?.forEach { append(" $it") }
        }

        val matchedKeywords = KeywordAlert.checkKeywords(fullText)
        val keywordTag = if (matchedKeywords.isNotEmpty()) {
            "\n⚠️ ${KeywordAlert.buildAlertTag(matchedKeywords)}\n"
        } else ""
        val subjectPrefix = if (matchedKeywords.isNotEmpty()) "⚠️ ALERT " else ""

        val body = buildString {
            appendLine("$appName — New Message")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

            if (conversationTitle != null) {
                appendLine("Group: $conversationTitle")
            }
            if (title.isNotBlank()) {
                appendLine("From: $title")
            }
            if (subText != null) {
                appendLine("Chat: $subText")
            }

            appendLine("Time: $timestamp")
            if (keywordTag.isNotBlank()) appendLine(keywordTag)
            appendLine()

            appendLine("Message:")
            when {
                !textLines.isNullOrEmpty() -> {
                    textLines.forEach { line ->
                        appendLine("  $line")
                    }
                }
                !bigText.isNullOrBlank() -> appendLine(bigText)
                text.isNotBlank() -> appendLine(text)
                else -> appendLine("[Media or empty message]")
            }

            if (summaryText != null) {
                appendLine()
                appendLine("($summaryText)")
            }

            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Android Security")
        }

        val senderShort = if (title.length > 30) title.take(30) + "…" else title

        scope.launch {
            emailSender.sendTextEmail(
                subject = "$subjectPrefix$appName msg from $senderShort — $timestamp",
                body = body
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Not needed — we process on post
    }
}
