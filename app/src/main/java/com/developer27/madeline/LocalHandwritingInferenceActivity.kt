package com.developer27.madeline

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.developer27.madeline.databinding.ActivityLocalHandwritingInferenceBinding
import com.developer27.madeline.inference.HandwritingInput
import com.developer27.madeline.inference.HandwritingReading
import com.developer27.madeline.inference.HandwritingRecognition
import com.developer27.madeline.inference.ModelWorker
import com.developer27.madeline.localfile.ChooseLocalFile
import com.developer27.madeline.localfile.LocalFiles
import kotlin.math.roundToInt

/**
 * Local File Inference for the ResNet-50-based Handwriting Recognition Model, opened from
 * Options: the model reads one handwritten capital letter or digit in an image of this phone.
 *
 * The image is shown as it is. Beside it the screen shows the picture the model was given,
 * the writing cut out and brought to 28 x 28 pixels, and under it what the model read and how
 * sure it is. Nothing is saved and the file is not changed.
 */
class LocalHandwritingInferenceActivity : AppCompatActivity() {
    /** What the screen shows of the file chosen last, once the model is through with it. */
    internal sealed class Shown {
        /** [readings] are all the model's answers, the most likely first. */
        data class Read(val readings: List<HandwritingReading>, val width: Int, val height: Int) : Shown()

        /** Nothing in the picture stood out from its background. */
        data class NoWriting(val width: Int, val height: Int) : Shown()
        data class Failed(val message: String) : Shown()
    }

    private lateinit var binding: ActivityLocalHandwritingInferenceBinding
    private val handler = Handler(Looper.getMainLooper())

    internal var shown: Shown? = null
        private set

    // Counts the files chosen, so what the model says of an earlier one is dropped.
    private var generation = 0

    private val imageChooser = registerForActivityResult(ChooseLocalFile()) { uri ->
        if (uri != null) open(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLocalHandwritingInferenceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.chooseImageButton.setOnClickListener {
            try {
                imageChooser.launch(arrayOf("image/*"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.local_no_picker, Toast.LENGTH_LONG).show()
            }
        }
        // The model is large. Loading starts now, while the person chooses a file.
        HandwritingRecognition.prepare(this)
    }

    /** Reads the handwritten character in the image [uri]. */
    internal fun open(uri: Uri) {
        val run = ++generation
        val name = LocalFiles.name(contentResolver, uri)

        shown = null
        binding.emptyHint.visibility = View.GONE
        binding.working.visibility = View.VISIBLE
        binding.resultTitle.text = getString(R.string.local_working, name)
        binding.resultDetail.text = ""

        ModelWorker.execute {
            var picture: Bitmap? = null
            var input: FloatArray? = null
            var readings: List<HandwritingReading> = emptyList()
            var milliseconds = 0L
            var failure: String? = null
            try {
                picture = LocalFiles.picture(contentResolver, uri)
                input = HandwritingInput.fromPicture(grey(picture), picture.width, picture.height)
                if (input != null) {
                    HandwritingRecognition.load(assets)
                    val started = SystemClock.elapsedRealtime()
                    readings = HandwritingRecognition.read(input)
                    milliseconds = SystemClock.elapsedRealtime() - started
                }
            } catch (error: Throwable) {
                failure = error.message ?: error.javaClass.simpleName
            }
            handler.post {
                if (run != generation || isDestroyed) return@post
                binding.working.visibility = View.GONE
                if (picture == null || failure != null) {
                    binding.pictureView.setImageDrawable(null)
                    binding.inputPanel.visibility = View.GONE
                    binding.resultTitle.setText(R.string.local_file_failed)
                    binding.resultDetail.text = getString(R.string.local_file_failed_detail, name, failure.orEmpty())
                    shown = Shown.Failed(failure.orEmpty())
                    return@post
                }
                binding.pictureView.setImageBitmap(picture)
                if (input == null) {
                    binding.inputPanel.visibility = View.GONE
                    binding.resultTitle.setText(R.string.local_handwriting_none)
                    binding.resultDetail.text =
                        getString(R.string.local_handwriting_none_detail, name, picture.width, picture.height)
                    shown = Shown.NoWriting(picture.width, picture.height)
                    return@post
                }
                showInput(input)
                val best = readings.first()
                binding.resultTitle.text = getString(R.string.local_handwriting_read, best.character.toString(), percent(best))
                binding.resultDetail.text = getString(
                    R.string.local_handwriting_detail,
                    name,
                    picture.width,
                    picture.height,
                    milliseconds.toInt(),
                    // What else the model saw in it: O beside 0 is how it says the two look alike.
                    readings.drop(1).take(OTHER_READINGS).joinToString(", ") {
                        getString(R.string.local_handwriting_other, it.character.toString(), percent(it))
                    }
                )
                shown = Shown.Read(readings, picture.width, picture.height)
            }
        }
    }

    /** Shows the picture the model was given, several times its size and with its pixels as they are. */
    private fun showInput(input: FloatArray) {
        val side = HandwritingInput.SIDE
        val pixels = IntArray(input.size) { index ->
            val level = (input[index] * 255f).roundToInt().coerceIn(0, 255)
            Color.rgb(level, level, level)
        }
        binding.inputView.setImageBitmap(Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888))
        binding.inputView.drawable?.isFilterBitmap = false
        binding.inputPanel.visibility = View.VISIBLE
    }

    private fun percent(reading: HandwritingReading) = (reading.probability * 100).roundToInt()

    private companion object {
        /** How many readings are shown beside the one the model took. */
        const val OTHER_READINGS = 3

        /**
         * The brightness of every pixel of [picture] from 0 to 1, rows from top to bottom. A
         * pixel that is see-through shows the white of paper behind it.
         */
        fun grey(picture: Bitmap): FloatArray {
            val width = picture.width
            val height = picture.height
            val row = IntArray(width)
            val grey = FloatArray(width * height)
            for (y in 0 until height) {
                picture.getPixels(row, 0, width, 0, y, width, 1)
                for (x in 0 until width) {
                    val pixel = row[x]
                    val alpha = Color.alpha(pixel) / 255f
                    val brightness =
                        (0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)) / 255f
                    grey[y * width + x] = brightness * alpha + (1f - alpha)
                }
            }
            return grey
        }
    }
}
