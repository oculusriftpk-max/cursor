package com.personalbackup.monitor.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tracks GPS location periodically and emails it.
 */
class LocationTracker(
    private val context: Context,
    private val emailSender: EmailSender
) {
    companion object {
        private const val TAG = "LocationTracker"
        private const val DEFAULT_INTERVAL_MS = 15 * 60 * 1000L // 15 minutes
        private const val MIN_DISTANCE_M = 50f // 50 meters minimum movement
    }

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.IO)
    private var lastSentLocation: Location? = null
    private var isTracking = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleNewLocation(location)
        }
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun startTracking() {
        if (isTracking) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "No location permission")
            return
        }

        try {
            // Try GPS first, fall back to network
            val provider = when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> {
                    Log.w(TAG, "No location provider available")
                    return
                }
            }

            locationManager.requestLocationUpdates(
                provider, DEFAULT_INTERVAL_MS, MIN_DISTANCE_M, locationListener, Looper.getMainLooper()
            )

            // Also try to get last known location immediately
            val lastKnown = locationManager.getLastKnownLocation(provider)
            if (lastKnown != null) {
                handleNewLocation(lastKnown)
            }

            isTracking = true
            Log.d(TAG, "Location tracking started with provider: $provider")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception starting location tracking", e)
        }
    }

    fun stopTracking() {
        if (!isTracking) return
        locationManager.removeUpdates(locationListener)
        isTracking = false
        Log.d(TAG, "Location tracking stopped")
    }

    fun getCurrentLocation(): Location? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return null

        return try {
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        } catch (e: SecurityException) {
            null
        }
    }

    private fun handleNewLocation(location: Location) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val mapsLink = "https://maps.google.com/?q=${location.latitude},${location.longitude}"

        val body = buildString {
            appendLine("📍 Location Update")
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Latitude: ${location.latitude}")
            appendLine("Longitude: ${location.longitude}")
            appendLine("Accuracy: ${location.accuracy}m")
            if (location.altitude != 0.0) appendLine("Altitude: ${location.altitude}m")
            if (location.speed > 0) appendLine("Speed: ${(location.speed * 3.6).toInt()} km/h")
            appendLine("Time: $dateStr")
            appendLine()
            appendLine("📌 View on Maps:")
            appendLine(mapsLink)
            appendLine()
            appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            appendLine("Sent by Personal Backup Monitor")
        }

        lastSentLocation = location

        scope.launch {
            emailSender.sendTextEmail(
                subject = "📍 Location — $dateStr",
                body = body
            )
        }
    }
}
