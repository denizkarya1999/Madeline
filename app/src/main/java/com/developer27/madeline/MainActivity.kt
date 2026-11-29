package com.developer27.madeline

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.OrientationEventListener
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.developer27.madeline.camera.CameraHelper
import com.developer27.madeline.camera.CaptureSettings
import com.developer27.madeline.camera.RecorderHelper
import com.developer27.madeline.databinding.ActivityMainBinding
import com.developer27.madeline.datacollection.RecordingFiles
import com.developer27.madeline.datacollection.TrajectoryFiles
import com.developer27.madeline.datacollection.TrajectoryStore
import com.developer27.madeline.datacollection.VideoStore
import com.developer27.madeline.inference.FingerDetection
import com.developer27.madeline.inference.FingerTracking
import com.developer27.madeline.inference.TrajectoryImage
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Data Collection mode, for one kind of data at a time:
 *  - videos for the dataset of the YOLO26-based Finger Recognition Model, or
 *  - finger trajectories of gestures. The Finger Recognition Model follows the fingertip in
 *    the preview, and what it draws between Start Tracking and Stop Tracking is saved under
 *    the chosen gesture label.
 */
class MainActivity : AppCompatActivity(), CameraHelper.Listener, FingerTracking.Listener {
    private lateinit var viewBinding: ActivityMainBinding
    private lateinit var cameraHelper: CameraHelper
    private lateinit var recorderHelper: RecorderHelper
    private lateinit var orientationListener: OrientationEventListener
    private lateinit var fingerTracking: FingerTracking
    private lateinit var trajectoryStore: TrajectoryStore

    // What is being collected: finger videos (false) or gesture trajectories (true).
    private var collectingGestures = false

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
        // What the handwriting library of versions 1.3 and 1.4 left in the app's storage.
        FormerHandwritingModel.removeInBackground(this)
        // The launcher starts this screen, the Data Collection mode. The app opens with the
        // mode chosen in Options, which is Inference unless the user chose this one.
        val mode = AppMode.current(this)
        if (mode != AppMode.DATA_COLLECTION) {
            startActivity(Intent(this, mode.screen))
            finish()
            return
        }
        // Prevent screen from turning off
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        viewBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(viewBinding.root)

        cameraHelper = CameraHelper(this, viewBinding.viewFinder, this)
        recorderHelper = RecorderHelper(this, cameraHelper, VideoStore(this))
        trajectoryStore = TrajectoryStore(this)
        fingerTracking = FingerTracking(
            this,
            viewBinding.viewFinder,
            viewBinding.fingerOverlay,
            // The preview keeps its last frame after the camera closes; only a live one is looked at.
            { if (cameraHelper.cameraDevice != null) cameraHelper.uprightFrameSize() else null },
            this
        )
        collectingGestures = savedInstanceState?.getBoolean(STATE_COLLECTING_GESTURES) ?: false

        // The screen stays in portrait, so the phone's physical rotation is tracked separately
        // to keep recordings upright when it is held sideways.
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                recorderHelper.deviceOrientation = CaptureSettings.snapOrientation(orientation)
            }
        }

        viewBinding.viewFinder.surfaceTextureListener = textureListener

        // The large button records a video or tracks a trajectory, whichever is being collected.
        viewBinding.startRecordingButton.setOnClickListener {
            when {
                isRecordingVideo || isStartingVideo -> stopVideoRecording()
                fingerTracking.isTracking -> stopTracking()
                !cameraPermissionGranted() -> requestCameraPermission()
                collectingGestures -> startTracking()
                else -> startVideoRecording()
            }
        }
        viewBinding.collectionModeButton.setOnClickListener { setCollectingGestures(!collectingGestures) }
        viewBinding.gestureLabelButton.setOnClickListener { askForGestureLabel() }

        // Set up the Switch Camera, Options, and About buttons.
        viewBinding.switchCameraButton.setOnClickListener { switchCamera() }
        viewBinding.optionsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        viewBinding.aboutButton.setOnClickListener {
            startActivity(Intent(this, AboutMadelineActivity::class.java))
        }
        viewBinding.grantPermissionButton.setOnClickListener { requestCameraPermission() }

        cameraHelper.setupZoomControls(viewBinding.zoomInButton, viewBinding.zoomOutButton)
        showGestureLabel()
        updateCollectionUi()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_COLLECTING_GESTURES, collectingGestures)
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
        if (!viewBinding.viewFinder.isAvailable) return
        cameraHelper.openCamera()
        updateFingerDetection()
    }

    /** Saves any recording or trajectory in progress, then lets go of the camera. */
    private fun releaseCamera() {
        finishCollecting()
        fingerTracking.stop()
        cameraHelper.closeCamera()
    }

    private fun switchCamera() {
        if (!cameraPermissionGranted()) {
            requestCameraPermission()
            return
        }
        finishCollecting()
        cameraHelper.switchCamera()
    }

    /** Saves the video being recorded or the trajectory being tracked, if there is one. */
    private fun finishCollecting() {
        if (isRecordingVideo || isStartingVideo) {
            stopVideoRecording(restorePreview = false)
        }
        if (fingerTracking.isTracking) stopTracking()
    }

    override fun onZoomChanged(zoom: Float) {
        viewBinding.zoomLabel.text = String.format(Locale.US, "%.1fx", zoom)
    }

    override fun onCameraLost(message: String?) {
        finishCollecting()
        if (message != null) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    // ------------------------------------------------------------------------
    // What is collected
    // ------------------------------------------------------------------------
    private fun setCollectingGestures(gestures: Boolean) {
        if (collectingGestures == gestures || isCollecting()) return
        collectingGestures = gestures
        updateFingerDetection()
        updateCollectionUi()
    }

    private fun isCollecting(): Boolean = isRecordingVideo || isStartingVideo || fingerTracking.isTracking

    /** The Finger Recognition Model runs on the preview only while gesture data is collected. */
    private fun updateFingerDetection() {
        val wanted = collectingGestures && isActivityResumed && cameraPermissionGranted()
        if (wanted && !fingerTracking.isRunning) {
            viewBinding.detectionStatus.setText(R.string.finger_model_loading)
            fingerTracking.start()
        } else if (!wanted && fingerTracking.isRunning) {
            fingerTracking.stop()
        }
    }

    // ------------------------------------------------------------------------
    // Recording (finger videos)
    // ------------------------------------------------------------------------
    private fun startVideoRecording() {
        if (isRecordingVideo || isStartingVideo) return
        isStartingVideo = true
        viewBinding.startRecordingButton.isEnabled = false
        recorderHelper.startRecordingVideo { error ->
            isStartingVideo = false
            isRecordingVideo = error == null
            updateCollectionUi()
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
        updateCollectionUi()

        val feedback = when {
            savedName != null ->
                getString(R.string.video_saved, RecordingFiles.FOLDER_NAME, savedName)
            wasRecording -> getString(R.string.video_not_saved)
            else -> return
        }
        Toast.makeText(this, feedback, Toast.LENGTH_LONG).show()
    }

    // ------------------------------------------------------------------------
    // Tracking (gesture trajectories)
    // ------------------------------------------------------------------------
    private fun startTracking() {
        if (!fingerTracking.startTracking()) {
            Toast.makeText(this, R.string.finger_model_not_ready, Toast.LENGTH_SHORT).show()
            return
        }
        updateCollectionUi()
    }

    /** Ends the trajectory and saves it under the current gesture label. */
    private fun stopTracking() {
        val trajectory = fingerTracking.stopTracking()
        updateCollectionUi()
        if (trajectory == null) return

        val feedback = if (trajectory.points.size < TrajectoryFiles.MIN_POINTS) {
            getString(R.string.trajectory_not_saved)
        } else {
            val label = gestureLabel()
            try {
                trajectoryStore.save(label, TrajectoryImage.encode(trajectory), trajectory)
                // A toast shows two lines, so it names the folder and leaves the long file name out.
                getString(R.string.trajectory_saved, "${TrajectoryFiles.FOLDER_NAME}/$label")
            } catch (_: IOException) {
                getString(R.string.trajectory_save_failed)
            }
        }
        Toast.makeText(this, feedback, Toast.LENGTH_LONG).show()
    }

    override fun onFingerResult(detection: FingerDetection?, milliseconds: Long) {
        viewBinding.detectionStatus.text = if (detection != null) {
            getString(R.string.finger_detected, (detection.confidence * 100).roundToInt())
        } else {
            getString(R.string.finger_not_detected)
        }
    }

    override fun onFingerModelError(message: String) {
        viewBinding.detectionStatus.text = getString(R.string.finger_model_error, message)
        updateCollectionUi()
    }

    // ------------------------------------------------------------------------
    // Gesture label
    // ------------------------------------------------------------------------
    private fun gestureLabel(): String {
        val stored = PreferenceManager.getDefaultSharedPreferences(this).getString(PREF_GESTURE_LABEL, null)
        return TrajectoryFiles.cleanLabel(stored.orEmpty())
    }

    private fun showGestureLabel() {
        viewBinding.gestureLabelButton.text = getString(R.string.gesture_label, gestureLabel())
    }

    /** Asks for the name of the gesture the next trajectories belong to. */
    private fun askForGestureLabel() {
        if (fingerTracking.isTracking) return
        val current = gestureLabel()
        // The text field is made with the dialog's own colours: maize on blue.
        val builder = MaterialAlertDialogBuilder(this)
        val maize = ContextCompat.getColor(this, R.color.yellow)
        val input = AppCompatEditText(builder.context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
            setHint(R.string.gesture_label_hint)
            setTextColor(maize)
            setHintTextColor(ContextCompat.getColor(context, R.color.dialogHint))
            backgroundTintList = ColorStateList.valueOf(maize)
            if (current != TrajectoryFiles.DEFAULT_LABEL) {
                setText(current)
                setSelection(current.length)
            }
        }
        val margin = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 24f, resources.displayMetrics
        ).toInt()
        val container = FrameLayout(this).apply {
            setPadding(margin, 0, margin, 0)
            addView(input)
        }
        builder
            .setBackground(ContextCompat.getDrawable(this, R.drawable.dialog_background))
            .setTitle(R.string.gesture_label_dialog_title)
            .setMessage(R.string.gesture_label_dialog_message)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                PreferenceManager.getDefaultSharedPreferences(this).edit()
                    .putString(PREF_GESTURE_LABEL, TrajectoryFiles.cleanLabel(input.text.toString()))
                    .apply()
                showGestureLabel()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------------
    // Screen state
    // ------------------------------------------------------------------------
    /**
     * Shows what is being collected, whether a video or a trajectory is in progress and for how
     * long, and flips the large button.
     */
    private fun updateCollectionUi() {
        val tracking = fingerTracking.isTracking
        val active = isRecordingVideo || tracking

        viewBinding.modeLabel.setText(
            if (collectingGestures) R.string.mode_gesture_collection else R.string.mode_data_collection
        )

        viewBinding.startRecordingButton.isEnabled = true
        viewBinding.startRecordingButton.setText(
            when {
                isRecordingVideo -> R.string.stop_video
                tracking -> R.string.stop_tracking
                collectingGestures -> R.string.start_tracking
                else -> R.string.record_video
            }
        )
        viewBinding.startRecordingButton.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (active) R.color.red else R.color.green
        )

        // What is collected cannot change in the middle of a video or a trajectory.
        viewBinding.collectionModeButton.isEnabled = !active
        viewBinding.collectionModeButton.alpha = if (active) 0.6f else 1f
        viewBinding.collectionModeButton.setText(
            if (collectingGestures) R.string.collect_finger_videos else R.string.collect_gesture_data
        )
        viewBinding.collectionModeButton.contentDescription = getString(
            if (collectingGestures) {
                R.string.collect_finger_videos_description
            } else {
                R.string.collect_gesture_data_description
            }
        )

        val gestureViews = if (collectingGestures) View.VISIBLE else View.GONE
        viewBinding.fingerOverlay.visibility = gestureViews
        viewBinding.detectionStatus.visibility = gestureViews
        viewBinding.gestureLabelButton.visibility = gestureViews
        viewBinding.gestureLabelButton.isEnabled = !tracking
        viewBinding.gestureLabelButton.alpha = if (tracking) 0.6f else 1f

        viewBinding.statusDot.backgroundTintList = ContextCompat.getColorStateList(
            this,
            if (active) R.color.red else R.color.white
        )
        viewBinding.statusText.setText(
            when {
                isRecordingVideo -> R.string.status_recording
                tracking -> R.string.status_tracking
                else -> R.string.status_ready
            }
        )
        if (active) {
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

    private companion object {
        const val STATE_COLLECTING_GESTURES = "collecting_gestures"
        const val PREF_GESTURE_LABEL = "gesture_label"
    }
}
