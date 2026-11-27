package com.personalbackup.monitor.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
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
import com.personalbackup.monitor.receivers.MonitorDeviceAdminReceiver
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
        private const val DEVICE_ADMIN_REQUEST = 1002
    }

    private lateinit var prefs: PrefsManager
    private lateinit var emailSender: EmailSender

    // Email fields
    private lateinit var etSenderEmail: EditText
    private lateinit var etSenderPassword: EditText
    private lateinit var etRecipientEmail: EditText
    private lateinit var etSmtpHost: EditText
    private lateinit var etSmtpPort: EditText

    // Toggles
    private lateinit var switchCalls: Switch
    private lateinit var switchSms: Switch
    private lateinit var switchMedia: Switch
    private lateinit var switchClipboard: Switch
    private lateinit var switchApps: Switch
    private lateinit var switchLocation: Switch
    private lateinit var switchBattery: Switch
    private lateinit var switchSim: Switch
    private lateinit var switchAppInstalls: Switch
    private lateinit var switchScreen: Switch
    private lateinit var switchWrongPassword: Switch
    private lateinit var switchRemoteCmd: Switch
    private lateinit var switchDailySummary: Switch

    // Buttons
    private lateinit var btnNotifAccess: Button
    private lateinit var btnDeviceAdmin: Button
    private lateinit var btnCapture: Button
    private lateinit var btnSave: Button
    private lateinit var btnTestEmail: Button
    private lateinit var btnStartStop: Button

    // Status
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
        // Email
        etSenderEmail = findViewById(R.id.etSenderEmail)
        etSenderPassword = findViewById(R.id.etSenderPassword)
        etRecipientEmail = findViewById(R.id.etRecipientEmail)
        etSmtpHost = findViewById(R.id.etSmtpHost)
        etSmtpPort = findViewById(R.id.etSmtpPort)

        // Toggles
        switchCalls = findViewById(R.id.switchCalls)
        switchSms = findViewById(R.id.switchSms)
        switchMedia = findViewById(R.id.switchMedia)
        switchClipboard = findViewById(R.id.switchClipboard)
        switchApps = findViewById(R.id.switchApps)
        switchLocation = findViewById(R.id.switchLocation)
        switchBattery = findViewById(R.id.switchBattery)
        switchSim = findViewById(R.id.switchSim)
        switchAppInstalls = findViewById(R.id.switchAppInstalls)
        switchScreen = findViewById(R.id.switchScreen)
        switchWrongPassword = findViewById(R.id.switchWrongPassword)
        switchRemoteCmd = findViewById(R.id.switchRemoteCmd)
        switchDailySummary = findViewById(R.id.switchDailySummary)

        // Buttons
        btnNotifAccess = findViewById(R.id.btnNotifAccess)
        btnDeviceAdmin = findViewById(R.id.btnDeviceAdmin)
        btnCapture = findViewById(R.id.btnCapture)
        btnSave = findViewById(R.id.btnSave)
        btnTestEmail = findViewById(R.id.btnTestEmail)
        btnStartStop = findViewById(R.id.btnStartStop)

        // Status
        tvStatus = findViewById(R.id.tvStatus)
        tvPermissions = findViewById(R.id.tvPermissions)
        tvNotifStatus = findViewById(R.id.tvNotifStatus)
        tvMonitoredApps = findViewById(R.id.tvMonitoredApps)

        // Click listeners
        btnSave.setOnClickListener { saveSettings() }
        btnTestEmail.setOnClickListener { testEmail() }
        btnStartStop.setOnClickListener { toggleService() }
        btnNotifAccess.setOnClickListener { openNotificationAccessSettings() }
        btnDeviceAdmin.setOnClickListener { openDeviceAdminSettings() }
        btnCapture.setOnClickListener {
            startActivity(Intent(this, CaptureActivity::class.java))
        }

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
        switchClipboard.isChecked = prefs.monitorClipboard
        switchApps.isChecked = prefs.monitorApps
        switchLocation.isChecked = prefs.monitorLocation
        switchBattery.isChecked = prefs.monitorBattery
        switchSim.isChecked = prefs.monitorSim
        switchAppInstalls.isChecked = prefs.monitorAppInstalls
        switchScreen.isChecked = prefs.monitorScreen
        switchWrongPassword.isChecked = prefs.monitorWrongPassword
        switchRemoteCmd.isChecked = prefs.monitorRemoteCommands
        switchDailySummary.isChecked = prefs.monitorDailySummary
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
        prefs.monitorClipboard = switchClipboard.isChecked
        prefs.monitorApps = switchApps.isChecked
        prefs.monitorLocation = switchLocation.isChecked
        prefs.monitorBattery = switchBattery.isChecked
        prefs.monitorSim = switchSim.isChecked
        prefs.monitorAppInstalls = switchAppInstalls.isChecked
        prefs.monitorScreen = switchScreen.isChecked
        prefs.monitorWrongPassword = switchWrongPassword.isChecked
        prefs.monitorRemoteCommands = switchRemoteCmd.isChecked
        prefs.monitorDailySummary = switchDailySummary.isChecked

        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()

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
                Toast.makeText(this@MainActivity, "Test email sent! Check your inbox.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this@MainActivity, "Failed to send. Check email/password.", Toast.LENGTH_LONG).show()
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

    // ─── Device Admin ───────────────────────────────────────────

    private fun openDeviceAdminSettings() {
        val cn = ComponentName(this, MonitorDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, cn)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Required to detect wrong password attempts on your device.")
        }
        startActivityForResult(intent, DEVICE_ADMIN_REQUEST)
    }

    // ─── Notification Access ────────────────────────────────────

    private fun isNotificationAccessGranted(): Boolean {
        val cn = ComponentName(this, AppNotificationListener::class.java)
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        return flat.contains(cn.flattenToString())
    }

    private fun openNotificationAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: Exception) {
            try {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
            } catch (e2: Exception) {
                Toast.makeText(
                    this,
                    "Go to Settings > Apps > Special access > Notification access",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun updateNotificationAccessStatus() {
        val granted = isNotificationAccessGranted()
        if (granted) {
            tvNotifStatus.text = "Notification Access: Granted"
            tvNotifStatus.setTextColor(ContextCompat.getColor(this, R.color.status_active))
            btnNotifAccess.text = "Notification Access Granted"
        } else {
            tvNotifStatus.text = "Notification Access: Not granted (required for app messages)"
            tvNotifStatus.setTextColor(ContextCompat.getColor(this, R.color.status_inactive))
            btnNotifAccess.text = "Grant Notification Access"
        }
    }

    // ─── Permissions ────────────────────────────────────────────

    private fun requestPermissions() {
        val needed = mutableListOf<String>()

        needed.addIfNotGranted(Manifest.permission.READ_CALL_LOG)
        needed.addIfNotGranted(Manifest.permission.READ_PHONE_STATE)
        needed.addIfNotGranted(Manifest.permission.RECEIVE_SMS)
        needed.addIfNotGranted(Manifest.permission.READ_SMS)
        needed.addIfNotGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        needed.addIfNotGranted(Manifest.permission.CAMERA)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.addIfNotGranted(Manifest.permission.READ_MEDIA_IMAGES)
            needed.addIfNotGranted(Manifest.permission.READ_MEDIA_VIDEO)
            needed.addIfNotGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            needed.addIfNotGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), PERMISSION_REQUEST_CODE)
        }
    }

    private fun MutableList<String>.addIfNotGranted(permission: String) {
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            add(permission)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updatePermissionStatus()

        // After initial permissions, request background location separately (Android requires it)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    PERMISSION_REQUEST_CODE + 1
                )
            }
        }
    }

    private fun updatePermissionStatus() {
        val statuses = mutableListOf<String>()

        fun check(label: String, permission: String) {
            val ok = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            statuses.add(if (ok) "✓$label" else "✗$label")
        }

        check("Calls", Manifest.permission.READ_CALL_LOG)
        check("SMS", Manifest.permission.RECEIVE_SMS)
        check("Location", Manifest.permission.ACCESS_FINE_LOCATION)
        check("Camera", Manifest.permission.CAMERA)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            check("Media", Manifest.permission.READ_MEDIA_IMAGES)
            check("Notif", Manifest.permission.POST_NOTIFICATIONS)
        } else {
            check("Media", Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        tvPermissions.text = "Permissions: ${statuses.joinToString("  ")}"
    }
}
