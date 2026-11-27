package com.personalbackup.monitor.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class EmailQueue(private val context: Context) {

    companion object {
        private const val TAG = "EmailQueue"
        private const val QUEUE_DIR = "email_queue"
        private const val MAX_RETRIES = 10
    }

    private val queueDir = File(context.filesDir, QUEUE_DIR).apply { mkdirs() }
    private val processing = AtomicBoolean(false)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null

    fun enqueue(subject: String, body: String, filePath: String? = null, mimeType: String? = null) {
        try {
            val json = JSONObject().apply {
                put("subject", subject)
                put("body", body)
                put("timestamp", System.currentTimeMillis())
                put("retries", 0)
                if (filePath != null) put("filePath", filePath)
                if (mimeType != null) put("mimeType", mimeType)
            }
            val file = File(queueDir, "email_${System.currentTimeMillis()}_${(0..9999).random()}.json")
            file.writeText(json.toString())
            Log.d(TAG, "Queued email: $subject (${queueDir.listFiles()?.size ?: 0} in queue)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to queue email", e)
        }
    }

    fun processQueue() {
        if (processing.getAndSet(true)) return
        scope.launch {
            try {
                val files = queueDir.listFiles()?.sortedBy { it.name } ?: return@launch
                if (files.isEmpty()) return@launch

                if (!isOnline()) {
                    Log.d(TAG, "${files.size} emails queued, waiting for internet")
                    return@launch
                }

                val emailSender = EmailSender(context)
                for (file in files) {
                    try {
                        val json = JSONObject(file.readText())
                        val subject = json.getString("subject")
                        val body = json.getString("body")
                        val filePath = json.optString("filePath", null)
                        val mimeType = json.optString("mimeType", null)
                        val retries = json.getInt("retries")

                        if (retries >= MAX_RETRIES) {
                            Log.w(TAG, "Dropping email after $MAX_RETRIES retries: $subject")
                            file.delete()
                            continue
                        }

                        val success = if (filePath != null && mimeType != null) {
                            emailSender.sendEmailWithAttachment(subject, body, filePath, mimeType)
                        } else {
                            emailSender.sendTextEmail(subject, body)
                        }

                        if (success) {
                            file.delete()
                            Log.d(TAG, "Sent queued email: $subject")
                        } else {
                            json.put("retries", retries + 1)
                            file.writeText(json.toString())
                            Log.d(TAG, "Retry failed for: $subject (attempt ${retries + 1})")
                            break
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing queued email", e)
                    }
                }
            } finally {
                processing.set(false)
            }
        }
    }

    fun startNetworkListener() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Log.d(TAG, "Network available — processing email queue")
                processQueue()
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, connectivityCallback!!)
    }

    fun stopNetworkListener() {
        connectivityCallback?.let {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            try { cm.unregisterNetworkCallback(it) } catch (_: Exception) {}
        }
        connectivityCallback = null
    }

    fun queueSize(): Int = queueDir.listFiles()?.size ?: 0

    private fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cap = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
