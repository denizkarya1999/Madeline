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
 *     -> TrajectoryEncoder   trajectory as an image ResNet-50 can read   TrajectoryImage
 *     -> GestureClassifier   ResNet-50-based Gesture Recognition Model   GestureRecognition,
 *                                                                        not trained yet
 *
 * Local File Inference puts files of the phone through the same stages: an image or a video
 * through the first one, a saved trajectory through the last two.
 *
 * Air writing reads the same trajectory as handwriting, one letter or digit for each
 * trajectory as RoFin does, or as an option several in one go:
 *
 *   trajectory
 *     -> AirWriting             the trajectory as pen strokes
 *     -> HandwritingRecognizer  ML Kit Digital Ink Recognition Model      HandwritingRecognition
 *     -> AirWriting             what was written, picked from its readings and added to the text
 *     -> WritingTrigger         what the written text sets off: a call for a number, an
 *                               email for anything else, as in Xamera
 */

/** The two models of the pipeline and the file each one is shipped as. */
enum class InferenceModel(val displayName: String, val assetFile: String) {
    FINGER_RECOGNITION(
        "YOLO26-based Finger Recognition Model",
        "madeline_finger_recognition_model.pt"
    ),
    GESTURE_RECOGNITION(
        "ResNet-50-based Gesture Recognition Model",
        "madeline_gesture_recognition_model.pt"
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

/** The gesture a trajectory was classified as. */
data class GesturePrediction(val label: String, val confidence: Float)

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

/** Turns a trajectory into the image representation the gesture model takes as input. */
interface TrajectoryEncoder {
    fun encode(trajectory: Trajectory): Bitmap
}

/** Classifies an encoded trajectory as a gesture. */
interface GestureClassifier {
    fun classify(encodedTrajectory: Bitmap): GesturePrediction?
}

/**
 * Reads a trajectory as handwriting that follows the text [before]. The answer arrives later:
 * what the writing may say, the most likely reading first, and nothing when it could not be read.
 */
interface HandwritingRecognizer {
    fun recognize(trajectory: Trajectory, before: String, onResult: (List<String>) -> Unit)
}
