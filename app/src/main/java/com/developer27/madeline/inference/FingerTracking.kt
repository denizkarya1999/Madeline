package com.developer27.madeline.inference

import android.content.Context
import android.view.TextureView
import com.developer27.madeline.camera.CaptureSettings

/**
 * Finger detection on the live preview, drawn on an overlay, plus the trajectory of the
 * fingertip between Start Tracking and Stop Tracking. Inference mode and the data collection
 * for the Gesture Recognition Model both use it.
 *
 * Every method is called on the main thread, and the listener is called there.
 *
 * @param frameSize the size of the upright camera frame, or null while no camera is open
 */
internal class FingerTracking(
    context: Context,
    viewFinder: TextureView,
    private val overlay: FingerOverlayView,
    frameSize: () -> CaptureSettings.Dimensions?,
    private val listener: Listener
) {
    interface Listener {
        /** A frame went through the model. [detection] is null when it shows no finger. */
        fun onFingerResult(detection: FingerDetection?, milliseconds: Long)

        /** The model could not run. Detection has stopped. */
        fun onFingerModelError(message: String)
    }

    private val recorder = TrajectoryRecorder()
    private val live = LiveFingerDetection(context, viewFinder, frameSize, ::onResult)
    private var frameWidth = 0
    private var frameHeight = 0

    var isRunning = false
        private set

    /** The model has answered since [start], so tracking can begin. */
    val isReady: Boolean get() = frameWidth > 0

    val isTracking: Boolean get() = recorder.isTracking

    /** Starts looking for the finger in the preview. */
    fun start() {
        if (isRunning) return
        isRunning = true
        live.start()
    }

    /** Stops looking for the finger. A trajectory still being tracked is dropped. */
    fun stop() {
        isRunning = false
        live.stop()
        if (recorder.isTracking) recorder.stopTracking()
        frameWidth = 0
        frameHeight = 0
        overlay.clear()
    }

    /** Starts a new trajectory. Returns false when the model is not ready yet. */
    fun startTracking(): Boolean {
        if (!isRunning || !isReady) return false
        if (recorder.isTracking) return true
        recorder.startTracking(frameWidth, frameHeight)
        overlay.showTrajectory(recorder.points)
        return true
    }

    /**
     * Ends the trajectory and returns it, or null when none was being tracked. The path stays
     * on the overlay until the next trajectory starts.
     */
    fun stopTracking(): Trajectory? {
        if (!recorder.isTracking) return null
        val trajectory = recorder.stopTracking()
        overlay.showTrajectory(trajectory.points)
        return trajectory
    }

    private fun onResult(result: LiveFingerDetection.Result) {
        if (result.error != null) {
            isRunning = false
            if (recorder.isTracking) recorder.stopTracking()
            overlay.clear()
            listener.onFingerModelError(result.error)
            return
        }
        frameWidth = result.frameWidth
        frameHeight = result.frameHeight
        val found = result.detection
        if (found != null) recorder.addDetection(found, result.timestampNanos)
        overlay.show(found, result.frameWidth, result.frameHeight)
        listener.onFingerResult(found, result.milliseconds)
    }
}
