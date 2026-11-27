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
 * Logs screen on/off and user-present (unlock) events.
 * Batches them and emails a summary periodically to avoid spam.
 */
class ScreenReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ScreenReceiver"
        // Collect events in memory, flush via DailySummary or every N events
        val screenEvents = mutableListOf<String>()
        private const val FLUSH_THRESHOLD = 20
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = PrefsManager(context)
        if (!prefs.monitorScreen || !prefs.isEmailConfigured()) return

        val dateStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        val event = when (intent.action) {
            Intent.ACTION_SCREEN_ON -> "🔓 Screen ON — $dateStr"
            Intent.ACTION_SCREEN_OFF -> "🔒 Screen OFF — $dateStr"
            Intent.ACTION_USER_PRESENT -> "👤 Unlocked — $dateStr"
            else -> return
        }

        synchronized(screenEvents) {
            screenEvents.add(event)

            if (screenEvents.size >= FLUSH_THRESHOLD) {
                val batch = screenEvents.toList()
                screenEvents.clear()
                flushEvents(context, batch)
            }
        }
    }

    private fun flushEvents(context: Context, events: List<String>) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val body = buildString {
            appendLine("🔓 Screen Activity Log (${ events.size } events)")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            events.forEach { appendLine(it) }
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        CoroutineScope(Dispatchers.IO).launch {
            EmailSender(context).sendTextEmail(
                "🔓 Screen Activity — ${events.size} events — $dateStr",
                body
            )
        }
    }
}
