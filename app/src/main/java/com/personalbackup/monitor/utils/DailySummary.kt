package com.personalbackup.monitor.utils

import android.content.Context
import android.util.Log
import androidx.work.*
import com.personalbackup.monitor.receivers.ScreenReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Sends a daily summary email at 11 PM with all activity stats.
 * Uses WorkManager for reliable scheduling.
 */
class DailySummary(
    private val context: Context,
    private val emailSender: EmailSender
) {
    companion object {
        private const val TAG = "DailySummary"
        private const val WORK_NAME = "daily_summary"
    }

    fun scheduleDailySummary() {
        // Calculate delay until 11 PM today (or tomorrow if past 11 PM)
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        if (now.after(target)) {
            target.add(Calendar.DAY_OF_MONTH, 1)
        }

        val delayMs = target.timeInMillis - now.timeInMillis

        val request = PeriodicWorkRequestBuilder<DailySummaryWorker>(
            24, TimeUnit.HOURS
        )
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.REPLACE,
            request
        )

        Log.d(TAG, "Daily summary scheduled, first run in ${delayMs / 1000 / 60} minutes")
    }

    fun cancelDailySummary() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

class DailySummaryWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        val prefs = PrefsManager(applicationContext)
        if (!prefs.monitorDailySummary || !prefs.isEmailConfigured()) return Result.success()

        val emailSender = EmailSender(applicationContext)
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val batteryMonitor = BatteryMonitor(applicationContext, emailSender)

        // Collect screen events
        val screenEvents: List<String>
        synchronized(ScreenReceiver.screenEvents) {
            screenEvents = ScreenReceiver.screenEvents.toList()
            ScreenReceiver.screenEvents.clear()
        }

        val unlockCount = screenEvents.count { it.contains("Unlocked") }
        val screenOnCount = screenEvents.count { it.contains("Screen ON") }

        val body = buildString {
            appendLine("📊 Daily Summary — $dateStr")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine()
            appendLine(batteryMonitor.getBatteryInfo())
            appendLine()
            appendLine("📱 Screen Activity:")
            appendLine("   Screen turned on: $screenOnCount times")
            appendLine("   Phone unlocked: $unlockCount times")
            appendLine()
            if (screenEvents.isNotEmpty()) {
                appendLine("Recent screen events:")
                screenEvents.takeLast(10).forEach { appendLine("   $it") }
            }
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        CoroutineScope(Dispatchers.IO).launch {
            emailSender.sendTextEmail("📊 Daily Summary — $dateStr", body)
        }

        return Result.success()
    }
}
