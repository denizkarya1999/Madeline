package com.developer27.madeline

import android.content.Context
import java.io.File

/**
 * Up to version 1.4 air writing was read by the handwriting model of Google's ML Kit. That
 * library downloaded its model into the app's own storage, about 25 MB, and kept a few small
 * files about the download beside it. The library is no longer in the app, and an update from
 * 1.3 or 1.4 would leave all of that behind. This removes it.
 *
 * Only what that library wrote is touched: the triggers, the options and everything in
 * shared storage stay as they are.
 */
internal object FormerHandwritingModel {
    /** The downloaded model and the download's own files, under the app's files folder. */
    val FOLDERS = listOf("mlkit_digital_ink_recognition", "mdd_pds_config")

    /** The library's settings: this one, and every one whose name begins with [SETTINGS_PREFIX]. */
    const val SETTINGS = "com.google.mlkit.internal"
    const val SETTINGS_PREFIX = "gms_icing_mdd_"

    /** Where the library kept the figures it sent to Google. */
    const val DATABASE = "com.google.android.datatransport.events"

    /** The work queue of the library's downloader, under the folder that is not backed up. */
    const val WORK_QUEUE_PREFIX = "androidx.work.workdb"

    /** Removes the files on a thread of its own, so the app opens no later for it. */
    fun removeInBackground(context: Context) {
        val app = context.applicationContext
        Thread({ remove(app) }, "MadelineFormerModel").start()
    }

    /** Removes the files now. Does nothing when they are not there. */
    fun remove(context: Context) {
        try {
            for (folder in FOLDERS) File(context.filesDir, folder).deleteRecursively()
            File(context.dataDir, "shared_prefs").listFiles().orEmpty()
                .map { it.name.removeSuffix(".xml") }
                .filter { it == SETTINGS || it.startsWith(SETTINGS_PREFIX) }
                .forEach { context.deleteSharedPreferences(it) }
            context.deleteDatabase(DATABASE)
            context.noBackupFilesDir.listFiles().orEmpty()
                .filter { it.name.startsWith(WORK_QUEUE_PREFIX) }
                .forEach { it.delete() }
        } catch (_: Exception) {
            // Whatever could not be removed takes space and does no harm. The next start tries again.
        }
    }
}
