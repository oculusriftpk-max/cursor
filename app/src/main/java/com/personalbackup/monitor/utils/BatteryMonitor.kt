package com.personalbackup.monitor.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Monitors battery level and sends alerts for:
 * - Low battery (15%, 5%)
 * - Full charge (100%)
 * - Power connected/disconnected
 */
class BatteryMonitor(
    private val context: Context,
    private val emailSender: EmailSender
) {
    companion object {
        private const val TAG = "BatteryMonitor"
    }

    private val scope = CoroutineScope(Dispatchers.IO)
    private var isRegistered = false
    private var lastAlertLevel = -1
    private var lastChargingState = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> handleBatteryChanged(intent)
                Intent.ACTION_POWER_CONNECTED -> sendPowerAlert(true)
                Intent.ACTION_POWER_DISCONNECTED -> sendPowerAlert(false)
                Intent.ACTION_SHUTDOWN -> sendShutdownAlert()
            }
        }
    }

    fun startMonitoring() {
        if (isRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SHUTDOWN)
        }
        context.registerReceiver(batteryReceiver, filter)
        isRegistered = true
        Log.d(TAG, "Battery monitoring started")
    }

    fun stopMonitoring() {
        if (!isRegistered) return
        try {
            context.unregisterReceiver(batteryReceiver)
        } catch (e: Exception) { /* already unregistered */ }
        isRegistered = false
    }

    fun getBatteryInfo(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        return "Battery: $level%${if (charging) " (charging)" else ""}"
    }

    private fun handleBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = (level * 100) / scale

        // Alert at specific thresholds
        when {
            pct <= 5 && lastAlertLevel != 5 -> {
                lastAlertLevel = 5
                sendBatteryAlert(pct, "⚠️ CRITICAL — Phone may die any moment!")
            }
            pct <= 15 && pct > 5 && lastAlertLevel != 15 -> {
                lastAlertLevel = 15
                sendBatteryAlert(pct, "🔋 Low battery — consider charging soon")
            }
            pct == 100 && lastAlertLevel != 100 -> {
                lastAlertLevel = 100
                sendBatteryAlert(pct, "✅ Fully charged")
            }
            pct > 15 && pct < 100 -> {
                lastAlertLevel = -1 // Reset so alerts fire again
            }
        }
    }

    private fun sendBatteryAlert(level: Int, message: String) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val body = buildString {
            appendLine("🔋 Battery Alert")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Level: $level%")
            appendLine("Status: $message")
            appendLine("Time: $dateStr")
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        scope.launch {
            emailSender.sendTextEmail("🔋 Battery $level% — $message", body)
        }
    }

    private fun sendPowerAlert(connected: Boolean) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val status = if (connected) "🔌 Charger Connected" else "🔌 Charger Disconnected"

        val body = buildString {
            appendLine(status)
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Time: $dateStr")
            appendLine(getBatteryInfo())
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        scope.launch {
            emailSender.sendTextEmail("$status — $dateStr", body)
        }
    }

    private fun sendShutdownAlert() {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val body = buildString {
            appendLine("⚠️ PHONE SHUTTING DOWN")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Time: $dateStr")
            appendLine(getBatteryInfo())
            appendLine()
            appendLine("The phone is powering off. Monitoring will resume after reboot.")
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        // Send synchronously since phone is shutting down
        scope.launch {
            emailSender.sendTextEmail("⚠️ Phone Shutting Down — $dateStr", body)
        }
    }
}
