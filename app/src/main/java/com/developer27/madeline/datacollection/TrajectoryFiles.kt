package com.developer27.madeline.datacollection

import com.developer27.madeline.inference.Trajectory
import com.developer27.madeline.inference.TrajectoryPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Where the data collected for the ResNet-50-based Gesture Recognition Model is stored and how
 * it is named.
 *
 * Every trajectory is saved twice: as the image the model takes, and as the list of tracked
 * points it was drawn from. Android keeps images and other files in different top folders, so
 * the two go to folders of the same name under Pictures and under Documents. Inside each there
 * is one folder for each gesture label, the layout image classification training expects.
 */
object TrajectoryFiles {
    /** On the phone: /sdcard/Pictures/Madeline/Data Collection/Gesture-Recognition/<label>. */
    const val IMAGE_DIRECTORY = "Pictures/Madeline/Data Collection/Gesture-Recognition"

    /** On the phone: /sdcard/Documents/Madeline/Data Collection/Gesture-Recognition/<label>. */
    const val POINTS_DIRECTORY = "Documents/Madeline/Data Collection/Gesture-Recognition"

    /** The last part of both directories, short enough for on-screen messages. */
    val FOLDER_NAME: String = IMAGE_DIRECTORY.substringAfterLast('/')

    const val IMAGE_MIME_TYPE = "image/png"
    const val POINTS_MIME_TYPE = "text/csv"

    /** The label of trajectories recorded before a label was chosen. */
    const val DEFAULT_LABEL = "Unlabeled"

    /** A trajectory with fewer points than this is not a movement and is not saved. */
    const val MIN_POINTS = 2

    const val CSV_HEADER = "time_ms,x,y,confidence,frame_width,frame_height"

    private const val MAX_LABEL_LENGTH = 40
    private const val TIMESTAMP_PATTERN = "yyyyMMdd_HHmmss_SSS"

    /**
     * Makes what the user typed safe to use as a folder name: letters, digits, spaces, hyphens
     * and underscores stay, anything else becomes a space, and spaces are tidied up.
     */
    fun cleanLabel(raw: String): String {
        val kept = raw.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else ' ' }
            .joinToString("")
            .trim()
            .replace(Regex(" +"), " ")
            .take(MAX_LABEL_LENGTH)
            .trim()
        return kept.ifEmpty { DEFAULT_LABEL }
    }

    /**
     * For example `Madeline_Swipe-Left_20261128_143015_042`: the name of both files of one
     * trajectory, without the extension. Unique down to the millisecond.
     */
    fun newBaseName(label: String, now: Date = Date()): String {
        val timestamp = SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).format(now)
        return "Madeline_${cleanLabel(label).replace(' ', '-')}_$timestamp"
    }

    /**
     * The tracked points as CSV, one line for each frame the finger was found in: the time since
     * the first point in milliseconds, the centre of the fingertip in pixels of the upright
     * camera frame, how sure the model was, and the size of that frame.
     */
    fun csv(trajectory: Trajectory): String {
        val text = StringBuilder(CSV_HEADER).append('\n')
        val start = trajectory.points.firstOrNull()?.timestampNanos ?: 0L
        for (point in trajectory.points) {
            text.append((point.timestampNanos - start) / 1_000_000L).append(',')
                .append(String.format(Locale.US, "%.1f", point.x * trajectory.frameWidth)).append(',')
                .append(String.format(Locale.US, "%.1f", point.y * trajectory.frameHeight)).append(',')
                .append(String.format(Locale.US, "%.3f", point.confidence)).append(',')
                .append(trajectory.frameWidth).append(',')
                .append(trajectory.frameHeight).append('\n')
        }
        return text.toString()
    }

    /**
     * Reads back what [csv] wrote: the trajectory of a saved points file, or null when [text]
     * is not such a file. The times in the file are whole milliseconds and the positions tenths
     * of a pixel, so the trajectory is the saved one to that precision.
     */
    fun parse(text: String): Trajectory? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        // Files that went through a spreadsheet may start with a byte order mark.
        if (lines.isEmpty() || lines.first().removePrefix("\uFEFF") != CSV_HEADER) return null

        val points = ArrayList<TrajectoryPoint>(lines.size - 1)
        var frameWidth = 0
        var frameHeight = 0
        for (line in lines.drop(1)) {
            val fields = line.split(',')
            if (fields.size != 6) return null
            val time = fields[0].trim().toLongOrNull() ?: return null
            val x = fields[1].trim().toFloatOrNull() ?: return null
            val y = fields[2].trim().toFloatOrNull() ?: return null
            val confidence = fields[3].trim().toFloatOrNull() ?: return null
            val width = fields[4].trim().toIntOrNull() ?: return null
            val height = fields[5].trim().toIntOrNull() ?: return null
            if (width <= 0 || height <= 0 || !x.isFinite() || !y.isFinite() || !confidence.isFinite()) return null
            if (points.isEmpty()) {
                frameWidth = width
                frameHeight = height
            } else if (width != frameWidth || height != frameHeight) {
                // One trajectory is tracked in one frame size.
                return null
            }
            points.add(TrajectoryPoint(x / width, y / height, time * 1_000_000L, confidence))
        }
        if (points.isEmpty()) return null
        return Trajectory(points, frameWidth, frameHeight)
    }
}
