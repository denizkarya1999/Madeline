package com.developer27.madeline.datacollection

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.developer27.madeline.inference.Trajectory
import java.io.IOException

/**
 * Saves the trajectories collected for the Gesture Recognition Model (see [TrajectoryFiles]).
 *
 * Like the videos, the files go through MediaStore: they are visible to the gallery, to file
 * managers and over USB, need no storage permission, and stay on the phone when Madeline is
 * updated or removed.
 */
class TrajectoryStore(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    /**
     * Saves [image] and the points of [trajectory] under the gesture [label] and returns the
     * name of the image file. The image is what training needs, so failing to save it is an
     * error; the points are extra, and failing to save them is only logged.
     */
    @Throws(IOException::class)
    fun save(label: String, image: Bitmap, trajectory: Trajectory): String {
        val folder = TrajectoryFiles.cleanLabel(label)
        val baseName = TrajectoryFiles.newBaseName(folder)

        val imageName = "$baseName.png"
        write(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            imageName,
            TrajectoryFiles.IMAGE_MIME_TYPE,
            "${TrajectoryFiles.IMAGE_DIRECTORY}/$folder"
        ) { uri ->
            val saved = resolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (saved != true) throw IOException("Cannot write the trajectory image.")
        }

        try {
            write(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "$baseName.csv",
                TrajectoryFiles.POINTS_MIME_TYPE,
                "${TrajectoryFiles.POINTS_DIRECTORY}/$folder"
            ) { uri ->
                val stream = resolver.openOutputStream(uri) ?: throw IOException("Cannot write the trajectory points.")
                stream.use { it.write(TrajectoryFiles.csv(trajectory).toByteArray(Charsets.UTF_8)) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "The trajectory points were not saved", e)
        }
        return imageName
    }

    /** Creates a file, fills it with [fill], and only then makes it visible to other apps. */
    private fun write(collection: Uri, displayName: String, mimeType: String, directory: String, fill: (Uri) -> Unit) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, directory)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Cannot create $displayName in $directory.")
        try {
            fill(uri)
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, published, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw if (e is IOException) e else IOException("Cannot save $displayName.", e)
        }
    }

    private companion object {
        const val TAG = "TrajectoryStore"
    }
}
