package com.personalbackup.monitor.utils

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log

data class MediaEntry(
    val id: Long,
    val displayName: String,
    val filePath: String,
    val mimeType: String,
    val dateAdded: Long,
    val isVideo: Boolean
)

/**
 * Watches MediaStore for new photos and videos.
 * Registers ContentObservers on IMAGES and VIDEO URIs.
 */
class MediaObserver(
    private val context: Context,
    private val onNewMedia: (MediaEntry) -> Unit
) {

    companion object {
        private const val TAG = "MediaObserver"
    }

    private val prefs = PrefsManager(context)
    private val handler = Handler(Looper.getMainLooper())

    private val imageObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            checkNewMedia(isVideo = false)
        }
    }

    private val videoObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            checkNewMedia(isVideo = true)
        }
    }

    fun startObserving() {
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            imageObserver
        )
        context.contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            videoObserver
        )
        Log.d(TAG, "Media observers registered")
    }

    fun stopObserving() {
        context.contentResolver.unregisterContentObserver(imageObserver)
        context.contentResolver.unregisterContentObserver(videoObserver)
        Log.d(TAG, "Media observers unregistered")
    }

    private fun checkNewMedia(isVideo: Boolean) {
        try {
            val uri = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val lastId = prefs.lastMediaId

            val cursor = context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATA,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.DATE_ADDED
                ),
                "${MediaStore.MediaColumns._ID} > ?",
                arrayOf(lastId.toString()),
                "${MediaStore.MediaColumns._ID} ASC"
            )

            cursor?.use {
                while (it.moveToNext()) {
                    val id = it.getLong(0)
                    val name = it.getString(1) ?: "unknown"
                    val path = it.getString(2) ?: ""
                    val mime = it.getString(3) ?: "application/octet-stream"
                    val dateAdded = it.getLong(4)

                    val entry = MediaEntry(id, name, path, mime, dateAdded, isVideo)
                    onNewMedia(entry)

                    if (id > prefs.lastMediaId) {
                        prefs.lastMediaId = id
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to read media", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking new media", e)
        }
    }
}
