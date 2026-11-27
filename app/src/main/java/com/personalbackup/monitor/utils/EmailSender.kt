package com.personalbackup.monitor.utils

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties
import javax.activation.DataHandler
import javax.activation.FileDataSource
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

/**
 * Sends emails via SMTP (Gmail App Password recommended).
 * Runs on IO dispatcher — call from a coroutine.
 */
class EmailSender(private val context: Context) {

    companion object {
        private const val TAG = "EmailSender"
        const val MAX_ATTACHMENT_BYTES = 20L * 1024 * 1024
    }

    private val prefs = PrefsManager(context)
    private val queue = EmailQueue(context)

    /**
     * Send a plain-text email (call log, SMS alerts).
     */
    suspend fun sendTextEmail(subject: String, body: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val session = buildSession()
                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(prefs.senderEmail))
                    setRecipients(Message.RecipientType.TO, InternetAddress.parse(prefs.recipientEmail))
                    this.subject = subject
                    setText(body)
                }
                Transport.send(message)
                Log.d(TAG, "Text email sent: $subject")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send text email, queuing for retry", e)
                queue.enqueue(subject, body)
                false
            }
        }

    /**
     * Send an email with a file attachment (photos/videos).
     * Skips files over MAX_ATTACHMENT_BYTES and notes it in the body.
     */
    suspend fun sendEmailWithAttachment(
        subject: String,
        body: String,
        filePath: String,
        mimeType: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)
            if (!file.exists()) {
                Log.w(TAG, "Attachment file not found: $filePath")
                return@withContext sendTextEmail(subject, "$body\n\n[File not found: $filePath]")
            }
            if (file.length() > MAX_ATTACHMENT_BYTES) {
                Log.w(TAG, "File too large for email: ${file.length()} bytes")
                return@withContext sendTextEmail(
                    subject,
                    "$body\n\n[File too large to attach: ${file.name} (${file.length() / 1024 / 1024} MB)]"
                )
            }

            val session = buildSession()
            val message = MimeMessage(session).apply {
                setFrom(InternetAddress(prefs.senderEmail))
                setRecipients(Message.RecipientType.TO, InternetAddress.parse(prefs.recipientEmail))
                this.subject = subject
            }

            val multipart: Multipart = MimeMultipart().apply {
                // Text part
                addBodyPart(MimeBodyPart().apply { setText(body) })
                // Attachment part
                addBodyPart(MimeBodyPart().apply {
                    dataHandler = DataHandler(FileDataSource(file))
                    fileName = file.name
                })
            }
            message.setContent(multipart)
            Transport.send(message)
            Log.d(TAG, "Email with attachment sent: $subject")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send email with attachment, queuing for retry", e)
            queue.enqueue(subject, body, filePath, mimeType)
            false
        }
    }

    /**
     * Quick connectivity test — tries to send a test email.
     */
    suspend fun sendTestEmail(): Boolean {
        return sendTextEmail(
            "Personal Backup Monitor — Test",
            "If you received this, your email settings are configured correctly.\n\n" +
                    "Sent from Personal Backup Monitor app."
        )
    }

    private fun buildSession(): Session {
        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.host", prefs.smtpHost)
            put("mail.smtp.port", prefs.smtpPort)
            put("mail.smtp.ssl.trust", prefs.smtpHost)
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "15000")
            put("mail.smtp.writetimeout", "15000")
        }

        return Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication {
                return PasswordAuthentication(prefs.senderEmail, prefs.senderPassword)
            }
        })
    }
}
