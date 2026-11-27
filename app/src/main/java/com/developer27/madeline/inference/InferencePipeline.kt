package com.developer27.madeline.inference

import android.graphics.Bitmap
import android.graphics.RectF

/*
 * Contract for the future inference pipeline. Nothing in this file is implemented in
 * Madeline 1.0: there are no models, no inference engine and no predictions, real or simulated.
 *
 *   camera frame
 *     -> FingerDetector      (YOLO26-based Finger Recognition Model)
 *     -> TrajectoryTracker   (between Start Tracking and Stop Tracking)
 *     -> TrajectoryEncoder   (trajectory as an image ResNet-50 can read)
 *     -> GestureClassifier   (ResNet-50-based Gesture Recognition Model)
 */

/** The two models the pipeline will need. */
enum class InferenceModel(val displayName: String) {
    FINGER_RECOGNITION("YOLO26-based Finger Recognition Model"),
    GESTURE_RECOGNITION("ResNet-50-based Gesture Recognition Model")
}

/** Tells the app which models are installed. Version 1.0 ships none. */
object ModelAvailability {
    fun isAvailable(model: InferenceModel): Boolean = when (model) {
        InferenceModel.FINGER_RECOGNITION -> false
        InferenceModel.GESTURE_RECOGNITION -> false
    }
}

/** A finger located in one camera frame, in frame pixel coordinates. */
data class FingerDetection(val box: RectF, val confidence: Float)

/** One point of a finger trajectory. */
data class TrajectoryPoint(val x: Float, val y: Float, val timestampNanos: Long)

/** The gesture a trajectory was classified as. */
data class GesturePrediction(val label: String, val confidence: Float)

/** Detects and localizes the finger in a camera frame. */
interface FingerDetector {
    fun detect(frame: Bitmap): FingerDetection?
}

/** Builds the finger trajectory across consecutive frames. */
interface TrajectoryTracker {
    fun startTracking()
    fun addDetection(detection: FingerDetection, timestampNanos: Long)
    fun stopTracking(): List<TrajectoryPoint>
}

/** Turns a trajectory into the image representation the gesture model takes as input. */
interface TrajectoryEncoder {
    fun encode(trajectory: List<TrajectoryPoint>): Bitmap
}

/** Classifies an encoded trajectory as a gesture. */
interface GestureClassifier {
    fun classify(encodedTrajectory: Bitmap): GesturePrediction?
}
