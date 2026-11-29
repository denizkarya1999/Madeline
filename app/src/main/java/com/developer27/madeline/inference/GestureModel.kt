package com.developer27.madeline.inference

import kotlin.math.exp

/*
 * The input and output of the ResNet-50-based Gesture Recognition Model, without any Android or
 * PyTorch classes, so the arithmetic can be unit tested.
 *
 * The model is not trained yet. This is what the app will ask of its file:
 *   - TorchScript, as the Finger Recognition Model is;
 *   - input 1 x 3 x 224 x 224: the trajectory image (see TrajectoryImage) as red, green and blue
 *     planes, each value brought to the range ResNet-50 was pretrained with;
 *   - output 1 x N: one score for each gesture, before softmax;
 *   - next to it a text file with the N gesture labels, one on a line, in the order of the
 *     scores (the order of the label folders training read).
 */

/** The picture the gesture model takes: [TrajectoryImage.SIZE] pixels square. */
internal object GestureInput {
    const val SIDE = TrajectoryImage.SIZE
    const val PLANE = SIDE * SIDE
    const val SIZE = 3 * PLANE

    // The mean and the spread of red, green and blue in the pictures ResNet-50 was pretrained
    // on. Training on trajectory images starts from that network, so it keeps them.
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val SPREAD = floatArrayOf(0.229f, 0.224f, 0.225f)

    private val RED = FloatArray(256) { (it / 255f - MEAN[0]) / SPREAD[0] }
    private val GREEN = FloatArray(256) { (it / 255f - MEAN[1]) / SPREAD[1] }
    private val BLUE = FloatArray(256) { (it / 255f - MEAN[2]) / SPREAD[2] }

    /** Writes [argb], [SIDE] x [SIDE] pixels the way an Android bitmap returns them, into the input. */
    fun write(argb: IntArray, target: FloatArray) {
        require(argb.size >= PLANE) { "The picture holds fewer pixels than the model input." }
        require(target.size >= SIZE) { "The buffer is smaller than the model input." }
        for (index in 0 until PLANE) {
            val colour = argb[index]
            target[index] = RED[(colour shr 16) and 0xFF]
            target[PLANE + index] = GREEN[(colour shr 8) and 0xFF]
            target[2 * PLANE + index] = BLUE[colour and 0xFF]
        }
    }
}

/** Reads the answer of the gesture model. */
internal object GestureOutput {
    /** The gesture labels of a labels file: one on a line, empty lines left out. */
    fun labels(text: String): List<String> =
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

    /**
     * The gesture the model scored highest, and how sure it is of it: the share of that score
     * after softmax, from 0 to 1. [scores] holds one score for each of [labels], in their order.
     */
    fun best(scores: FloatArray, labels: List<String>): GesturePrediction {
        require(scores.isNotEmpty()) { "The model answered with no scores." }
        require(scores.size == labels.size) {
            "The model answered with ${scores.size} scores for ${labels.size} gesture labels."
        }
        var bestIndex = 0
        for (index in scores.indices) {
            // Of equal scores the first one stays.
            if (scores[index] > scores[bestIndex]) bestIndex = index
        }
        // Softmax with the highest score taken off first, so nothing overflows.
        var sum = 0.0
        for (score in scores) sum += exp((score - scores[bestIndex]).toDouble())
        return GesturePrediction(labels[bestIndex], (1.0 / sum).toFloat())
    }
}
