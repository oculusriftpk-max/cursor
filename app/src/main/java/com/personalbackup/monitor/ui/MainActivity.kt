package com.personalbackup.monitor.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.personalbackup.monitor.R
import com.personalbackup.monitor.services.AppNotificationListener
import com.personalbackup.monitor.services.MonitorService
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PERMISSION_REQUEST_CODE = 1001
    }

    private lateinit var prefs: PrefsManager
    private lateinit var emailSender: EmailSender

    // Views
    private lateinit var etSenderEmail: EditText
    private lateinit var etSenderPassword: EditText
    private lateinit var etRecipientEmail: EditText
    private lateinit var etSmtpHost: EditText
    private lateinit var etSmtpPort: EditText
    private lateinit var switchCalls: Switch
    private lateinit var switchSms: Switch
    private lateinit var switchMedia: Switch
    private lateinit var switchApps: Switch
    private lateinit var btnNotifAccess: Button
    private lateinit var btnSave: Button
    private lateinit var btnTestEmail: Button
    private lateinit var btnStartStop: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvPermissions: TextView
    private lateinit var tvNotifStatus: TextView
    private lateinit var tvMonitoredApps: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        emailSender = EmailSender(this)

        bindViews()
        loadSettings()
        updateStatusUi()
        requestPermissions()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        updateNotificationAccessStatus()
    }

    private fun bindViews() {
        etSenderEmail = findViewById(R.id.etSenderEmail)
        etSenderPassword = findViewById(R.id.etSenderPassword)
        etRecipientEmail = findViewById(R.id.etRecipientEmail)
        etSmtpHost = findViewById(R.id.etSmtpHost)
        etSmtpPort = findViewById(R.id.etSmtpPort)
        switchCalls = findViewById(R.id.switchCalls)
        switchSms = findViewById(R.id.switchSms)
        switchMedia = findViewById(R.id.switchMedia)
        switchApps = findViewById(R.id.switchApps)
        btnNotifAccess = findViewById(R.id.btnNotifAccess)
        btnSave = findViewById(R.id.btnSave)
        btnTestEmail = findViewById(R.id.btnTestEmail)
        btnStartStop = findViewById(R.id.btnStartStop)
        tvStatus = findViewById(R.id.tvStatus)
        tvPermissions = findViewById(R.id.tvPermissions)
        tvNotifStatus = findViewById(R.id.tvNotifStatus)
        tvMonitoredApps = findViewById(R.id.tvMonitoredApps)

        btnSave.setOnClickListener { saveSettings() }
        btnTestEmail.setOnClickListener { testEmail() }
        btnStartStop.setOnClickListener { toggleService() }
        btnNotifAccess.setOnClickListener { openNotificationAccessSettings() }

        // Show list of monitored apps
        val appList = AppNotificationListener.MONITORED_APPS.values
            .distinct().sorted().joinToString(", ")
        tvMonitoredApps.text = "Monitored apps: $appList"
    }

    private fun loadSettings() {
        etSenderEmail.setText(prefs.senderEmail)
        etSenderPassword.setText(prefs.senderPassword)
        etRecipientEmail.setText(prefs.recipientEmail)
        etSmtpHost.setText(prefs.smtpHost)
        etSmtpPort.setText(prefs.smtpPort)
        switchCalls.isChecked = prefs.monitorCalls
        switchSms.isChecked = prefs.monitorSms
        switchMedia.isChecked = prefs.monitorMedia
        switchApps.isChecked = prefs.monitorApps
    }

    private fun saveSettings() {
        prefs.senderEmail = etSenderEmail.text.toString().trim()
        prefs.senderPassword = etSenderPassword.text.toString().trim()
        prefs.recipientEmail = etRecipientEmail.text.toString().trim()
        prefs.smtpHost = etSmtpHost.text.toString().trim()
        prefs.smtpPort = etSmtpPort.text.toString().trim()
        prefs.monitorCalls = switchCalls.isChecked
        prefs.monitorSms = switchSms.isChecked
        prefs.monitorMedia = switchMedia.isChecked
        prefs.monitorApps = switchApps.isChecked

        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()

        // If service is running, restart it to pick up changes
        if (prefs.serviceRunning) {
            MonitorService.stop(this)
            MonitorService.start(this)
        }
    }

    private fun testEmail() {
        saveSettings()
        if (!prefs.isEmailConfigured()) {
            Toast.makeText(this, "Please fill in all email fields first", Toast.LENGTH_LONG).show()
            return
        }

        btnTestEmail.isEnabled = false
        btnTestEmail.text = "Sending..."

        CoroutineScope(Dispatchers.Main).launch {
            val success = emailSender.sendTestEmail()
            btnTestEmail.isEnabled = true
            btnTestEmail.text = "Send Test Email"

            if (success) {
                Toast.makeText(this@MainActivity, "✅ Test email sent! Check your inbox.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this@MainActivity, "❌ Failed to send. Check email/password.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun toggleService() {
        if (prefs.serviceRunning) {
            MonitorService.stop(this)
            prefs.serviceRunning = false
            Toast.makeText(this, "Monitoring stopped", Toast.LENGTH_SHORT).show()
        } else {
            if (!prefs.isEmailConfigured()) {
                Toast.makeText(this, "Configure email settings first", Toast.LENGTH_LONG).show()
                return
            }

            // Check notification access for app monitoring
            if (switchApps.isChecked && !isNotificationAccessGranted()) {
                AlertDialog.Builder(this)
                    .setTitle("Notification Access Required")
                    .setMessage(
                        "To monitor WhatsApp, Facebook, and other app messages, " +
                        "you need to grant Notification Access.\n\n" +
                        "Open settings now?"
                    )
                    .setPositiveButton("Open Settings") { _, _ ->
                        openNotificationAccessSettings()
                    }
                    .setNegativeButton("Skip (start without apps)") { _, _ ->
                        switchApps.isChecked = false
                        prefs.monitorApps = false
                        startService()
                    }
                    .show()
                return
            }

            saveSettings()
            startService()
        }
        updateStatusUi()
    }

    private fun startService() {
        MonitorService.start(this)
        prefs.serviceRunning = true
        Toast.makeText(this, "Monitoring started", Toast.LENGTH_SHORT).show()
        updateStatusUi()
    }

    private fun updateStatusUi() {
        if (prefs.serviceRunning) {
            tvStatus.text = "● Monitoring Active"
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.status_active))
            btnStartStop.text = "⏹ Stop Monitoring"
        } else {
            tvStatus.text = "○ Monitoring Stopped"
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.status_inactive))
            btnStartStop.text = "▶ Start Monitoring"
        }
    }

    // ─── Notification Access ─────────────────────────────────────

    private fun isNotificationAccessGranted(): Boolean {
        val cn = ComponentName(this, AppNotificationListener::class.java)
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        return flat.contains(cn.flattenToString())
    }

    private fun openNotificationAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: Exception) {
            // Fallback for some devices
            try {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            } catch (e2: Exception) {
                Toast.makeText(
                    this,
                    "Go to Settings → Apps → Special access → Notification access",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun updateNotificationAccessStatus() {
        val granted = isNotificationAccessGranted()
        if (granted) {
            tvNotifStatus.text = "✅ Notification Access: Granted"
            tvNotifStatus.setTextColor(ContextCompat.getColor(this, R.color.status_active))
            btnNotifAccess.text = "✅ Notification Access Granted"
        } else {
            tvNotifStatus.text = "❌ Notification Access: Not granted (required for app messages)"
            tvNotifStatus.setTextColor(ContextCompat.getColor(this, R.color.status_inactive))
            btnNotifAccess.text = "⚠️ Grant Notification Access"
        }
    }

    // ─── Permissions ─────────────────────────────────────────────

    private fun requestPermissions() {
        val needed = mutableListOf<String>()

        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_CALL_LOG)
        }
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_PHONE_STATE)
        }
        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECEIVE_SMS)
        }
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_SMS)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_MEDIA_IMAGES)
            }
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_MEDIA_VIDEO)
            }
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), PERMISSION_REQUEST_CODE)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updatePermissionStatus()
    }

    private fun updatePermissionStatus() {
        val statuses = mutableListOf<String>()

        val callOk = checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        statuses.add(if (callOk) "✅ Calls" else "❌ Calls")

        val smsOk = checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        statuses.add(if (smsOk) "✅ SMS" else "❌ SMS")

        val mediaOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        statuses.add(if (mediaOk) "✅ Media" else "❌ Media")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifOk = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            statuses.add(if (notifOk) "✅ Notif" else "❌ Notif")
        }

        tvPermissions.text = "Permissions: ${statuses.joinToString("  ")}"
    }
}
