package com.personalbackup.monitor.utils

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Monitors clipboard changes and emails copied text.
 * Note: Android 12+ limits background clipboard access,
 * but foreground service apps can still read it on change.
 */
class ClipboardMonitor(
    private val context: Context,
    private val emailSender: EmailSender
) {
    companion object {
        private const val TAG = "ClipboardMonitor"
    }

    private val scope = CoroutineScope(Dispatchers.IO)
    private var clipboardManager: ClipboardManager? = null
    private var lastClip = ""
    private var isMonitoring = false

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        handleClipChange()
    }

    fun startMonitoring() {
        if (isMonitoring) return
        Handler(Looper.getMainLooper()).post {
            clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboardManager?.addPrimaryClipChangedListener(clipListener)
            isMonitoring = true
            Log.d(TAG, "Clipboard monitoring started")
        }
    }

    fun stopMonitoring() {
        if (!isMonitoring) return
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        isMonitoring = false
        Log.d(TAG, "Clipboard monitoring stopped")
    }

    private fun handleClipChange() {
        try {
            val clip = clipboardManager?.primaryClip ?: return
            if (clip.itemCount == 0) return

            val text = clip.getItemAt(0)?.text?.toString() ?: return
            if (text.isBlank() || text == lastClip) return

            lastClip = text
            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

            val preview = if (text.length > 50) text.take(50) + "…" else text

            val body = buildString {
                appendLine("📋 Clipboard Copied")
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Time: $dateStr")
                appendLine("Length: ${text.length} characters")
                appendLine()
                appendLine("Content:")
                appendLine(text)
                appendLine()
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Sent by Personal Backup Monitor")
            }

            scope.launch {
                emailSender.sendTextEmail("📋 Copied: $preview — $dateStr", body)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading clipboard", e)
        }
    }
}
