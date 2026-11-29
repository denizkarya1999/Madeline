package com.developer27.madeline.inference

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.PyTorchAndroid
import org.pytorch.Tensor
import java.io.IOException

/**
 * The ResNet-50-based Gesture Recognition Model: classifies a trajectory image as a gesture.
 *
 * The model is not trained yet and no file of it is in the app, so [isAvailable] answers false
 * and nothing is classified. Once its file and its labels file (see GestureModel.kt for what
 * they must be) are put next to the Finger Recognition Model, this class runs it as it is.
 *
 * [load] and [classify] are called only from inside [ModelWorker.execute].
 */
internal object GestureRecognition : GestureClassifier {
    val MODEL_FILE = InferenceModel.GESTURE_RECOGNITION.assetFile
    const val LABELS_FILE = "madeline_gesture_recognition_labels.txt"

    private var model: Module? = null
    private var loadedFile: String? = null
    private var labels: List<String> = emptyList()
    private val inputBuffer by lazy { Tensor.allocateFloatBuffer(GestureInput.SIZE) }
    private val inputTensor by lazy {
        Tensor.fromBlob(inputBuffer, longArrayOf(1, 3, GestureInput.SIDE.toLong(), GestureInput.SIDE.toLong()))
    }
    private val input = FloatArray(GestureInput.SIZE)
    private val pixels = IntArray(GestureInput.PLANE)

    /** The app ships with the model: its file and its labels file are both in the APK. */
    fun isAvailable(context: Context): Boolean =
        try {
            val shipped = context.assets.list("").orEmpty()
            MODEL_FILE in shipped && LABELS_FILE in shipped
        } catch (_: IOException) {
            false
        }

    /**
     * Loads the model and its labels from [assets], unless that model file is the one already
     * loaded. The first call takes a moment.
     */
    @Throws(IOException::class)
    fun load(assets: AssetManager, modelFile: String = MODEL_FILE, labelsFile: String = LABELS_FILE) {
        if (model != null && loadedFile == modelFile) return
        val read = GestureOutput.labels(assets.open(labelsFile).bufferedReader().use { it.readText() })
        if (read.isEmpty()) throw IOException("$labelsFile names no gesture.")
        model = PyTorchAndroid.loadModuleFromAsset(assets, modelFile)
        loadedFile = modelFile
        labels = read
    }

    /**
     * Classifies [encodedTrajectory], a picture of [TrajectoryImage.SIZE] pixels square as
     * [TrajectoryImage] draws it. [load] must have been called.
     */
    override fun classify(encodedTrajectory: Bitmap): GesturePrediction {
        val loaded = requireNotNull(model) { "The Gesture Recognition Model is not loaded." }
        require(encodedTrajectory.width == GestureInput.SIDE && encodedTrajectory.height == GestureInput.SIDE) {
            "The trajectory image is ${encodedTrajectory.width} x ${encodedTrajectory.height}, not ${GestureInput.SIDE} pixels square."
        }
        encodedTrajectory.getPixels(pixels, 0, GestureInput.SIDE, 0, 0, GestureInput.SIDE, GestureInput.SIDE)
        GestureInput.write(pixels, input)
        inputBuffer.rewind()
        inputBuffer.put(input, 0, GestureInput.SIZE)
        val answer = loaded.forward(IValue.from(inputTensor)).toTensor()
        return GestureOutput.best(answer.dataAsFloatArray, labels)
    }
}
