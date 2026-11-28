package com.developer27.madeline

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.developer27.madeline.camera.CameraHelper
import com.developer27.madeline.databinding.ActivityInferenceBinding
import com.developer27.madeline.inference.FingerDetection
import com.developer27.madeline.inference.FingerTracking
import com.developer27.madeline.inference.InferenceModel
import com.developer27.madeline.inference.ModelAvailability
import com.developer27.madeline.inference.Trajectory
import com.developer27.madeline.inference.TrajectoryImage
import kotlin.math.roundToInt

/**
 * Inference mode: the YOLO26-based Finger Recognition Model runs on the live preview, the
 * fingertip is outlined, and between Start Tracking and Stop Tracking its path is drawn and
 * turned into the image the ResNet-50-based Gesture Recognition Model takes.
 *
 * That second model is not trained yet, so the predicted gesture and its confidence score stay
 * empty: nothing is predicted and nothing is simulated.
 */
class InferenceActivity : AppCompatActivity(), CameraHelper.Listener, FingerTracking.Listener {
    private lateinit var binding: ActivityInferenceBinding
    private lateinit var cameraHelper: CameraHelper
    private lateinit var fingerTracking: FingerTracking

    private var fingerModelAvailable = false
    private var isActivityResumed = false
    private var hasAskedForCamera = false
    private var cameraPermanentlyDenied = false

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Android stops showing the dialog after repeated denials; only Settings can help then.
            cameraPermanentlyDenied = !granted &&
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            updatePermissionPanel()
            if (granted) startPreview()
        }

    private val textureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            startPreview()
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            cameraHelper.configureTransform()
        }

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            stopPreview()
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screen from turning off
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityInferenceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraHelper = CameraHelper(this, binding.viewFinder, this)
        fingerTracking = FingerTracking(
            this,
            binding.viewFinder,
            binding.fingerOverlay,
            // The preview keeps its last frame after the camera closes; only a live one is looked at.
            { if (cameraHelper.cameraDevice != null) cameraHelper.uprightFrameSize() else null },
            this
        )
        binding.viewFinder.surfaceTextureListener = textureListener

        fingerModelAvailable = ModelAvailability.isAvailable(this, InferenceModel.FINGER_RECOGNITION)
        binding.fingerModelName.text = InferenceModel.FINGER_RECOGNITION.displayName
        binding.fingerModelStatus.setText(availabilityText(fingerModelAvailable))
        binding.gestureModelName.text = InferenceModel.GESTURE_RECOGNITION.displayName
        binding.gestureModelStatus.setText(
            availabilityText(ModelAvailability.isAvailable(this, InferenceModel.GESTURE_RECOGNITION))
        )
        if (!fingerModelAvailable) binding.detectionStatus.setText(R.string.model_not_available)

        binding.startTrackingButton.setOnClickListener { startTracking() }
        binding.stopTrackingButton.setOnClickListener { stopTracking() }
        binding.switchCameraButton.setOnClickListener { switchCamera() }
        binding.grantPermissionButton.setOnClickListener { requestCameraPermission() }
        updateTrackingButtons()
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        updatePermissionPanel()
        if (cameraPermissionGranted()) {
            startPreview()
        } else if (!hasAskedForCamera) {
            // Ask once on opening. Afterwards the permission panel offers to ask again.
            hasAskedForCamera = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onPause() {
        isActivityResumed = false
        stopPreview()
        super.onPause()
    }

    // ------------------------------------------------------------------------
    // Camera and finger detection
    // ------------------------------------------------------------------------
    private fun startPreview() {
        if (!isActivityResumed || !cameraPermissionGranted()) return
        // When the surface is not available yet, textureListener comes back here once it is.
        if (!binding.viewFinder.isAvailable) return
        cameraHelper.openCamera()
        if (fingerModelAvailable && !fingerTracking.isRunning) {
            binding.detectionStatus.setText(R.string.finger_model_loading)
            fingerTracking.start()
        }
    }

    /** Ends a trajectory in progress, stops the model and lets go of the camera. */
    private fun stopPreview() {
        if (fingerTracking.isTracking) stopTracking()
        fingerTracking.stop()
        cameraHelper.closeCamera()
        showDetection(null, ready = false)
        updateTrackingButtons()
    }

    private fun switchCamera() {
        if (!cameraPermissionGranted()) {
            requestCameraPermission()
            return
        }
        if (fingerTracking.isTracking) stopTracking()
        cameraHelper.switchCamera()
    }

    override fun onZoomChanged(zoom: Float) {}

    override fun onCameraLost(message: String?) {
        if (fingerTracking.isTracking) stopTracking()
        if (message != null) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onFingerResult(detection: FingerDetection?, milliseconds: Long) {
        showDetection(detection, ready = true, milliseconds = milliseconds)
        // The first answer of the model is what makes Start Tracking available.
        if (!binding.startTrackingButton.isEnabled && !fingerTracking.isTracking) updateTrackingButtons()
    }

    override fun onFingerModelError(message: String) {
        binding.detectionStatus.text = getString(R.string.finger_model_error, message)
        setDotColor(R.color.red)
        updateTrackingButtons()
    }

    /** What the model sees in the preview and, once it has answered, how long one frame takes it. */
    private fun showDetection(detection: FingerDetection?, ready: Boolean, milliseconds: Long = 0L) {
        if (!fingerModelAvailable) return
        if (!ready) {
            binding.detectionStatus.setText(R.string.finger_model_loading)
            setDotColor(R.color.white)
            return
        }
        val seen = if (detection != null) {
            getString(R.string.finger_detected, (detection.confidence * 100).roundToInt())
        } else {
            getString(R.string.finger_not_detected)
        }
        binding.detectionStatus.text = getString(R.string.status_with_model_time, seen, milliseconds.toInt())
        setDotColor(if (detection != null) R.color.yellow else R.color.white)
    }

    private fun setDotColor(color: Int) {
        binding.statusDot.backgroundTintList = ContextCompat.getColorStateList(this, color)
    }

    // ------------------------------------------------------------------------
    // Tracking
    // ------------------------------------------------------------------------
    private fun startTracking() {
        if (!fingerTracking.startTracking()) {
            Toast.makeText(this, R.string.finger_model_not_ready, Toast.LENGTH_SHORT).show()
            return
        }
        binding.trajectoryImage.setImageDrawable(null)
        binding.trajectorySummary.setText(R.string.trajectory_tracking)
        updateTrackingButtons()
    }

    private fun stopTracking() {
        val trajectory = fingerTracking.stopTracking()
        updateTrackingButtons()
        if (trajectory != null) showTrajectory(trajectory)
    }

    /**
     * Shows the trajectory as the image the Gesture Recognition Model takes. That model is not
     * available, so no gesture is predicted from it.
     */
    private fun showTrajectory(trajectory: Trajectory) {
        if (trajectory.points.isEmpty()) {
            binding.trajectoryImage.setImageDrawable(null)
            binding.trajectorySummary.setText(R.string.trajectory_empty)
            return
        }
        // Drawn without smoothing, so the 224 x 224 image is seen pixel for pixel.
        val image = BitmapDrawable(resources, TrajectoryImage.encode(trajectory)).apply {
            isFilterBitmap = false
        }
        binding.trajectoryImage.setImageDrawable(image)
        binding.trajectorySummary.text = getString(
            R.string.trajectory_summary,
            trajectory.points.size,
            trajectory.durationNanos / 1_000_000_000.0
        )
    }

    /** Start Tracking works once the model has answered; Stop Tracking while a trajectory is tracked. */
    private fun updateTrackingButtons() {
        val tracking = fingerTracking.isTracking
        setEnabled(binding.startTrackingButton, fingerTracking.isReady && !tracking)
        setEnabled(binding.stopTrackingButton, tracking)
    }

    private fun setEnabled(button: View, enabled: Boolean) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else 0.6f
    }

    private fun availabilityText(available: Boolean): Int =
        if (available) R.string.model_available else R.string.model_not_available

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
        binding.permissionPanel.visibility = if (granted) View.GONE else View.VISIBLE
        binding.grantPermissionButton.setText(
            if (cameraPermanentlyDenied) R.string.open_app_settings else R.string.grant_camera_access
        )
    }

    private fun cameraPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }
}
