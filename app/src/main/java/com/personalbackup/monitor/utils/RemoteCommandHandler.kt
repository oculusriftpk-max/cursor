package com.personalbackup.monitor.utils

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles remote SMS commands:
 *   #LOCATE — replies with current GPS location
 *   #RING   — rings the phone at max volume for 30 seconds
 *   #INFO   — replies with battery, network, location summary
 *   #SILENT — silences the phone
 */
class RemoteCommandHandler(
    private val context: Context,
    private val emailSender: EmailSender,
    private val locationTracker: LocationTracker?,
    private val batteryMonitor: BatteryMonitor?
) {
    companion object {
        private const val TAG = "RemoteCmd"
        const val CMD_LOCATE = "#LOCATE"
        const val CMD_RING = "#RING"
        const val CMD_INFO = "#INFO"
        const val CMD_SILENT = "#SILENT"

        fun isCommand(message: String): Boolean {
            val upper = message.trim().uppercase()
            return upper == CMD_LOCATE || upper == CMD_RING ||
                   upper == CMD_INFO || upper == CMD_SILENT
        }
    }

    private val scope = CoroutineScope(Dispatchers.IO)
    private var mediaPlayer: MediaPlayer? = null

    fun handleCommand(command: String, senderNumber: String) {
        val cmd = command.trim().uppercase()
        Log.d(TAG, "Processing remote command: $cmd from $senderNumber")

        when (cmd) {
            CMD_LOCATE -> handleLocate()
            CMD_RING -> handleRing()
            CMD_INFO -> handleInfo()
            CMD_SILENT -> handleSilent()
        }
    }

    private fun handleLocate() {
        val location = locationTracker?.getCurrentLocation()
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        val body = if (location != null) {
            val mapsLink = "https://maps.google.com/?q=${location.latitude},${location.longitude}"
            buildString {
                appendLine("📍 Remote Locate Response")
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Latitude: ${location.latitude}")
                appendLine("Longitude: ${location.longitude}")
                appendLine("Accuracy: ${location.accuracy}m")
                appendLine("Time: $dateStr")
                appendLine()
                appendLine("📌 $mapsLink")
                appendLine()
                appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                appendLine("Sent by Personal Backup Monitor (Remote Command)")
            }
        } else {
            "📍 Remote Locate: Could not get location. GPS may be off.\nTime: $dateStr"
        }

        scope.launch {
            emailSender.sendTextEmail("📍 Remote Locate — $dateStr", body)
        }
    }

    private fun handleRing() {
        scope.launch {
            try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val originalVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)

                // Set to max volume
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)

                // Also vibrate
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }

                val pattern = longArrayOf(0, 1000, 500, 1000, 500, 1000)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, 0)
                }

                // Play alarm ringtone
                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

                mediaPlayer = MediaPlayer().apply {
                    setDataSource(context, alarmUri)
                    setAudioStreamType(AudioManager.STREAM_ALARM)
                    isLooping = true
                    prepare()
                    start()
                }

                // Ring for 30 seconds
                delay(30_000)

                // Stop
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null
                vibrator.cancel()
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, originalVolume, 0)

                emailSender.sendTextEmail(
                    "🔔 Remote Ring — Phone rang for 30 seconds",
                    "🔔 Remote Ring command executed.\nPhone rang at max volume for 30 seconds."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error executing ring command", e)
            }
        }
    }

    private fun handleInfo() {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val batteryInfo = batteryMonitor?.getBatteryInfo() ?: "Battery: Unknown"
        val location = locationTracker?.getCurrentLocation()

        val body = buildString {
            appendLine("ℹ️ Remote Info Response")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Time: $dateStr")
            appendLine(batteryInfo)
            appendLine()
            if (location != null) {
                appendLine("📍 Location:")
                appendLine("   Lat: ${location.latitude}")
                appendLine("   Lng: ${location.longitude}")
                appendLine("   📌 https://maps.google.com/?q=${location.latitude},${location.longitude}")
            } else {
                appendLine("📍 Location: Unavailable (GPS off)")
            }
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor (Remote Command)")
        }

        scope.launch {
            emailSender.sendTextEmail("ℹ️ Remote Info — $dateStr", body)
        }
    }

    private fun handleSilent() {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT

            scope.launch {
                emailSender.sendTextEmail(
                    "🔇 Remote Silent — Phone silenced",
                    "🔇 Phone set to silent mode via remote command."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error executing silent command", e)
        }
    }
}
