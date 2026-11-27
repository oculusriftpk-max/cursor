package com.personalbackup.monitor.utils

import android.content.Context
import android.provider.CallLog
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CallEntry(
    val number: String,
    val contactName: String?,
    val type: String,
    val date: Long,
    val duration: Long
) {
    fun toReadableString(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(date))
        val mins = duration / 60
        val secs = duration % 60
        val caller = if (contactName != null) "$contactName ($number)" else number
        return "[$type] $caller — $dateStr — ${mins}m ${secs}s"
    }
}

class CallLogReader(private val context: Context) {

    companion object {
        private const val TAG = "CallLogReader"
    }

    fun getNewCalls(sinceTimestamp: Long): List<CallEntry> {
        val calls = mutableListOf<CallEntry>()
        try {
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
                ),
                "${CallLog.Calls.DATE} > ?",
                arrayOf(sinceTimestamp.toString()),
                "${CallLog.Calls.DATE} ASC"
            )

            cursor?.use {
                while (it.moveToNext()) {
                    val number = it.getString(0) ?: "Unknown"
                    val typeInt = it.getInt(1)
                    val date = it.getLong(2)
                    val duration = it.getLong(3)

                    val type = when (typeInt) {
                        CallLog.Calls.INCOMING_TYPE -> "Incoming"
                        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                        CallLog.Calls.MISSED_TYPE -> "Missed"
                        CallLog.Calls.REJECTED_TYPE -> "Rejected"
                        CallLog.Calls.BLOCKED_TYPE -> "Blocked"
                        else -> "Other"
                    }

                    val contactName = ContactResolver.getContactName(context, number)
                    calls.add(CallEntry(number, contactName, type, date, duration))
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to read call log", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading call log", e)
        }
        return calls
    }
}
