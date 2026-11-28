package com.developer27.madeline.camera

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import kotlin.math.min

/**
 * CameraHelper is responsible for:
 *  - Opening & closing the camera
 *  - Switching front/back
 *  - Creating the preview and keeping its aspect ratio
 *  - Handling zoom
 *
 * Every method must be called on the main thread, and every camera callback is delivered there.
 */
class CameraHelper(
    private val activity: Activity,
    private val viewFinder: TextureView,
    private val listener: Listener
) {
    interface Listener {
        fun onZoomChanged(zoom: Float)

        /** The camera failed or was taken away. Any recording in progress has lost its camera. */
        fun onCameraLost(message: String?)
    }

    // The Android Camera2 API
    val cameraManager: CameraManager by lazy {
        activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }

    // Active camera device + capture session
    var cameraDevice: CameraDevice? = null
        private set
    var cameraCaptureSession: CameraCaptureSession? = null
        private set

    // Capture builder for preview (and record)
    var captureRequestBuilder: CaptureRequest.Builder? = null

    // Preview + video sizes
    var previewSize: Size? = null
        private set
    var videoSize: Size? = null
        private set

    var sensorOrientation = 90
        private set

    // Whether we are using the front camera
    var isFrontCamera = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val zoomHandler = Handler(Looper.getMainLooper())

    private var previewSurface: Surface? = null

    // Sensor area for zoom
    private var sensorArraySize: Rect? = null
    private var zoomLevel = CaptureSettings.MIN_ZOOM
    private var maxZoom = CaptureSettings.MIN_ZOOM

    // Generations let late callbacks from a camera or session we already gave up on be ignored.
    private var isOpeningCamera = false
    private var cameraOpenGeneration = 0
    private var sessionGeneration = 0

    /**
     * Callback for camera device events
     */
    private fun stateCallback(generation: Int) = object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) {
            if (generation != cameraOpenGeneration) {
                camera.close()
                return
            }
            isOpeningCamera = false
            cameraDevice = camera
            createCameraPreview()
        }

        override fun onDisconnected(camera: CameraDevice) {
            camera.close()
            if (generation != cameraOpenGeneration) return
            forgetCamera()
            listener.onCameraLost(null)
        }

        override fun onError(camera: CameraDevice, error: Int) {
            camera.close()
            if (generation != cameraOpenGeneration) return
            forgetCamera()
            listener.onCameraLost("Camera error ($error).")
        }
    }

    // ------------------------------------------------------------------------
    // Open/Close Camera
    // ------------------------------------------------------------------------
    @SuppressLint("MissingPermission") // Callers check the CAMERA permission first.
    fun openCamera() {
        if (cameraDevice != null || isOpeningCamera) return
        try {
            // Decide which camera (front/back)
            val cameraId = getCameraId()
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)

            // Choose the preview/video sizes
            val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val video = chooseSize(map?.getOutputSizes(MediaRecorder::class.java))
            val preview = chooseSize(map?.getOutputSizes(SurfaceTexture::class.java))
            if (video == null || preview == null) {
                listener.onCameraLost("This camera does not offer a compatible video size.")
                return
            }
            videoSize = video
            previewSize = preview

            // Grab the full sensor area for zoom
            sensorArraySize = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            maxZoom = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f
            zoomLevel = CaptureSettings.clampZoom(zoomLevel, maxZoom)
            sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            listener.onZoomChanged(zoomLevel)

            // Now open the selected camera
            val generation = ++cameraOpenGeneration
            isOpeningCamera = true
            cameraManager.openCamera(cameraId, stateCallback(generation), mainHandler)
        } catch (e: CameraAccessException) {
            failToOpen(e)
        } catch (e: SecurityException) {
            failToOpen(e)
        } catch (e: RuntimeException) {
            failToOpen(e)
        }
    }

    fun closeCamera() {
        cameraOpenGeneration++
        cameraCaptureSession?.close()
        cameraDevice?.close()
        forgetCamera()
    }

    /** Switches between the rear and front camera. */
    fun switchCamera() {
        closeCamera()
        isFrontCamera = !isFrontCamera
        zoomLevel = CaptureSettings.MIN_ZOOM
        openCamera()
    }

    private fun forgetCamera() {
        isOpeningCamera = false
        sessionGeneration++
        cameraCaptureSession = null
        cameraDevice = null
        captureRequestBuilder = null
        previewSurface?.release()
        previewSurface = null
    }

    private fun failToOpen(e: Exception) {
        isOpeningCamera = false
        Log.e(TAG, "Unable to open camera", e)
        listener.onCameraLost("Unable to open the camera.")
    }

    // ------------------------------------------------------------------------
    // Preview
    // ------------------------------------------------------------------------
    fun createCameraPreview() {
        val camera = cameraDevice ?: return
        val surface = previewSurface() ?: return
        try {
            configureTransform()
            // Build a preview request with the preview surface as its target
            captureRequestBuilder =
                camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
            applyCaptureSettings(submitRequest = false)
            startSession(
                surfaces = listOf(surface),
                onConfigured = { updatePreview() },
                onFailed = { listener.onCameraLost("The camera preview could not be started.") }
            )
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Unable to create camera preview", e)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Unable to create camera preview", e)
        }
    }

    /** The surface the preview is drawn on, or null while the view finder is not ready. */
    fun previewSurface(): Surface? {
        previewSurface?.takeIf { it.isValid }?.let { return it }
        val texture = viewFinder.surfaceTexture ?: return null
        val size = previewSize ?: return null
        // Match the texture buffer to the chosen preview size
        texture.setDefaultBufferSize(size.width, size.height)
        return Surface(texture).also { previewSurface = it }
    }

    /**
     * Replaces the current capture session with one that targets [surfaces].
     * Callbacks from a session that has since been replaced are dropped.
     */
    @Throws(CameraAccessException::class)
    fun startSession(
        surfaces: List<Surface>,
        onConfigured: (CameraCaptureSession) -> Unit,
        onFailed: () -> Unit
    ) {
        val camera = cameraDevice ?: throw IllegalStateException("Camera is not open.")
        cameraCaptureSession?.close()
        cameraCaptureSession = null
        val generation = ++sessionGeneration

        val callback = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                if (generation != sessionGeneration) {
                    session.close()
                    return
                }
                cameraCaptureSession = session
                onConfigured(session)
            }

            override fun onConfigureFailed(session: CameraCaptureSession) {
                session.close()
                if (generation == sessionGeneration) onFailed()
            }
        }
        camera.createCaptureSession(
            SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                surfaces.map(::OutputConfiguration),
                activity.mainExecutor,
                callback
            )
        )
    }

    /** Closes the current session without replacing it. */
    fun closeSession() {
        sessionGeneration++
        cameraCaptureSession?.close()
        cameraCaptureSession = null
    }

    /**
     * Update the camera preview with latest builder settings
     */
    fun updatePreview() {
        val session = cameraCaptureSession ?: return
        val requestBuilder = captureRequestBuilder ?: return
        try {
            session.setRepeatingRequest(requestBuilder.build(), null, null)
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Unable to update camera preview", e)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Unable to update camera preview", e)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Camera rejected the preview request", e)
        }
    }

    /** Fully automatic exposure, focus and white balance, plus the current zoom. */
    fun applyCaptureSettings(submitRequest: Boolean = true) {
        captureRequestBuilder?.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        captureRequestBuilder?.set(
            CaptureRequest.CONTROL_AWB_MODE,
            CaptureRequest.CONTROL_AWB_MODE_AUTO
        )
        applyZoom(submitRequest = false)
        if (submitRequest) updatePreview()
    }

    /**
     * The size of the camera picture as the preview shows it: upright. A sensor mounted at
     * 90/270 degrees delivers a landscape buffer that is shown rotated, so its sides swap.
     * Null until a camera has been chosen.
     */
    internal fun uprightFrameSize(): CaptureSettings.Dimensions? {
        val size = previewSize ?: return null
        val rotated = sensorOrientation % 180 != 0
        return if (rotated) {
            CaptureSettings.Dimensions(size.height, size.width)
        } else {
            CaptureSettings.Dimensions(size.width, size.height)
        }
    }

    /**
     * Scales the view finder so the preview keeps the camera's aspect ratio and is shown in
     * full (letterboxed), instead of being stretched to fill the view. What is visible is
     * exactly what gets recorded. The activity is locked to portrait.
     */
    fun configureTransform() {
        val frame = uprightFrameSize() ?: return
        val viewWidth = viewFinder.width.toFloat()
        val viewHeight = viewFinder.height.toFloat()
        if (viewWidth == 0f || viewHeight == 0f) return

        val bufferWidth = frame.width.toFloat()
        val bufferHeight = frame.height.toFloat()

        val scale = min(viewWidth / bufferWidth, viewHeight / bufferHeight)
        val matrix = Matrix()
        matrix.setScale(
            bufferWidth * scale / viewWidth,
            bufferHeight * scale / viewHeight,
            viewWidth / 2f,
            viewHeight / 2f
        )
        viewFinder.setTransform(matrix)
    }

    // ------------------------------------------------------------------------
    // Camera Selection (Front/Back)
    // ------------------------------------------------------------------------
    fun getCameraId(): String {
        val wantedFacing = if (isFrontCamera) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        for (id in cameraManager.cameraIdList) {
            val facing = cameraManager
                .getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING)
            if (facing == wantedFacing) return id
        }
        // fallback if none matched
        return cameraManager.cameraIdList.firstOrNull()
            ?: throw IllegalStateException("No camera is available on this device.")
    }

    private fun chooseSize(choices: Array<Size>?): Size? {
        val dimensions = choices.orEmpty().map { CaptureSettings.Dimensions(it.width, it.height) }
        return CaptureSettings.chooseSize(dimensions)?.let { Size(it.width, it.height) }
    }

    // ------------------------------------------------------------------------
    // Zoom
    // ------------------------------------------------------------------------
    /** One tap zooms one step; holding a button keeps zooming. */
    @SuppressLint("ClickableViewAccessibility") // Accessibility clicks use the click listeners.
    fun setupZoomControls(zoomInButton: View, zoomOutButton: View) {
        zoomInButton.setOnTouchListener(repeatWhilePressed { changeZoom(CaptureSettings.ZOOM_STEP) })
        zoomOutButton.setOnTouchListener(repeatWhilePressed { changeZoom(-CaptureSettings.ZOOM_STEP) })
        zoomInButton.setOnClickListener { changeZoom(CaptureSettings.ZOOM_STEP) }
        zoomOutButton.setOnClickListener { changeZoom(-CaptureSettings.ZOOM_STEP) }
    }

    private fun repeatWhilePressed(action: () -> Unit): View.OnTouchListener {
        val repeater = object : Runnable {
            override fun run() {
                action()
                zoomHandler.postDelayed(this, ZOOM_REPEAT_MS)
            }
        }
        return View.OnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    // Step once straight away so even the shortest tap counts, then keep
                    // stepping if the button is still held.
                    action()
                    zoomHandler.postDelayed(repeater, ZOOM_HOLD_DELAY_MS)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    zoomHandler.removeCallbacks(repeater)
                    true
                }
                else -> false
            }
        }
    }

    private fun changeZoom(delta: Float) {
        val newZoom = CaptureSettings.clampZoom(zoomLevel + delta, maxZoom)
        if (newZoom == zoomLevel) return
        zoomLevel = newZoom
        applyZoom()
        listener.onZoomChanged(zoomLevel)
    }

    /**
     * Applies digital zoom by setting the SCALER_CROP_REGION, centred on the sensor.
     */
    fun applyZoom(submitRequest: Boolean = true) {
        val sensorRect = sensorArraySize ?: return
        val requestBuilder = captureRequestBuilder ?: return
        val croppedWidth = (sensorRect.width() / zoomLevel).toInt()
        val croppedHeight = (sensorRect.height() / zoomLevel).toInt()
        val left = (sensorRect.width() - croppedWidth) / 2
        val top = (sensorRect.height() - croppedHeight) / 2

        requestBuilder.set(
            CaptureRequest.SCALER_CROP_REGION,
            Rect(left, top, left + croppedWidth, top + croppedHeight)
        )
        if (submitRequest) updatePreview()
    }

    private companion object {
        const val TAG = "CameraHelper"
        const val ZOOM_HOLD_DELAY_MS = 300L
        const val ZOOM_REPEAT_MS = 50L
    }
}
