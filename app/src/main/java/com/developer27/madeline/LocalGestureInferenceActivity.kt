package com.developer27.madeline

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import com.developer27.madeline.databinding.ActivityLocalGestureInferenceBinding
import com.developer27.madeline.datacollection.TrajectoryFiles
import com.developer27.madeline.inference.GesturePrediction
import com.developer27.madeline.inference.GestureRecognition
import com.developer27.madeline.inference.ModelWorker
import com.developer27.madeline.inference.TrajectoryImage
import com.developer27.madeline.localfile.ChooseLocalFile
import com.developer27.madeline.localfile.LocalFiles
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Local File Inference for the ResNet-50-based Gesture Recognition Model, opened from Options:
 * a trajectory saved on this phone, as its image or as its CSV of points, is turned into the
 * picture the model takes and classified as a gesture.
 *
 * The model is not trained yet and is not in the app. Until it is, this screen does everything
 * up to the model, shows the picture the model would be given, and says that no gesture is
 * predicted. It never makes a prediction up.
 */
class LocalGestureInferenceActivity : AppCompatActivity() {
    /** What the screen shows of the file chosen last, once it has been read. */
    internal sealed class Shown {
        /**
         * [input] is the picture for the model. [points] is how many points the CSV held, or
         * null for an image. [prediction] is null while the model is not in the app.
         */
        data class Read(val input: Bitmap, val points: Int?, val prediction: GesturePrediction?) : Shown()
        data class Failed(val message: String) : Shown()
    }

    private lateinit var binding: ActivityLocalGestureInferenceBinding
    private val handler = Handler(Looper.getMainLooper())

    internal var shown: Shown? = null
        private set

    // Counts the files chosen, so what is read from an earlier one is dropped.
    private var generation = 0

    private val imageChooser = registerForActivityResult(ChooseLocalFile(TrajectoryFiles.IMAGE_DIRECTORY)) { uri ->
        if (uri != null) open(uri)
    }
    private val pointsChooser = registerForActivityResult(ChooseLocalFile(TrajectoryFiles.POINTS_DIRECTORY)) { uri ->
        if (uri != null) open(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLocalGestureInferenceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.emptyHint.text = getString(
            R.string.local_gesture_hint,
            TrajectoryFiles.IMAGE_DIRECTORY,
            TrajectoryFiles.POINTS_DIRECTORY
        )
        binding.chooseImageButton.setOnClickListener { choose(imageChooser, "image/*") }
        // A CSV is text to some apps that offer files and a spreadsheet to others.
        binding.choosePointsButton.setOnClickListener {
            choose(pointsChooser, "text/*", "application/csv", "application/vnd.ms-excel")
        }
    }

    private fun choose(chooser: ActivityResultLauncher<Array<String>>, vararg types: String) {
        try {
            chooser.launch(arrayOf(*types))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.local_no_picker, Toast.LENGTH_LONG).show()
        }
    }

    /** Reads the trajectory in [uri], an image or a CSV of points, and classifies it. */
    internal fun open(uri: Uri) {
        val run = ++generation
        val name = LocalFiles.name(contentResolver, uri)
        val type = contentResolver.getType(uri)
        val isImage = type?.startsWith("image/") ?: IMAGE_ENDINGS.any { name.endsWith(it, ignoreCase = true) }

        shown = null
        binding.emptyHint.visibility = View.GONE
        binding.working.visibility = View.VISIBLE
        binding.resultTitle.text = getString(R.string.local_working, name)
        binding.resultDetail.text = ""

        ModelWorker.execute {
            var input: Bitmap? = null
            var description = ""
            var points: Int? = null
            var prediction: GesturePrediction? = null
            var failure: String? = null
            try {
                if (isImage) {
                    val picture = LocalFiles.picture(contentResolver, uri, MAX_IMAGE_SIDE)
                    description = getString(R.string.trajectory_from_image, name, picture.width, picture.height)
                    input = TrajectoryImage.fit(picture)
                } else {
                    val trajectory = TrajectoryFiles.parse(LocalFiles.text(contentResolver, uri))
                        ?: throw IOException(getString(R.string.trajectory_not_read))
                    points = trajectory.points.size
                    description = resources.getQuantityString(
                        R.plurals.trajectory_from_points,
                        trajectory.points.size,
                        name,
                        trajectory.points.size,
                        String.format(Locale.US, "%.1f", trajectory.durationNanos / 1e9)
                    )
                    input = TrajectoryImage.encode(trajectory)
                }
                // Without the model nothing is predicted, and nothing stands in for it.
                if (GestureRecognition.isAvailable(this)) {
                    GestureRecognition.load(assets)
                    prediction = GestureRecognition.classify(input)
                }
            } catch (error: Throwable) {
                failure = error.message ?: error.javaClass.simpleName
            }
            handler.post {
                if (run != generation || isDestroyed) return@post
                binding.working.visibility = View.GONE
                if (input == null || failure != null) {
                    binding.inputView.setImageDrawable(null)
                    binding.resultTitle.setText(R.string.local_file_failed)
                    binding.resultDetail.text = getString(R.string.local_file_failed_detail, name, failure.orEmpty())
                    shown = Shown.Failed(failure.orEmpty())
                    return@post
                }
                show(input, description, prediction)
                shown = Shown.Read(input, points, prediction)
            }
        }
    }

    private fun show(input: Bitmap, description: String, prediction: GesturePrediction?) {
        binding.inputView.setImageBitmap(input)
        // The picture is shown several times its size: its pixels as they are, not smoothed.
        binding.inputView.drawable?.isFilterBitmap = false
        if (prediction != null) {
            binding.resultTitle.text = getString(
                R.string.gesture_predicted,
                prediction.label,
                (prediction.confidence * 100).roundToInt()
            )
            binding.resultDetail.text = getString(R.string.gesture_result_detail, description, getString(R.string.gesture_model_input))
        } else {
            binding.resultTitle.setText(R.string.gesture_not_predicted)
            binding.resultDetail.text = getString(R.string.gesture_result_detail, description, getString(R.string.gesture_not_trained))
        }
    }

    private companion object {
        /** A trajectory image is 224 pixels square; a far larger picture is read smaller. */
        const val MAX_IMAGE_SIDE = 1024

        val IMAGE_ENDINGS = listOf(".png", ".jpg", ".jpeg", ".webp")
    }
}
