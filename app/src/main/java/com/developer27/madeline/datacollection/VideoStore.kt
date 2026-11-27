package com.developer27.madeline.datacollection

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.IOException

/**
 * Creates the video files for data collection in [RecordingFiles.RELATIVE_DIRECTORY].
 *
 * Files go through MediaStore, so they are visible to the gallery, to file managers and over
 * USB, need no storage permission, and stay on the phone when Madeline is updated or removed.
 */
class VideoStore(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    /** A video that is still being written. It stays hidden from other apps until published. */
    class PendingVideo(
        val displayName: String,
        val uri: Uri,
        val descriptor: ParcelFileDescriptor
    )

    @Throws(IOException::class)
    fun create(): PendingVideo {
        val displayName = RecordingFiles.newFileName()
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, RecordingFiles.MIME_TYPE)
            put(MediaStore.Video.Media.RELATIVE_PATH, RecordingFiles.RELATIVE_DIRECTORY)
            put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Cannot create a video in ${RecordingFiles.RELATIVE_DIRECTORY}.")
        val descriptor = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw IOException("Cannot open the new video file.", e)
        }
        if (descriptor == null) {
            resolver.delete(uri, null, null)
            throw IOException("Cannot open the new video file.")
        }
        return PendingVideo(displayName, uri, descriptor)
    }

    /** Finishes a recording and makes it visible to other apps. */
    fun publish(video: PendingVideo) {
        closeQuietly(video.descriptor)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.IS_PENDING, 0)
        }
        resolver.update(video.uri, values, null, null)
    }

    /** Removes a recording that failed or was cancelled. */
    fun discard(video: PendingVideo) {
        closeQuietly(video.descriptor)
        resolver.delete(video.uri, null, null)
    }

    private fun closeQuietly(descriptor: ParcelFileDescriptor) {
        try {
            descriptor.close()
        } catch (_: IOException) {
        }
    }
}
