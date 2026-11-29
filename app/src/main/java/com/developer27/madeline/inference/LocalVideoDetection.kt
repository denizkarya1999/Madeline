package com.developer27.madeline.inference

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Runs the Finger Recognition Model through a video of this phone: one frame every [STEP_MS]
 * of the video, from its first to its last. That is about as often as the model sees the live
 * preview, so the video is read as the camera would have been.
 *
 * [start] and [stop] are called on the main thread, and what was found is delivered there,
 * frame by frame.
 */
internal class LocalVideoDetection(
    context: Context,
    private val uri: Uri,
    private val deliver: (Event) -> Unit
) {
    sealed class Event {
        /**
         * Frame [index] of [count], [timeMs] into the video, went through the model in
         * [milliseconds]. [detection] is null when the frame shows no finger.
         */
        class Frame(
            val picture: Bitmap,
            val detection: FingerDetection?,
            val index: Int,
            val count: Int,
            val timeMs: Long,
            val milliseconds: Long
        ) : Event()

        /** Every frame has been looked at. The video is [durationMs] long. */
        class Finished(val durationMs: Long) : Event()

        /** The video could not be read, or the model could not run. Nothing follows. */
        class Failed(val message: String) : Event()
    }

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var stopped = false

    // Used on the models' thread only.
    private var frames: VideoFrames? = null
    private var count = 0

    fun start() = ModelWorker.execute {
        if (stopped) return@execute
        try {
            FingerRecognition.load(app)
            val opened = VideoFrames(app, uri, MAX_SIDE)
            frames = opened
            // The steps that lie before the end of the video; at least the first one.
            count = ((opened.durationMs - 1).coerceAtLeast(0L) / STEP_MS).toInt() + 1
        } catch (error: Throwable) {
            fail(error)
            return@execute
        }
        look(0)
    }

    /** No frame is delivered after this. */
    fun stop() {
        stopped = true
    }

    /** Looks at frame [index] and queues the next one, so other work for the models gets its turn. */
    private fun look(index: Int) {
        if (stopped) {
            release()
            return
        }
        try {
            // The first frame at or after this step of the video. A video may end a little
            // before the length it gives, and one that gives none is gone through to its end.
            val opened = frames
            val frame = opened?.next(index * STEP_MS)
            if (opened == null || frame == null) {
                val durationMs = opened?.durationMs ?: 0L
                release()
                post(Event.Finished(durationMs))
                return
            }
            val started = SystemClock.elapsedRealtime()
            val found = FingerRecognition.detect(frame.picture)
            post(
                Event.Frame(
                    frame.picture, found, index, count.coerceAtLeast(index + 1), frame.timeMs,
                    SystemClock.elapsedRealtime() - started
                )
            )
        } catch (error: Throwable) {
            fail(error)
            return
        }
        ModelWorker.execute { look(index + 1) }
    }

    private fun fail(error: Throwable) {
        release()
        post(Event.Failed(error.message ?: error.javaClass.simpleName))
    }

    private fun release() {
        frames?.close()
        frames = null
    }

    private fun post(event: Event) {
        handler.post { if (!stopped) deliver(event) }
    }

    companion object {
        /** One frame for every this much of the video: five frames a second. */
        const val STEP_MS = 200L

        /** The longer side of a frame as it is read: plenty for the model and enough to show. */
        const val MAX_SIDE = 960
    }
}
