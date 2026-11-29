package com.developer27.madeline

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.developer27.madeline.camera.CameraHelper
import com.developer27.madeline.databinding.ActivityInferenceBinding
import com.developer27.madeline.inference.AirWriting
import com.developer27.madeline.inference.FingerDetection
import com.developer27.madeline.inference.FingerTracking
import com.developer27.madeline.inference.HandwritingRecognition
import com.developer27.madeline.inference.InferenceModel
import com.developer27.madeline.inference.ModelAvailability
import com.developer27.madeline.inference.Trajectory
import com.developer27.madeline.inference.AppTrigger
import com.developer27.madeline.inference.TriggerAction
import com.developer27.madeline.inference.WritingTrigger
import com.developer27.madeline.trigger.AppTriggers
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Inference mode, the mode the app opens with unless Options says otherwise: the YOLO26-based
 * Finger Recognition Model runs on the live preview, the fingertip is outlined, and between
 * Start Tracking and Stop Tracking its path is drawn over the preview. Stop Tracking takes
 * the path off the preview again.
 *
 * The screen is laid out and used as Xamera is, which follows RoFin. What the finger draws
 * between Start Tracking and Stop Tracking is read as one letter or digit by the Handwriting
 * Recognition Model and shown as the prediction. Between Start Writing and Stop Writing the
 * predictions are added to one another, and Stop Writing sets off the trigger. The triggers
 * are the user's own, defined under Options: a text such as C, MES or 1MG and the app it
 * opens. A written number that is no trigger can be called, as in Xamera: the writer is asked
 * first, and the call is then made in the phone app, not by this one. C clears the prediction.
 *
 * Two things differ from Xamera. There is no switch between letters and digits: the model
 * decides which of the two was drawn. And there is an option, the one switch under the
 * preview, for several letters or digits: with it every Start Tracking / Stop Tracking adds
 * what was drawn to the prediction, also outside Start Writing and Stop Writing, and one
 * trajectory may itself hold several.
 *
 * Classifying the trajectory as a gesture is not part of this screen: the ResNet-50-based
 * Gesture Recognition Model is not trained yet, and nothing is predicted or simulated for it.
 */
class InferenceActivity : AppCompatActivity(), CameraHelper.Listener, FingerTracking.Listener {
    private lateinit var binding: ActivityInferenceBinding
    private lateinit var cameraHelper: CameraHelper
    internal lateinit var fingerTracking: FingerTracking
        private set
    private lateinit var handwriting: HandwritingRecognition

    // The prediction: what the last trajectory was read as or, between Start Writing and
    // Stop Writing, everything written so far. Empty while there is no prediction yet.
    internal var writtenText = ""
        private set

    // Between Start Writing and Stop Writing.
    internal var isWriting = false
        private set

    // A reading is added to the text instead of taking its place: between Start Writing and
    // Stop Writing, and whenever several letters or digits are allowed.
    private val addsToText: Boolean
        get() = isWriting || binding.severalCharactersSwitch.isChecked

    // The question Stop Writing asks, to call a number or to choose an app, while it is on the screen.
    internal var triggerDialog: AlertDialog? = null
        private set

    // Counts the times the written text was cleared, so a reading from before is dropped.
    private var writingGeneration = 0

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
        handwriting = HandwritingRecognition()

        fingerModelAvailable = ModelAvailability.isAvailable(this, InferenceModel.FINGER_RECOGNITION)
        if (!fingerModelAvailable) binding.detectionStatus.setText(R.string.model_not_available)

        binding.trackingButton.setOnClickListener {
            if (fingerTracking.isTracking) stopTracking(read = true) else startTracking()
        }
        binding.startWritingButton.setOnClickListener { toggleWriting() }
        binding.clearPredictionButton.setOnClickListener { clearPrediction() }
        binding.deleteCharacterButton.setOnClickListener {
            writtenText = writtenText.dropLast(1).trimEnd()
            showWrittenText()
        }
        val preferences = PreferenceManager.getDefaultSharedPreferences(this)
        binding.severalCharactersSwitch.isChecked = preferences.getBoolean(PREF_SEVERAL_CHARACTERS, false)
        binding.severalCharactersSwitch.setOnCheckedChangeListener { _, several ->
            preferences.edit().putBoolean(PREF_SEVERAL_CHARACTERS, several).apply()
            showWrittenText()
        }
        writtenText = savedInstanceState?.getString(STATE_WRITTEN_TEXT).orEmpty()
        isWriting = savedInstanceState?.getBoolean(STATE_WRITING) ?: false
        showWrittenText()
        binding.switchCameraButton.setOnClickListener { switchCamera() }
        // Options is also where the app is switched to Data Collection mode.
        binding.optionsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.aboutButton.setOnClickListener {
            startActivity(Intent(this, AboutMadelineActivity::class.java))
        }
        binding.grantPermissionButton.setOnClickListener { requestCameraPermission() }
        cameraHelper.setupZoomControls(binding.zoomInButton, binding.zoomOutButton)
        updateTrackingButtons()
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        updatePermissionPanel()
        // Looks for the handwriting model, and downloads it when it is not on the phone yet.
        // After a download that failed, coming back to this screen tries again.
        handwriting.prepare(::showHandwritingModel)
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_WRITTEN_TEXT, writtenText)
        outState.putBoolean(STATE_WRITING, isWriting)
    }

    override fun onDestroy() {
        triggerDialog?.dismiss()
        triggerDialog = null
        handwriting.close()
        super.onDestroy()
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

    override fun onZoomChanged(zoom: Float) {
        binding.zoomLabel.text = String.format(Locale.US, "%.1fx", zoom)
    }

    override fun onCameraLost(message: String?) {
        if (fingerTracking.isTracking) stopTracking()
        if (message != null) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onFingerResult(detection: FingerDetection?, milliseconds: Long) {
        showDetection(detection, ready = true, milliseconds = milliseconds)
        // The first answer of the model is what makes Start Tracking available.
        if (!binding.trackingButton.isEnabled && !fingerTracking.isTracking) updateTrackingButtons()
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
        updateTrackingButtons()
    }

    /**
     * Ends the trajectory. With [read] it is read as air writing; without, it was cut short
     * (the camera was switched or lost, C was tapped, or the app left) and is not read.
     */
    private fun stopTracking(read: Boolean = false) {
        val trajectory = fingerTracking.stopTracking()
        // As in Xamera, the path is on the preview only while it is being drawn.
        fingerTracking.clearTrajectory()
        updateTrackingButtons()
        if (trajectory != null && read) readWriting(trajectory)
    }

    // ------------------------------------------------------------------------
    // Air writing
    // ------------------------------------------------------------------------
    /**
     * Start Writing begins a text the predictions are added to. Stop Writing ends it and asks
     * what to do with what was written.
     */
    private fun toggleWriting() {
        if (fingerTracking.isTracking) {
            Toast.makeText(this, R.string.stop_tracking_before_writing, Toast.LENGTH_SHORT).show()
            return
        }
        // A reading still on its way belongs to what came before this tap.
        writingGeneration++
        if (!isWriting) {
            isWriting = true
            writtenText = ""
            showWrittenText()
        } else {
            isWriting = false
            showWrittenText()
            setOffTrigger()
        }
    }

    /**
     * C clears the screen, as in Xamera: it ends the trajectory and the writing in progress,
     * the drawn path leaves the preview with it, and there is no prediction again.
     */
    private fun clearPrediction() {
        if (fingerTracking.isTracking) stopTracking()
        writingGeneration++
        isWriting = false
        writtenText = ""
        showWrittenText()
    }

    /**
     * Reads the trajectory as one letter or digit, or as several with the option switched on.
     * The model decides whether it is a letter or a digit.
     */
    private fun readWriting(trajectory: Trajectory) {
        if (trajectory.points.isEmpty()) {
            Toast.makeText(this, R.string.trajectory_empty, Toast.LENGTH_SHORT).show()
            takeReading(null)
            return
        }
        if (handwriting.state != HandwritingRecognition.State.READY) {
            Toast.makeText(this, R.string.handwriting_model_not_ready, Toast.LENGTH_LONG).show()
            handwriting.prepare(::showHandwritingModel)
            takeReading(null)
            return
        }
        val generation = writingGeneration
        val several = binding.severalCharactersSwitch.isChecked
        val notRead = if (several) R.string.writing_not_read_several else R.string.writing_not_read
        if (!AirWriting.moved(trajectory)) {
            // A finger held still: the model would still read something into the dot.
            Toast.makeText(this, notRead, Toast.LENGTH_SHORT).show()
            takeReading(null)
            return
        }
        // A reading that is added to the text is read knowing that text: a circle after HELL is an O.
        handwriting.recognize(trajectory, if (addsToText) writtenText else "") { readings ->
            // Cleared, or writing started or stopped, in the meantime: this reading came too late.
            if (generation != writingGeneration) return@recognize
            val written = AirWriting.written(readings, several)
            if (written == null) Toast.makeText(this, notRead, Toast.LENGTH_SHORT).show()
            takeReading(written)
        }
    }

    /**
     * What one trajectory was read as, or null when it could not be read. Between Start
     * Writing and Stop Writing, and whenever several letters or digits are allowed, a reading
     * is added to the text and a failed one changes nothing. Otherwise the reading is the
     * prediction, and a failed one leaves none.
     */
    internal fun takeReading(written: String?) {
        writtenText = AirWriting.after(writtenText, written, addsToText)
        showWrittenText()
    }

    /** The prediction, the Start Writing / Stop Writing button, and what to draw while there is nothing yet. */
    private fun showWrittenText() {
        val empty = writtenText.isEmpty()
        // While writing, an empty text is just that. Otherwise it says that nothing was read yet.
        binding.predictedText.text = if (empty) getString(R.string.no_prediction_yet) else writtenText
        binding.predictedText.visibility = if (empty && isWriting) View.GONE else View.VISIBLE
        binding.predictedText.textSize = if (empty) 22f else 26f
        binding.writingHint.visibility = if (empty) View.VISIBLE else View.GONE
        // Until the handwriting model is on the phone, that is what the writer has to know.
        binding.writingHint.setText(
            when (handwriting.state) {
                HandwritingRecognition.State.DOWNLOADING -> R.string.handwriting_model_downloading
                HandwritingRecognition.State.FAILED -> R.string.handwriting_model_failed
                else ->
                    if (binding.severalCharactersSwitch.isChecked) R.string.air_writing_hint_several
                    else R.string.air_writing_hint
            }
        )
        // Taking back the last letter or digit makes sense in a text, not for one prediction.
        binding.deleteCharacterButton.visibility = if (addsToText && !empty) View.VISIBLE else View.GONE
        binding.startWritingButton.setText(if (isWriting) R.string.stop_writing else R.string.start_writing)
        binding.startWritingButton.backgroundTintList =
            ContextCompat.getColorStateList(this, if (isWriting) R.color.red else R.color.green)
    }

    // ------------------------------------------------------------------------
    // Trigger
    // ------------------------------------------------------------------------
    /**
     * Stop Writing sets off the trigger. A text the user defined as a trigger opens its app
     * at once. A number that is no trigger can be called, as in Xamera, and for any other text
     * an app can be chosen; both are asked first. Nothing written, nothing happens.
     */
    private fun setOffTrigger() {
        when (val action = WritingTrigger.actionFor(writtenText, AppTriggers.load(this)) ?: return) {
            is TriggerAction.OpenApp -> open(action.trigger)
            is TriggerAction.CallNumber ->
                ask(R.string.trigger_call, getString(R.string.trigger_call_question, action.number)) {
                    call(action.number)
                }
            is TriggerAction.Undefined ->
                if (action.text.length > WritingTrigger.MAX_LENGTH) {
                    val tooLong = getString(R.string.trigger_too_long, action.text, WritingTrigger.MAX_LENGTH)
                    Toast.makeText(this, tooLong, Toast.LENGTH_LONG).show()
                } else {
                    ask(R.string.trigger_undefined, getString(R.string.trigger_undefined_question, action.text)) {
                        defineTrigger(action.text)
                    }
                }
        }
    }

    /** Asks [question] and does [onYes] on Yes. No leaves the written text as it is. */
    private fun ask(title: Int, question: String, onYes: () -> Unit) {
        triggerDialog?.dismiss()
        triggerDialog = MaterialAlertDialogBuilder(this)
            .setBackground(ContextCompat.getDrawable(this, R.drawable.dialog_background))
            .setTitle(title)
            .setMessage(question)
            .setPositiveButton(R.string.yes) { _, _ -> onYes() }
            // Xamera opens its 3D view of the writing here. Madeline has none: the text stays.
            .setNegativeButton(R.string.no, null)
            .setOnDismissListener { triggerDialog = null }
            .show()
    }

    /**
     * Opens the app of [trigger], as the launcher would. Once it is open there is no
     * prediction again. An app that has left the phone opens nothing, and the text stays.
     */
    private fun open(trigger: AppTrigger) {
        val opened = AppTriggers.launchIntents(this, trigger).any { intent ->
            try {
                startActivity(intent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
        if (!opened) {
            val missing = getString(R.string.trigger_app_missing, trigger.appName, trigger.text)
            Toast.makeText(this, missing, Toast.LENGTH_LONG).show()
            return
        }
        val opening = getString(R.string.trigger_opening, trigger.text, trigger.appName)
        Toast.makeText(this, opening, Toast.LENGTH_SHORT).show()
        forgetWrittenText()
    }

    /**
     * Hands the written number to the phone app, ready to be called. The call is started
     * there, by the writer. Once handed over there is no prediction again, as in Xamera.
     */
    private fun call(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.trigger_no_app, Toast.LENGTH_LONG).show()
            return
        }
        forgetWrittenText()
    }

    /** Opens the Triggers screen to choose the app that writing [text] opens. The text stays. */
    private fun defineTrigger(text: String) {
        startActivity(Intent(this, TriggersActivity::class.java).putExtra(TriggersActivity.EXTRA_TEXT, text))
    }

    private fun forgetWrittenText() {
        writingGeneration++
        writtenText = ""
        showWrittenText()
    }

    /** The handwriting model is looked for, downloaded, there, or missing: the hint under the prediction says which. */
    private fun showHandwritingModel(@Suppress("UNUSED_PARAMETER") state: HandwritingRecognition.State) {
        showWrittenText()
    }

    /** One button, as in Xamera: Start Tracking once the model has answered, Stop Tracking while a trajectory is tracked. */
    private fun updateTrackingButtons() {
        val tracking = fingerTracking.isTracking
        binding.trackingButton.setText(if (tracking) R.string.stop_tracking else R.string.start_tracking)
        binding.trackingButton.backgroundTintList =
            ContextCompat.getColorStateList(this, if (tracking) R.color.red else R.color.blue)
        setEnabled(binding.trackingButton, tracking || fingerTracking.isReady)
    }

    private fun setEnabled(button: View, enabled: Boolean) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else 0.6f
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
        binding.permissionPanel.visibility = if (granted) View.GONE else View.VISIBLE
        binding.grantPermissionButton.setText(
            if (cameraPermanentlyDenied) R.string.open_app_settings else R.string.grant_camera_access
        )
    }

    private fun cameraPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        const val PREF_SEVERAL_CHARACTERS = "air_writing_several_characters"
        const val STATE_WRITTEN_TEXT = "written_text"
        const val STATE_WRITING = "writing"
    }
}
