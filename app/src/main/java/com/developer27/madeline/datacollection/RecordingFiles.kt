package com.developer27.madeline.datacollection

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where data collection recordings are stored and how they are named. */
object RecordingFiles {
    /**
     * Folder on shared storage, relative to its root. On the phone this is
     * /sdcard/Movies/Madeline/Data Collection/Finger-Recognition. It holds the videos for the
     * YOLO26-based Finger Recognition Model; other kinds of data get their own sibling folder.
     */
    const val RELATIVE_DIRECTORY = "Movies/Madeline/Data Collection/Finger-Recognition"

    /** The last part of [RELATIVE_DIRECTORY], short enough for on-screen messages. */
    val FOLDER_NAME: String = RELATIVE_DIRECTORY.substringAfterLast('/')

    const val MIME_TYPE = "video/mp4"

    private const val TIMESTAMP_PATTERN = "yyyyMMdd_HHmmss_SSS"

    /** For example `Madeline_20261127_143015_042.mp4`: unique down to the millisecond. */
    fun newFileName(now: Date = Date()): String {
        val timestamp = SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).format(now)
        return "Madeline_$timestamp.mp4"
    }
}
