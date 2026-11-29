package com.developer27.madeline.inference

import android.content.Context
import android.content.res.AssetManager
import android.os.Handler
import android.os.Looper
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.PyTorchAndroid
import org.pytorch.Tensor
import java.io.IOException

/**
 * The ResNet-50-based Handwriting Recognition Model: reads a picture of one handwritten
 * character as a digit or a capital letter. It was trained for Madeline on EMNIST and is part
 * of the app, as a TorchScript file beside the Finger Recognition Model.
 *
 * Air writing gives it the path of the fingertip, drawn as such a picture (see
 * [HandwritingInput]), and Local File Inference a picture of the phone.
 *
 * The model file is large and takes a few seconds to load. [prepare] loads it on a thread of
 * its own, so the Finger Recognition Model goes on finding the finger meanwhile. Reading
 * happens on the models' thread: [read] is called only from inside [ModelWorker.execute].
 */
internal object HandwritingRecognition {
    val MODEL_FILE = InferenceModel.HANDWRITING_RECOGNITION.assetFile
    const val LABELS_FILE = "madeline_handwriting_recognition_labels.txt"

    private var model: Module? = null
    private var labels: List<Char> = emptyList()
    private val inputBuffer by lazy { Tensor.allocateFloatBuffer(HandwritingInput.SIZE) }
    private val inputTensor by lazy {
        Tensor.fromBlob(inputBuffer, longArrayOf(1, 1, HandwritingInput.SIDE.toLong(), HandwritingInput.SIDE.toLong()))
    }

    /** The app ships with the model: its file and its labels file are both in the APK. */
    fun isAvailable(context: Context): Boolean =
        try {
            val shipped = context.assets.list("").orEmpty()
            MODEL_FILE in shipped && LABELS_FILE in shipped
        } catch (_: IOException) {
            false
        }

    /** Whether the model is in memory and can read at once. */
    val isLoaded: Boolean get() = model != null

    /**
     * Starts loading the model on a thread of its own, unless it is loaded. Nothing has to
     * wait for this: a reading asked for before it is done waits for the load itself.
     */
    fun prepare(context: Context) {
        if (model != null) return
        val assets = context.applicationContext.assets
        Thread({
            try {
                load(assets)
            } catch (_: Throwable) {
                // Left unloaded: the first reading tries again and reports what went wrong.
            }
        }, "MadelineHandwritingLoad").start()
    }

    /**
     * Loads the model and its labels from [assets] if they are not loaded yet. Only one thread
     * loads at a time; another one waits here until the model is there.
     */
    @Synchronized
    @Throws(IOException::class)
    fun load(assets: AssetManager) {
        if (model != null) return
        val read = HandwritingOutput.labels(assets.open(LABELS_FILE).bufferedReader().use { it.readText() })
        if (read.isEmpty()) throw IOException("$LABELS_FILE names no character.")
        val loaded = PyTorchAndroid.loadModuleFromAsset(assets, MODEL_FILE)
        labels = read
        model = loaded
    }

    /**
     * What the model reads in [picture], a picture of [HandwritingInput.SIDE] pixels square as
     * [HandwritingInput] makes it: every character it knows, the most likely first. [load]
     * must have been called.
     */
    fun read(picture: FloatArray): List<HandwritingReading> {
        val loaded = requireNotNull(model) { "The Handwriting Recognition Model is not loaded." }
        require(picture.size == HandwritingInput.SIZE) {
            "The picture has ${picture.size} values, not ${HandwritingInput.SIDE} x ${HandwritingInput.SIDE}."
        }
        inputBuffer.rewind()
        inputBuffer.put(picture, 0, HandwritingInput.SIZE)
        val answer = loaded.forward(IValue.from(inputTensor)).toTensor()
        val shape = answer.shape()
        check(shape.size == 2 && shape[0] == 1L && shape[1] == labels.size.toLong()) {
            "The Handwriting Recognition Model answered with shape ${shape.contentToString()}, not 1 x ${labels.size}."
        }
        return HandwritingOutput.readings(answer.dataAsFloatArray, labels)
    }
}

/**
 * Reads a trajectory as one handwritten character with the Handwriting Recognition Model.
 * [recognize] is called on the main thread and answers there. After [close] nothing is
 * answered any more.
 */
internal class AirWritingReader(context: Context) : HandwritingRecognizer {
    private val assets: AssetManager = context.applicationContext.assets
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var closed = false

    /** Why the last trajectory could not be given to the model, or null when it could. */
    var failure: String? = null
        private set

    override fun recognize(trajectory: Trajectory, onResult: (List<HandwritingReading>) -> Unit) {
        if (closed) return
        val path = AirWriting.path(trajectory)
        ModelWorker.execute {
            var problem: String? = null
            val readings = try {
                HandwritingRecognition.load(assets)
                HandwritingRecognition.read(HandwritingInput.fromPath(path))
            } catch (error: Throwable) {
                problem = error.message ?: error.javaClass.simpleName
                emptyList()
            }
            main.post {
                if (closed) return@post
                failure = problem
                onResult(readings)
            }
        }
    }

    /** Nothing is answered after this. The model stays loaded for the next screen. */
    fun close() {
        closed = true
    }
}
