package com.developer27.madeline.inference

import android.content.Context
import android.graphics.Bitmap
import java.io.IOException

/*
 * The inference pipeline and what stands behind each stage.
 *
 *   camera frame
 *     -> FingerDetector      YOLO26-based Finger Recognition Model       FingerRecognition
 *     -> TrajectoryTracker   between Start Tracking and Stop Tracking    TrajectoryRecorder
 *
 * Local File Inference puts an image or a video of the phone through the first stage.
 *
 * Air writing reads the trajectory as handwriting, one capital letter or digit for each
 * trajectory as Xamera, the air-writing app of RoFin, does:
 *
 *   trajectory
 *     -> AirWriting             the trajectory as one smooth path
 *     -> HandwritingInput       the path drawn as the picture the model takes
 *     -> HandwritingRecognizer  ResNet-50-based Handwriting Recognition Model   HandwritingRecognition
 *     -> AirWriting             what was written, picked from its readings and added to the text
 *     -> WritingTrigger         what the written text sets off: the app of a trigger the
 *                               user defined, or a call for a number
 *
 * Local File Inference also gives the Handwriting Recognition Model a picture of the phone.
 *
 * Those are the two models of the app. Both were trained for Madeline and are files in the APK.
 *
 * In Data Collection mode a trajectory is also saved as an image:
 *
 *   trajectory
 *     -> TrajectoryEncoder      the path drawn on a square image            TrajectoryImage
 */

/** The models the app ships, and the file of each. */
enum class InferenceModel(val displayName: String, val assetFile: String) {
    FINGER_RECOGNITION(
        "YOLO26-based Finger Recognition Model",
        "madeline_finger_recognition_model.pt"
    ),
    HANDWRITING_RECOGNITION(
        "ResNet-50-based Handwriting Recognition Model",
        "madeline_handwriting_recognition_model.pt"
    )
}

/** Tells the app which models this build ships with: a model is available when its file is in the APK. */
object ModelAvailability {
    fun isAvailable(context: Context, model: InferenceModel): Boolean =
        try {
            context.assets.list("")?.contains(model.assetFile) == true
        } catch (_: IOException) {
            false
        }
}

/**
 * A finger located in one camera frame. The box is given in fractions of the upright frame:
 * 0, 0 is the top-left corner of the frame and 1, 1 its bottom-right corner.
 */
data class FingerDetection(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/** One point of a finger trajectory: the centre of the fingertip box, in fractions of the frame. */
data class TrajectoryPoint(
    val x: Float,
    val y: Float,
    val timestampNanos: Long,
    val confidence: Float
)

/**
 * The path of the fingertip between Start Tracking and Stop Tracking. [frameWidth] and
 * [frameHeight] are the size of the upright camera frame the points are fractions of.
 *
 * With Kalman Filter-Based Smoothing the trajectory is [smoothed]: its points are those of
 * the curve through the filtered positions (see [TrajectorySmoothing]), several for each
 * position of the fingertip, and not the positions as they were detected.
 */
data class Trajectory(
    val points: List<TrajectoryPoint>,
    val frameWidth: Int,
    val frameHeight: Int,
    val smoothed: Boolean = false
) {
    /** From the first point to the last. */
    val durationNanos: Long
        get() = if (points.size < 2) 0L else points.last().timestampNanos - points.first().timestampNanos
}

/** Detects and localizes the finger in a camera frame. */
interface FingerDetector {
    fun detect(frame: Bitmap): FingerDetection?
}

/** Builds the finger trajectory across consecutive frames. */
interface TrajectoryTracker {
    fun startTracking(frameWidth: Int, frameHeight: Int)
    fun addDetection(detection: FingerDetection, timestampNanos: Long)
    fun stopTracking(): Trajectory
}

/** Turns a trajectory into an image of its path. */
interface TrajectoryEncoder {
    fun encode(trajectory: Trajectory): Bitmap
}

/**
 * Reads a trajectory as one handwritten character. The answer arrives later: every character
 * the model knows with its probability, the most likely first, and nothing when the model
 * could not read at all.
 */
interface HandwritingRecognizer {
    fun recognize(trajectory: Trajectory, onResult: (List<HandwritingReading>) -> Unit)
}
