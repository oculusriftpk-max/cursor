package com.personalbackup.monitor.utils

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log

object ContactResolver {

    private const val TAG = "ContactResolver"

    fun getContactName(context: Context, phoneNumber: String): String? {
        try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return cursor.getString(0)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error looking up contact", e)
        }
        return null
    }

    fun formatNumber(context: Context, number: String): String {
        val name = getContactName(context, number)
        return if (name != null) "$name ($number)" else number
    }
}
