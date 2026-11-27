package com.personalbackup.monitor.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.personalbackup.monitor.MonitorApp
import com.personalbackup.monitor.R
import com.personalbackup.monitor.ui.MainActivity
import com.personalbackup.monitor.utils.CallLogReader
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.MediaEntry
import com.personalbackup.monitor.utils.MediaObserver
import com.personalbackup.monitor.utils.PrefsManager
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Foreground service that:
 *  - Polls call log every 60 seconds for new entries
 *  - Observes MediaStore for new photos/videos
 *  - SMS is handled separately by SmsReceiver (broadcast)
 */
class MonitorService : Service() {

    companion object {
        private const val TAG = "MonitorService"
        private const val NOTIFICATION_ID = 1001
        private const val CALL_CHECK_INTERVAL_MS = 60_000L  // 1 minute

        fun start(context: Context) {
            val intent = Intent(context, MonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitorService::class.java))
        }
    }

    private lateinit var prefs: PrefsManager
    private lateinit var emailSender: EmailSender
    private lateinit var callLogReader: CallLogReader
    private var mediaObserver: MediaObserver? = null

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var callLogJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        emailSender = EmailSender(this)
        callLogReader = CallLogReader(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        prefs.serviceRunning = true

        startCallLogPolling()
        startMediaObserver()

        Log.d(TAG, "Monitor service started")
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        callLogJob?.cancel()
        mediaObserver?.stopObserving()
        serviceScope.cancel()
        prefs.serviceRunning = false
        Log.d(TAG, "Monitor service stopped")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ─── Call Log Polling ────────────────────────────────────────

    private fun startCallLogPolling() {
        callLogJob?.cancel()
        callLogJob = serviceScope.launch {
            while (isActive) {
                if (prefs.monitorCalls) {
                    checkNewCalls()
                }
                delay(CALL_CHECK_INTERVAL_MS)
            }
        }
    }

    private suspend fun checkNewCalls() {
        val newCalls = callLogReader.getNewCalls(prefs.lastCallTimestamp)
        if (newCalls.isEmpty()) return

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val body = buildString {
            appendLine("📞 New Call Log Entries (${newCalls.size})")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            newCalls.forEach { call ->
                appendLine(call.toReadableString())
            }
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        val latest = newCalls.maxOf { it.date }
        prefs.lastCallTimestamp = latest

        emailSender.sendTextEmail(
            subject = "Call Log — ${newCalls.size} new call(s) — ${dateFormat.format(Date())}",
            body = body
        )
    }

    // ─── Media Observer ──────────────────────────────────────────

    private fun startMediaObserver() {
        if (!prefs.monitorMedia) return

        mediaObserver = MediaObserver(this) { entry ->
            serviceScope.launch {
                handleNewMedia(entry)
            }
        }
        mediaObserver?.startObserving()
    }

    private suspend fun handleNewMedia(entry: MediaEntry) {
        val typeLabel = if (entry.isVideo) "Video" else "Photo"
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(entry.dateAdded * 1000))

        val body = buildString {
            appendLine("📷 New $typeLabel Detected")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("File: ${entry.displayName}")
            appendLine("Type: ${entry.mimeType}")
            appendLine("Time: $dateStr")
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        if (entry.filePath.isNotBlank()) {
            emailSender.sendEmailWithAttachment(
                subject = "New $typeLabel: ${entry.displayName}",
                body = body,
                filePath = entry.filePath,
                mimeType = entry.mimeType
            )
        } else {
            emailSender.sendTextEmail(
                subject = "New $typeLabel: ${entry.displayName}",
                body = "$body\n[Could not attach file — path not available]"
            )
        }
    }

    // ─── Notification ────────────────────────────────────────────

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, MonitorApp.CHANNEL_ID)
            .setContentTitle("Personal Backup Monitor")
            .setContentText("Monitoring calls, SMS & media")
            .setSmallIcon(R.drawable.ic_monitor)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }
}
