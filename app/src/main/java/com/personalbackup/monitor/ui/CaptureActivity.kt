package com.personalbackup.monitor.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.personalbackup.monitor.utils.EmailSender
import com.personalbackup.monitor.utils.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Opens the camera, takes a photo, and immediately emails it.
 * Launched from the main UI's "Capture & Send" button.
 */
class CaptureActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_IMAGE_CAPTURE = 2001
    }

    private var photoFile: File? = null
    private var photoUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 100)
            return
        }

        launchCamera()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            Toast.makeText(this, "Camera permission required", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun launchCamera() {
        val takePictureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (takePictureIntent.resolveActivity(packageManager) == null) {
            // No camera app — try without checking
        }

        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?: filesDir
            photoFile = File.createTempFile("CAPTURE_${timestamp}_", ".jpg", storageDir)

            photoUri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                photoFile!!
            )

            takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
            startActivityForResult(takePictureIntent, REQUEST_IMAGE_CAPTURE)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open camera: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_IMAGE_CAPTURE && resultCode == RESULT_OK) {
            val file = photoFile
            if (file != null && file.exists() && file.length() > 0) {
                sendPhotoEmail(file)
            } else {
                Toast.makeText(this, "Photo not saved", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Capture cancelled", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private fun sendPhotoEmail(file: File) {
        val prefs = PrefsManager(this)
        if (!prefs.isEmailConfigured()) {
            Toast.makeText(this, "Email not configured", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "📸 Sending photo...", Toast.LENGTH_SHORT).show()

        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val emailSender = EmailSender(this)

        CoroutineScope(Dispatchers.IO).launch {
            val success = emailSender.sendEmailWithAttachment(
                subject = "📸 Manual Capture — $dateStr",
                body = "📸 Photo captured manually via Personal Backup Monitor\n\nTime: $dateStr\nFile: ${file.name}\nSize: ${file.length() / 1024} KB",
                filePath = file.absolutePath,
                mimeType = "image/jpeg"
            )

            CoroutineScope(Dispatchers.Main).launch {
                if (success) {
                    Toast.makeText(this@CaptureActivity, "✅ Photo sent!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@CaptureActivity, "❌ Failed to send", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
