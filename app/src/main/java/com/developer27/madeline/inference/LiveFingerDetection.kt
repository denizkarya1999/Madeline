package com.developer27.madeline.inference

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.TextureView
import com.developer27.madeline.camera.CaptureSettings

/**
 * Runs the Finger Recognition Model on the camera preview while it is showing.
 *
 * A frame is read back from the preview only when the model is free, already at the size the
 * model takes, so the box always belongs to a recent frame and the frames in between are
 * skipped. The preview shows the camera picture upright (and as a mirror image for the front
 * camera), so a box found in a frame lies at the same place on the preview.
 *
 * [start] and [stop] are called on the main thread, and results are delivered there.
 *
 * @param frameSize the size of the upright camera frame, or null while no camera is open
 */
internal class LiveFingerDetection(
    context: Context,
    private val viewFinder: TextureView,
    private val frameSize: () -> CaptureSettings.Dimensions?,
    private val deliver: (Result) -> Unit
) {
    /**
     * What the model found in the frame taken at [timestampNanos], and how long the model took.
     * [error] is set, and nothing else, when the model could not run.
     */
    data class Result(
        val detection: FingerDetection?,
        val frameWidth: Int,
        val frameHeight: Int,
        val timestampNanos: Long,
        val milliseconds: Long,
        val error: String?
    )

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val nextFrame = Runnable { takeFrame() }
    private var frame: Bitmap? = null
    private var running = false

    // The model is working on [frame], which must not be written to meanwhile.
    private var busy = false

    // Counts the starts and stops, so a result from before the last one is dropped.
    private var generation = 0

    fun start() {
        if (running) return
        running = true
        generation++
        takeFrame()
    }

    /** No result is delivered after this. */
    fun stop() {
        running = false
        generation++
        handler.removeCallbacks(nextFrame)
    }

    private fun takeFrame() {
        if (!running || busy) return
        val size = frameSize()
        if (size == null || !viewFinder.isAvailable) {
            handler.postDelayed(nextFrame, CAMERA_WAIT_MS)
            return
        }
        val fit = FrameFit.of(size.width, size.height)
        var picture = frame
        if (picture == null || picture.width != fit.contentWidth || picture.height != fit.contentHeight) {
            picture = Bitmap.createBitmap(fit.contentWidth, fit.contentHeight, Bitmap.Config.ARGB_8888)
            frame = picture
        }
        // The whole camera picture, scaled to the bitmap. The letterboxing of the view is not applied to it.
        viewFinder.getBitmap(picture)
        val takenAt = SystemClock.elapsedRealtimeNanos()
        val run = generation
        busy = true
        FingerRecognition.execute {
            val result = try {
                FingerRecognition.load(app)
                val started = SystemClock.elapsedRealtime()
                val found = FingerRecognition.detect(picture)
                Result(found, size.width, size.height, takenAt, SystemClock.elapsedRealtime() - started, null)
            } catch (error: Throwable) {
                Result(null, size.width, size.height, takenAt, 0L, error.message ?: error.javaClass.simpleName)
            }
            handler.post {
                busy = false
                if (run != generation) {
                    // Stopped, and perhaps started again, while the model was working.
                    takeFrame()
                    return@post
                }
                if (result.error != null) {
                    // A model that cannot run will not run on the next frame either.
                    running = false
                    deliver(result)
                    return@post
                }
                deliver(result)
                val sinceTaken = (SystemClock.elapsedRealtimeNanos() - takenAt) / 1_000_000L
                handler.postDelayed(nextFrame, (FRAME_INTERVAL_MS - sinceTaken).coerceAtLeast(0L))
            }
        }
    }

    private companion object {
        /** The camera delivers a new frame every 33 ms; asking more often would read the same one twice. */
        const val FRAME_INTERVAL_MS = 33L
        const val CAMERA_WAIT_MS = 100L
    }
}
