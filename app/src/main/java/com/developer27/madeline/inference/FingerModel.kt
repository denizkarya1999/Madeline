package com.developer27.madeline.inference

import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The input and output of the YOLO26-based Finger Recognition Model, without any Android or
 * PyTorch classes, so the arithmetic can be unit tested.
 */

/**
 * The picture the model takes: 384 pixels wide and 640 high, as red, green and blue planes with
 * values from 0 to 1.
 */
internal object FingerInput {
    const val WIDTH = 384
    const val HEIGHT = 640
    const val PLANE = WIDTH * HEIGHT
    const val SIZE = 3 * PLANE

    /** The grey that training put around a picture that did not fill the input. */
    const val PADDING_GREY = 114

    private val LEVEL = FloatArray(256) { it / 255f }

    /** Fills the whole input with the padding grey. */
    fun clear(target: FloatArray) {
        require(target.size >= SIZE) { "The buffer is smaller than the model input." }
        target.fill(LEVEL[PADDING_GREY], 0, SIZE)
    }

    /**
     * Writes a frame into the input, at the place [fit] gives it. [argb] holds
     * [FrameFit.contentWidth] x [FrameFit.contentHeight] pixels the way an Android bitmap
     * returns them. The padding around the frame is left as it is (see [clear]).
     */
    fun write(argb: IntArray, fit: FrameFit, target: FloatArray) {
        val width = fit.contentWidth
        val height = fit.contentHeight
        require(argb.size >= width * height) { "The frame holds fewer pixels than its size says." }
        require(target.size >= SIZE) { "The buffer is smaller than the model input." }
        val level = LEVEL
        var from = 0
        for (row in 0 until height) {
            var to = (row + fit.offsetY) * WIDTH + fit.offsetX
            for (column in 0 until width) {
                val colour = argb[from++]
                target[to] = level[(colour shr 16) and 0xFF]
                target[PLANE + to] = level[(colour shr 8) and 0xFF]
                target[2 * PLANE + to] = level[colour and 0xFF]
                to++
            }
        }
    }
}

/**
 * How a camera frame is fitted into the model input: made as large as fits without changing its
 * proportions and centred, with grey around it. A 1080 x 1920 frame becomes 360 x 640 with 12
 * grey pixels on its left and on its right, as in training.
 */
internal data class FrameFit(val contentWidth: Int, val contentHeight: Int) {
    val offsetX: Int get() = (FingerInput.WIDTH - contentWidth) / 2
    val offsetY: Int get() = (FingerInput.HEIGHT - contentHeight) / 2

    /** A box found in the model input, as fractions of the frame it came from. Null when nothing of it is inside the frame. */
    fun toFrame(found: FingerCandidate): FingerDetection? {
        val halfWidth = found.width / 2f
        val halfHeight = found.height / 2f
        val left = ((found.centerX - halfWidth - offsetX) / contentWidth).coerceIn(0f, 1f)
        val top = ((found.centerY - halfHeight - offsetY) / contentHeight).coerceIn(0f, 1f)
        val right = ((found.centerX + halfWidth - offsetX) / contentWidth).coerceIn(0f, 1f)
        val bottom = ((found.centerY + halfHeight - offsetY) / contentHeight).coerceIn(0f, 1f)
        if (right <= left || bottom <= top) return null
        return FingerDetection(left, top, right, bottom, found.score)
    }

    companion object {
        fun of(frameWidth: Int, frameHeight: Int): FrameFit {
            require(frameWidth > 0 && frameHeight > 0) { "The frame is empty." }
            val scale = min(
                FingerInput.WIDTH.toFloat() / frameWidth,
                FingerInput.HEIGHT.toFloat() / frameHeight
            )
            return FrameFit(
                (frameWidth * scale).roundToInt().coerceIn(1, FingerInput.WIDTH),
                (frameHeight * scale).roundToInt().coerceIn(1, FingerInput.HEIGHT)
            )
        }
    }
}

/** One candidate box of the model, in pixels of the model input, and how sure the model is of it. */
internal data class FingerCandidate(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val score: Float
)

/**
 * Reads the raw output of the model. It answers with thousands of candidate boxes, and several
 * of them lie on the fingertip. There is one finger to find, so the most confident candidate is
 * the fingertip and no filtering of overlapping boxes is needed.
 */
internal object FingerOutput {
    /** The centre x, centre y, width and height of a candidate, then its score. */
    const val ROWS = 5

    /** A candidate the model is less sure of than this is not a finger. */
    const val MIN_CONFIDENCE = 0.25f

    /**
     * [output] is the model's 1 x 5 x N answer, row by row: the centre x, centre y, width and
     * height of each of the N candidates, then its score. Returns the most confident candidate,
     * or null when the model is not sure enough of any.
     */
    fun best(output: FloatArray, minConfidence: Float = MIN_CONFIDENCE): FingerCandidate? {
        require(output.isNotEmpty() && output.size % ROWS == 0) {
            "The model answered with ${output.size} values, not $ROWS rows."
        }
        val count = output.size / ROWS
        val scores = (ROWS - 1) * count
        var bestIndex = -1
        var bestScore = minConfidence
        for (index in 0 until count) {
            val score = output[scores + index]
            if (score >= bestScore) {
                // Of equally sure candidates the first one stays.
                if (bestIndex >= 0 && score == bestScore) continue
                bestScore = score
                bestIndex = index
            }
        }
        if (bestIndex < 0) return null
        return FingerCandidate(
            output[bestIndex],
            output[count + bestIndex],
            output[2 * count + bestIndex],
            output[3 * count + bestIndex],
            bestScore
        )
    }
}

/** Where the upright camera frame is shown inside the preview: in full, centred, with bars beside or above it. */
internal object PreviewLayout {
    /** Left, top, width and height of the frame in a view of [viewWidth] x [viewHeight]. */
    fun shownFrame(viewWidth: Float, viewHeight: Float, frameWidth: Int, frameHeight: Int): FloatArray {
        require(frameWidth > 0 && frameHeight > 0) { "The frame is empty." }
        val scale = min(viewWidth / frameWidth, viewHeight / frameHeight)
        val width = frameWidth * scale
        val height = frameHeight * scale
        return floatArrayOf((viewWidth - width) / 2f, (viewHeight - height) / 2f, width, height)
    }
}
