package com.developer27.madeline

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import com.developer27.madeline.databinding.ActivityLocalFingerInferenceBinding
import com.developer27.madeline.datacollection.RecordingFiles
import com.developer27.madeline.inference.FingerDetection
import com.developer27.madeline.inference.FingerRecognition
import com.developer27.madeline.inference.LocalVideoDetection
import com.developer27.madeline.inference.ModelWorker
import com.developer27.madeline.localfile.ChooseLocalFile
import com.developer27.madeline.localfile.LocalFiles
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Local File Inference for the YOLO26-based Finger Recognition Model, opened from Options:
 * the model looks for the fingertip in an image or a video of this phone, as it does in the
 * live preview of Inference mode.
 *
 * An image is shown with the fingertip box drawn over it. A video is gone through from its
 * first frame to its last, a frame every [LocalVideoDetection.STEP_MS], each shown with its box
 * as the model answers, and at the end the screen says in how many of the frames a finger was
 * found. Nothing is saved and the file is not changed.
 */
class LocalFingerInferenceActivity : AppCompatActivity() {
    /** What the screen shows of the file chosen last, once the model is through with it. */
    internal sealed class Shown {
        data class Image(val detection: FingerDetection?, val width: Int, val height: Int) : Shown()
        data class Video(val frames: Int, val withFinger: Int, val finished: Boolean) : Shown()
        data class Failed(val message: String) : Shown()
    }

    private lateinit var binding: ActivityLocalFingerInferenceBinding
    private val handler = Handler(Looper.getMainLooper())

    internal var shown: Shown? = null
        private set

    // Counts the files chosen, so what the model says of an earlier one is dropped.
    private var generation = 0

    // The video being looked at, and what was found in it so far.
    private var video: LocalVideoDetection? = null
    private var videoName = ""
    private var frames = 0
    private var framesWithFinger = 0
    private var modelMilliseconds = 0L

    private val imageChooser = registerForActivityResult(ChooseLocalFile()) { uri ->
        if (uri != null) openImage(uri)
    }
    private val videoChooser = registerForActivityResult(ChooseLocalFile(RecordingFiles.RELATIVE_DIRECTORY)) { uri ->
        if (uri != null) openVideo(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLocalFingerInferenceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.emptyHint.text = getString(R.string.local_finger_hint, RecordingFiles.RELATIVE_DIRECTORY)
        binding.chooseImageButton.setOnClickListener { choose(imageChooser, "image/*") }
        binding.chooseVideoButton.setOnClickListener { choose(videoChooser, "video/*") }
        binding.stopButton.setOnClickListener { stopVideo() }
    }

    override fun onStop() {
        super.onStop()
        // Nobody is watching: the rest of the video is left alone.
        stopVideo()
    }

    private fun choose(chooser: ActivityResultLauncher<Array<String>>, type: String) {
        try {
            chooser.launch(arrayOf(type))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.local_no_picker, Toast.LENGTH_LONG).show()
        }
    }

    /** Looks for the fingertip in the image [uri]. */
    internal fun openImage(uri: Uri) {
        stopVideo()
        val run = ++generation
        val name = LocalFiles.name(contentResolver, uri)
        showWorking(name)
        ModelWorker.execute {
            var picture: Bitmap? = null
            var found: FingerDetection? = null
            var milliseconds = 0L
            var failure: String? = null
            try {
                picture = LocalFiles.picture(contentResolver, uri)
                FingerRecognition.load(applicationContext)
                val started = SystemClock.elapsedRealtime()
                found = FingerRecognition.detect(picture)
                milliseconds = SystemClock.elapsedRealtime() - started
            } catch (error: Throwable) {
                failure = error.message ?: error.javaClass.simpleName
            }
            handler.post {
                if (run != generation || isDestroyed) return@post
                binding.working.visibility = View.GONE
                if (picture == null || failure != null) {
                    showFailure(name, failure.orEmpty())
                    return@post
                }
                showPicture(picture, found)
                binding.resultTitle.text = detectionText(found)
                binding.resultDetail.text =
                    getString(R.string.local_image_detail, name, picture.width, picture.height, milliseconds.toInt())
                shown = Shown.Image(found, picture.width, picture.height)
            }
        }
    }

    /** Goes through the video [uri] and looks for the fingertip in its frames. */
    internal fun openVideo(uri: Uri) {
        stopVideo()
        val run = ++generation
        videoName = LocalFiles.name(contentResolver, uri)
        frames = 0
        framesWithFinger = 0
        modelMilliseconds = 0L
        showWorking(videoName)
        showVideoRunning(true)
        video = LocalVideoDetection(this, uri) { event ->
            if (run == generation && !isDestroyed) onVideoEvent(event)
        }.also { it.start() }
    }

    private fun onVideoEvent(event: LocalVideoDetection.Event) {
        when (event) {
            is LocalVideoDetection.Event.Frame -> {
                frames++
                if (event.detection != null) framesWithFinger++
                modelMilliseconds += event.milliseconds
                binding.working.visibility = View.GONE
                showPicture(event.picture, event.detection)
                binding.resultTitle.text =
                    getString(R.string.local_video_frame, event.index + 1, event.count, framesWithFinger)
                binding.resultDetail.text = videoName
                binding.videoProgress.max = event.count
                binding.videoProgress.progress = event.index + 1
            }
            is LocalVideoDetection.Event.Finished -> {
                video = null
                showVideoRunning(false)
                binding.working.visibility = View.GONE
                if (frames == 0) {
                    showFailure(videoName, getString(R.string.local_video_no_frames))
                    return
                }
                binding.resultTitle.text = getString(R.string.local_video_done, framesWithFinger, frames)
                binding.resultDetail.text = videoDetail(event.durationMs)
                shown = Shown.Video(frames, framesWithFinger, finished = true)
            }
            is LocalVideoDetection.Event.Failed -> {
                video = null
                showVideoRunning(false)
                showFailure(videoName, event.message)
            }
        }
    }

    /** Leaves the rest of the video alone. What was found up to here stays on the screen. */
    private fun stopVideo() {
        val running = video ?: return
        running.stop()
        video = null
        // Whatever the video still delivers belongs to a run that is over.
        generation++
        showVideoRunning(false)
        binding.working.visibility = View.GONE
        binding.resultTitle.text = getString(R.string.local_video_stopped, framesWithFinger, frames)
        binding.resultDetail.text = videoDetail(null)
        shown = Shown.Video(frames, framesWithFinger, finished = false)
    }

    private fun videoDetail(durationMs: Long?): String {
        // A video that was stopped is described by the part that was looked at.
        val seconds = (durationMs ?: (frames * LocalVideoDetection.STEP_MS)) / 1000f
        return getString(
            R.string.local_video_detail,
            videoName,
            String.format(Locale.US, "%.1f", seconds),
            LocalVideoDetection.STEP_MS.toInt(),
            if (frames > 0) (modelMilliseconds / frames).toInt() else 0
        )
    }

    private fun detectionText(found: FingerDetection?): String =
        if (found != null) {
            getString(R.string.finger_detected, (found.confidence * 100).roundToInt())
        } else {
            getString(R.string.finger_not_detected)
        }

    private fun showWorking(name: String) {
        shown = null
        binding.emptyHint.visibility = View.GONE
        binding.working.visibility = View.VISIBLE
        binding.fingerOverlay.clear()
        binding.resultTitle.text = getString(R.string.local_working, name)
        binding.resultDetail.text = ""
    }

    private fun showPicture(picture: Bitmap, found: FingerDetection?) {
        binding.pictureView.setImageBitmap(picture)
        binding.fingerOverlay.show(found, picture.width, picture.height)
    }

    private fun showFailure(name: String, message: String) {
        binding.working.visibility = View.GONE
        binding.pictureView.setImageDrawable(null)
        binding.fingerOverlay.clear()
        binding.resultTitle.setText(R.string.local_file_failed)
        binding.resultDetail.text = getString(R.string.local_file_failed_detail, name, message)
        shown = Shown.Failed(message)
    }

    /** While a video is being looked at, Stop stands in place of the two buttons that choose. */
    private fun showVideoRunning(running: Boolean) {
        binding.chooseImageButton.visibility = if (running) View.GONE else View.VISIBLE
        binding.chooseVideoButton.visibility = if (running) View.GONE else View.VISIBLE
        binding.stopButton.visibility = if (running) View.VISIBLE else View.GONE
        binding.videoProgress.visibility = if (running) View.VISIBLE else View.INVISIBLE
        if (running) {
            binding.videoProgress.progress = 0
            // A long video takes longer than the screen stays on by itself.
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
