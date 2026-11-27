package com.developer27.madeline

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.developer27.madeline.camera.CameraHelper
import com.developer27.madeline.camera.CaptureSettings
import com.developer27.madeline.camera.RecorderHelper
import com.developer27.madeline.databinding.ActivityMainBinding
import com.developer27.madeline.datacollection.RecordingFiles
import com.developer27.madeline.datacollection.VideoStore
import java.util.Locale

/**
 * Data Collection mode: live preview and video recording for the dataset of the
 * YOLO26-based Finger Recognition Model.
 */
class MainActivity : AppCompatActivity(), CameraHelper.Listener {
    private lateinit var viewBinding: ActivityMainBinding
    private lateinit var cameraHelper: CameraHelper
    private lateinit var recorderHelper: RecorderHelper
    private lateinit var orientationListener: OrientationEventListener

    // Flags to track the recording state.
    private var isRecordingVideo = false
    private var isStartingVideo = false

    private var isActivityResumed = false
    private var hasAskedForCamera = false
    private var cameraPermanentlyDenied = false

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Android stops showing the dialog after repeated denials; only Settings can help then.
            cameraPermanentlyDenied = !granted &&
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            updatePermissionPanel()
            if (granted) openCameraWhenReady()
        }

    private val textureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            openCameraWhenReady()
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            cameraHelper.configureTransform()
        }

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            releaseCamera()
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screen from turning off
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        viewBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(viewBinding.root)

        cameraHelper = CameraHelper(this, viewBinding.viewFinder, this)
        recorderHelper = RecorderHelper(this, cameraHelper, VideoStore(this))

        // The screen stays in portrait, so the phone's physical rotation is tracked separately
        // to keep recordings upright when it is held sideways.
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                recorderHelper.deviceOrientation = CaptureSettings.snapOrientation(orientation)
            }
        }

        viewBinding.viewFinder.surfaceTextureListener = textureListener

        // Set up the Record Video button to trigger recording functions.
        viewBinding.startRecordingButton.setOnClickListener {
            when {
                isRecordingVideo || isStartingVideo -> stopVideoRecording()
                !cameraPermissionGranted() -> requestCameraPermission()
                else -> startVideoRecording()
            }
        }

        // Set up the Switch Camera, Options, Inference, and About buttons.
        viewBinding.switchCameraButton.setOnClickListener { switchCamera() }
        viewBinding.optionsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        viewBinding.inferenceButton.setOnClickListener {
            startActivity(Intent(this, InferenceActivity::class.java))
        }
        viewBinding.aboutButton.setOnClickListener {
            startActivity(Intent(this, AboutMadelineActivity::class.java))
        }
        viewBinding.grantPermissionButton.setOnClickListener { requestCameraPermission() }

        cameraHelper.setupZoomControls(viewBinding.zoomInButton, viewBinding.zoomOutButton)
        updateRecordingUi()
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        if (orientationListener.canDetectOrientation()) orientationListener.enable()

        updatePermissionPanel()
        if (cameraPermissionGranted()) {
            openCameraWhenReady()
        } else if (!hasAskedForCamera) {
            // Ask once on launch. Afterwards the permission panel offers to ask again.
            hasAskedForCamera = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onPause() {
        isActivityResumed = false
        orientationListener.disable()
        releaseCamera()
        super.onPause()
    }

    // ------------------------------------------------------------------------
    // Camera
    // ------------------------------------------------------------------------
    private fun openCameraWhenReady() {
        if (!isActivityResumed || !cameraPermissionGranted()) return
        // When the surface is not available yet, textureListener opens the camera once it is.
        if (viewBinding.viewFinder.isAvailable) cameraHelper.openCamera()
    }

    /** Saves any recording in progress, then lets go of the camera. */
    private fun releaseCamera() {
        if (isRecordingVideo || isStartingVideo) {
            stopVideoRecording(restorePreview = false)
        }
        cameraHelper.closeCamera()
    }

    private fun switchCamera() {
        if (!cameraPermissionGranted()) {
            requestCameraPermission()
            return
        }
        if (isRecordingVideo || isStartingVideo) {
            stopVideoRecording(restorePreview = false)
        }
        cameraHelper.switchCamera()
    }

    override fun onZoomChanged(zoom: Float) {
        viewBinding.zoomLabel.text = String.format(Locale.US, "%.1fx", zoom)
    }

    override fun onCameraLost(message: String?) {
        if (isRecordingVideo || isStartingVideo) {
            stopVideoRecording(restorePreview = false)
        }
        if (message != null) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------------------
    // Recording
    // ------------------------------------------------------------------------
    private fun startVideoRecording() {
        if (isRecordingVideo || isStartingVideo) return
        isStartingVideo = true
        viewBinding.startRecordingButton.isEnabled = false
        recorderHelper.startRecordingVideo { error ->
            isStartingVideo = false
            isRecordingVideo = error == null
            updateRecordingUi()
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun stopVideoRecording(restorePreview: Boolean = true) {
        val wasRecording = isRecordingVideo
        val savedName = recorderHelper.stopRecordingVideo(restorePreview)
        isStartingVideo = false
        isRecordingVideo = false
        updateRecordingUi()

        val feedback = when {
            savedName != null ->
                getString(R.string.video_saved, RecordingFiles.FOLDER_NAME, savedName)
            wasRecording -> getString(R.string.video_not_saved)
            else -> return
        }
        Toast.makeText(this, feedback, Toast.LENGTH_LONG).show()
    }

    /** Shows the recording status and elapsed time, and flips the record button. */
    private fun updateRecordingUi() {
        viewBinding.startRecordingButton.isEnabled = true
        viewBinding.startRecordingButton.setText(
            if (isRecordingVideo) R.string.stop_video else R.string.record_video
        )
        viewBinding.startRecordingButton.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (isRecordingVideo) R.color.red else R.color.green
        )

        viewBinding.statusDot.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (isRecordingVideo) R.color.red else R.color.white
        )
        viewBinding.statusText.setText(
            if (isRecordingVideo) R.string.status_recording else R.string.status_ready
        )
        if (isRecordingVideo) {
            viewBinding.recordingTimer.base = SystemClock.elapsedRealtime()
            viewBinding.recordingTimer.visibility = View.VISIBLE
            viewBinding.recordingTimer.start()
        } else {
            viewBinding.recordingTimer.stop()
            viewBinding.recordingTimer.visibility = View.GONE
        }
    }

    // ------------------------------------------------------------------------
    // Camera permission
    // ------------------------------------------------------------------------
    private fun requestCameraPermission() {
        if (cameraPermanentlyDenied) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                )
            )
        } else {
            hasAskedForCamera = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun updatePermissionPanel() {
        val granted = cameraPermissionGranted()
        if (granted) cameraPermanentlyDenied = false
        viewBinding.permissionPanel.visibility = if (granted) View.GONE else View.VISIBLE
        // There is nothing to zoom without a camera, and the buttons would cover the panel.
        viewBinding.zoomButtonContainer.visibility = if (granted) View.VISIBLE else View.GONE
        viewBinding.grantPermissionButton.setText(
            if (cameraPermanentlyDenied) R.string.open_app_settings else R.string.grant_camera_access
        )
    }

    private fun cameraPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }
}
