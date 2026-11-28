package com.developer27.madeline.inference

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.PyTorchAndroid
import org.pytorch.Tensor
import java.util.concurrent.Executors

/**
 * The YOLO26-based Finger Recognition Model: finds the tip of a raised index finger in a
 * picture.
 *
 * The model file is the TorchScript export of the training notebook and is loaded as it is.
 * It runs on one thread of its own: [execute] may be called from anywhere, [load] and [detect]
 * only from inside [execute].
 */
internal object FingerRecognition : FingerDetector {
    val MODEL_FILE = InferenceModel.FINGER_RECOGNITION.assetFile

    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "MadelineFingerModel") }
    private var model: Module? = null
    private val inputBuffer by lazy { Tensor.allocateFloatBuffer(FingerInput.SIZE) }
    private val inputTensor by lazy {
        Tensor.fromBlob(inputBuffer, longArrayOf(1, 3, FingerInput.HEIGHT.toLong(), FingerInput.WIDTH.toLong()))
    }
    private val input = FloatArray(FingerInput.SIZE)

    // The fit the grey padding of [input] was last laid out for.
    private var paddedFor: FrameFit? = null
    private var pixels = IntArray(0)
    private var fitted: Bitmap? = null
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Runs [work] on the model's thread. */
    fun execute(work: () -> Unit) = worker.execute(work)

    /** Loads the model if it is not loaded yet. The first call takes a moment. */
    fun load(context: Context) {
        if (model != null) return
        PyTorchAndroid.setNumThreads(THREADS)
        model = PyTorchAndroid.loadModuleFromAsset(context.applicationContext.assets, MODEL_FILE)
    }

    /**
     * Finds the fingertip in [frame], a picture of any size, and returns its box in fractions of
     * that picture, or null when the picture shows no finger. [load] must have been called.
     */
    override fun detect(frame: Bitmap): FingerDetection? {
        val loaded = requireNotNull(model) { "The Finger Recognition Model is not loaded." }
        val fit = FrameFit.of(frame.width, frame.height)
        val source = if (fit.contentWidth == frame.width && fit.contentHeight == frame.height) frame else resized(frame, fit)

        if (paddedFor != fit) {
            FingerInput.clear(input)
            paddedFor = fit
        }
        val count = fit.contentWidth * fit.contentHeight
        if (pixels.size < count) pixels = IntArray(count)
        source.getPixels(pixels, 0, fit.contentWidth, 0, 0, fit.contentWidth, fit.contentHeight)
        FingerInput.write(pixels, fit, input)

        inputBuffer.rewind()
        inputBuffer.put(input, 0, FingerInput.SIZE)
        val answer = loaded.forward(IValue.from(inputTensor)).toTensor()
        val shape = answer.shape()
        check(shape.size == 3 && shape[0] == 1L && shape[1] == FingerOutput.ROWS.toLong()) {
            "The Finger Recognition Model answered with shape ${shape.contentToString()}, not 1 x ${FingerOutput.ROWS} x N."
        }
        return FingerOutput.best(answer.dataAsFloatArray)?.let(fit::toFrame)
    }

    /** [frame] scaled to the size [fit] gives it inside the model input. */
    private fun resized(frame: Bitmap, fit: FrameFit): Bitmap {
        var target = fitted
        if (target == null || target.width != fit.contentWidth || target.height != fit.contentHeight) {
            target?.recycle()
            target = Bitmap.createBitmap(fit.contentWidth, fit.contentHeight, Bitmap.Config.ARGB_8888)
            fitted = target
        }
        val scale = Matrix().apply {
            setScale(fit.contentWidth.toFloat() / frame.width, fit.contentHeight.toFloat() / frame.height)
        }
        Canvas(target).drawBitmap(frame, scale, smooth)
        return target
    }

    // The phone's fast cores. More threads than that share the slow cores and make each run longer.
    private const val THREADS = 4
}
