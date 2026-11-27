package com.personalbackup.monitor.services

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.personalbackup.monitor.MonitorApp
import com.personalbackup.monitor.R
import com.personalbackup.monitor.receivers.ScreenReceiver
import com.personalbackup.monitor.ui.MainActivity
import com.personalbackup.monitor.utils.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Foreground service that runs all monitors:
 *  - Call log polling
 *  - Media observer (photos/videos)
 *  - Location tracking
 *  - Battery monitoring
 *  - Clipboard monitoring
 *  - Screen lock/unlock logging
 *  - Daily summary scheduling
 *
 * SMS is handled by SmsReceiver (broadcast)
 * App notifications by AppNotificationListener (system service)
 * SIM changes by SimChangeReceiver (broadcast)
 * App installs by AppInstallReceiver (broadcast)
 * Wrong password by DeviceAdminReceiver
 */
class MonitorService : Service() {

    companion object {
        private const val TAG = "MonitorService"
        private const val NOTIFICATION_ID = 1001
        private const val CALL_CHECK_INTERVAL_MS = 60_000L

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
    private lateinit var emailQueue: EmailQueue

    private var mediaObserver: MediaObserver? = null
    private var locationTracker: LocationTracker? = null
    private var batteryMonitor: BatteryMonitor? = null
    private var clipboardMonitor: ClipboardMonitor? = null
    private var wifiMonitor: WifiMonitor? = null
    private var dailySummary: DailySummary? = null
    private var screenReceiver: ScreenReceiver? = null

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var callLogJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        emailSender = EmailSender(this)
        callLogReader = CallLogReader(this)
        emailQueue = EmailQueue(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        prefs.serviceRunning = true

        startCallLogPolling()
        startMediaObserver()
        startLocationTracking()
        startBatteryMonitor()
        startClipboardMonitor()
        startWifiMonitor()
        startScreenMonitor()
        startDailySummary()
        emailQueue.startNetworkListener()
        emailQueue.processQueue()

        Log.d(TAG, "Monitor service started — all monitors active")
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        callLogJob?.cancel()
        mediaObserver?.stopObserving()
        locationTracker?.stopTracking()
        batteryMonitor?.stopMonitoring()
        clipboardMonitor?.stopMonitoring()
        wifiMonitor?.stopMonitoring()
        unregisterScreenReceiver()
        dailySummary?.cancelDailySummary()
        emailQueue.stopNetworkListener()
        serviceScope.cancel()
        prefs.serviceRunning = false
        Log.d(TAG, "Monitor service stopped")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ─── Call Log Polling ────────────────────────────────────────

    private fun startCallLogPolling() {
        if (!prefs.monitorCalls) return
        callLogJob?.cancel()
        callLogJob = serviceScope.launch {
            while (isActive) {
                checkNewCalls()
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

        prefs.lastCallTimestamp = newCalls.maxOf { it.date }

        emailSender.sendTextEmail(
            subject = "Call Log — ${newCalls.size} new call(s) — ${dateFormat.format(Date())}",
            body = body
        )
    }

    // ─── Media Observer ──────────────────────────────────────────

    private fun startMediaObserver() {
        if (!prefs.monitorMedia) return
        mediaObserver = MediaObserver(this) { entry ->
            serviceScope.launch { handleNewMedia(entry) }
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

    // ─── Location Tracking ───────────────────────────────────────

    private fun startLocationTracking() {
        if (!prefs.monitorLocation) return
        locationTracker = LocationTracker(this, emailSender)
        locationTracker?.startTracking()
    }

    // ─── Battery Monitor ─────────────────────────────────────────

    private fun startBatteryMonitor() {
        if (!prefs.monitorBattery) return
        batteryMonitor = BatteryMonitor(this, emailSender)
        batteryMonitor?.startMonitoring()
    }

    // ─── Clipboard Monitor ───────────────────────────────────────

    private fun startClipboardMonitor() {
        if (!prefs.monitorClipboard) return
        clipboardMonitor = ClipboardMonitor(this, emailSender)
        clipboardMonitor?.startMonitoring()
    }

    // ─── Wi-Fi Monitor ────────────────────────────────────────────

    private fun startWifiMonitor() {
        wifiMonitor = WifiMonitor(this, emailSender)
        wifiMonitor?.startMonitoring()
    }

    // ─── Screen Monitor ──────────────────────────────────────────

    private fun startScreenMonitor() {
        if (!prefs.monitorScreen) return
        screenReceiver = ScreenReceiver()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    private fun unregisterScreenReceiver() {
        try {
            screenReceiver?.let { unregisterReceiver(it) }
        } catch (e: Exception) { /* not registered */ }
    }

    // ─── Daily Summary ───────────────────────────────────────────

    private fun startDailySummary() {
        if (!prefs.monitorDailySummary) return
        dailySummary = DailySummary(this, emailSender)
        dailySummary?.scheduleDailySummary()
    }

    // ─── Notification ────────────────────────────────────────────

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, MonitorApp.CHANNEL_ID)
            .setContentTitle("")
            .setContentText("")
            .setSmallIcon(R.drawable.ic_monitor)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
    }
}
