package com.personalbackup.monitor.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WifiMonitor(
    private val context: Context,
    private val emailSender: EmailSender
) {

    companion object {
        private const val TAG = "WifiMonitor"
    }

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastSsid: String? = null
    private var wasConnected = false

    fun startMonitoring() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val ssid = getCurrentSsid()
                if (ssid != lastSsid || !wasConnected) {
                    lastSsid = ssid
                    wasConnected = true
                    sendWifiEmail("Connected", ssid ?: "Unknown network")
                }
            }

            override fun onLost(network: Network) {
                val oldSsid = lastSsid ?: "Unknown network"
                wasConnected = false
                lastSsid = null
                sendWifiEmail("Disconnected", oldSsid)
            }
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        cm.registerNetworkCallback(request, networkCallback!!)

        Log.d(TAG, "Wi-Fi monitoring started")
    }

    fun stopMonitoring() {
        networkCallback?.let {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            try { cm.unregisterNetworkCallback(it) } catch (_: Exception) {}
        }
        networkCallback = null
    }

    private fun getCurrentSsid(): String? {
        try {
            val wifiManager = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wifiManager.connectionInfo
            var ssid = info?.ssid
            if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid = ssid.substring(1, ssid.length - 1)
            }
            if (ssid == "<unknown ssid>") return null
            return ssid
        } catch (e: Exception) {
            Log.e(TAG, "Error getting SSID", e)
            return null
        }
    }

    private fun sendWifiEmail(action: String, networkName: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        val body = buildString {
            appendLine("Wi-Fi $action")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("Network: $networkName")
            appendLine("Action: $action")
            appendLine("Time: $timestamp")
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Android Security")
        }

        CoroutineScope(Dispatchers.IO).launch {
            emailSender.sendTextEmail(
                subject = "Wi-Fi $action: $networkName — $timestamp",
                body = body
            )
        }
    }
}
