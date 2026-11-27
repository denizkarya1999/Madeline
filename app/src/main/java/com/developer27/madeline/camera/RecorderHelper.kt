package com.developer27.madeline.camera

import android.app.Activity
import android.hardware.camera2.CameraDevice
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import android.util.Size
import com.developer27.madeline.datacollection.VideoStore

/** Records the camera stream to a video file provided by [VideoStore]. */
class RecorderHelper(
    private val activity: Activity,
    private val cameraHelper: CameraHelper,
    private val videoStore: VideoStore
) {
    /** Physical rotation of the phone (0, 90, 180 or 270), used to store upright videos. */
    var deviceOrientation = 0

    private var mediaRecorder: MediaRecorder? = null
    private var pendingVideo: VideoStore.PendingVideo? = null
    private var recordingRequested = false
    private var isRecording = false
    private var startCallback: ((String?) -> Unit)? = null

    /**
     * Starts recording. The callback receives null once MediaRecorder has really started,
     * or a user-facing error when setup fails.
     */
    fun startRecordingVideo(callback: (String?) -> Unit) {
        if (recordingRequested || isRecording) return
        val cameraDevice = cameraHelper.cameraDevice
        val previewSurface = cameraHelper.previewSurface()
        if (cameraDevice == null || previewSurface == null) {
            callback("Camera is not ready yet.")
            return
        }

        recordingRequested = true
        startCallback = callback

        try {
            val video = videoStore.create().also { pendingVideo = it }
            val recordSize = cameraHelper.videoSize
                ?: Size(CaptureSettings.TARGET_WIDTH, CaptureSettings.TARGET_HEIGHT)

            // Video only: the dataset has no use for audio, so the microphone is never opened.
            val recorder = createMediaRecorder().also { mediaRecorder = it }
            recorder.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(video.descriptor.fileDescriptor)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoEncodingBitRate(
                    CaptureSettings.videoBitRate(recordSize.width, recordSize.height)
                )
                setVideoFrameRate(CaptureSettings.FRAME_RATE)
                setVideoSize(recordSize.width, recordSize.height)
                setOrientationHint(
                    CaptureSettings.orientationHint(
                        cameraHelper.sensorOrientation,
                        deviceOrientation,
                        cameraHelper.isFrontCamera
                    )
                )
                prepare()
            }
            val recorderSurface = recorder.surface

            cameraHelper.captureRequestBuilder =
                cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                    addTarget(previewSurface)
                    addTarget(recorderSurface)
                }
            cameraHelper.applyCaptureSettings(submitRequest = false)

            cameraHelper.startSession(
                surfaces = listOf(previewSurface, recorderSurface),
                onConfigured = { session ->
                    try {
                        val request = cameraHelper.captureRequestBuilder?.build()
                            ?: throw IllegalStateException("Camera request is unavailable.")
                        session.setRepeatingRequest(request, null, null)
                        recorder.start()
                        isRecording = true
                        notifyStartResult(null)
                    } catch (e: Exception) {
                        failStart("Failed to start recording: ${e.message ?: "unknown error"}", e)
                    }
                },
                onFailed = { failStart("The camera could not start video recording.") }
            )
        } catch (e: Exception) {
            failStart("Cannot record video: ${e.message ?: "unknown error"}", e)
        }
    }

    /**
     * Stops recording, publishes the finished video, and optionally restores the camera preview.
     *
     * @return the file name of the saved video, or null when nothing was saved.
     */
    fun stopRecordingVideo(restorePreview: Boolean = true): String? {
        val wasRecording = isRecording
        recordingRequested = false
        isRecording = false

        var saved = wasRecording
        if (wasRecording) {
            try {
                mediaRecorder?.stop()
            } catch (e: RuntimeException) {
                // MediaRecorder throws when it is stopped before it received a single frame.
                saved = false
                Log.e(TAG, "MediaRecorder failed while stopping", e)
            }
        }

        cameraHelper.closeSession()
        val savedName = releaseRecorder(keepOutput = saved)

        // A start that was still pending when stop was requested never completes.
        notifyStartResult("Recording was cancelled.")

        if (restorePreview && cameraHelper.cameraDevice != null) {
            cameraHelper.createCameraPreview()
        }
        return savedName
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(activity)
        } else {
            MediaRecorder()
        }
    }

    private fun failStart(message: String, cause: Exception? = null) {
        if (cause != null) Log.e(TAG, message, cause) else Log.e(TAG, message)
        recordingRequested = false
        isRecording = false
        cameraHelper.closeSession()
        releaseRecorder(keepOutput = false)
        notifyStartResult(message)
        if (!activity.isFinishing && cameraHelper.cameraDevice != null) {
            cameraHelper.createCameraPreview()
        }
    }

    /** Releases MediaRecorder, then publishes or discards its output file. */
    private fun releaseRecorder(keepOutput: Boolean): String? {
        mediaRecorder?.let { recorder ->
            try {
                recorder.reset()
            } catch (_: RuntimeException) {
            }
            recorder.release()
        }
        mediaRecorder = null

        val video = pendingVideo ?: return null
        pendingVideo = null
        return if (keepOutput) {
            videoStore.publish(video)
            video.displayName
        } else {
            videoStore.discard(video)
            null
        }
    }

    private fun notifyStartResult(error: String?) {
        val callback = startCallback ?: return
        startCallback = null
        callback(error)
    }

    private companion object {
        const val TAG = "RecorderHelper"
    }
}
