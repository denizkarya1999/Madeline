package com.developer27.madeline.inference

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * What the ResNet-50-based Handwriting Recognition Model is given and what it answers.
 *
 * The model file is the TorchScript export of the training notebook. It was trained on the
 * digits and capital letters of EMNIST, and it takes a picture as EMNIST stores them:
 *
 *   input   1 x 1 x 28 x 28 floats from 0 to 1: one upright character, white on black, its
 *           larger side about 20 pixels, in the middle of the picture. Enlarging the picture
 *           and everything else the network needs is done inside the model file.
 *   output  1 x 36 scores, one for each line of the labels file: 0 to 9, then A to Z.
 *
 * Nothing in this file uses Android or PyTorch classes, so all of it can be unit tested.
 */

/** A point of a path, in any unit: only the form of the path counts. */
data class PathPoint(val x: Float, val y: Float)

/** One answer of the model: a character and how likely the model takes it to be, from 0 to 1. */
data class HandwritingReading(val character: Char, val probability: Float)

/** Makes the picture the Handwriting Recognition Model takes, from a path or from a picture. */
object HandwritingInput {
    /** The picture is this many pixels wide and high. */
    const val SIDE = 28
    const val SIZE = SIDE * SIDE

    /** The larger side of the character in the picture, as in EMNIST. */
    const val GLYPH_SIDE = 20f

    /**
     * How wide a path is drawn. The pen strokes of EMNIST are about this wide; a thinner line
     * is read worse.
     */
    const val STROKE_WIDTH = 2.5f

    /** A pixel of a drawn path is the share of its SAMPLES x SAMPLES points the stroke covers. */
    const val SAMPLES = 4

    /** A picture whose writing differs less than this from its background shows no writing. */
    const val MIN_CONTRAST = 0.2f

    /**
     * Writing is thin when less than this share of its pixels lies inside a stroke (see
     * [innerShare]). Thin writing is softened as a drawn path is, thick writing is not: in
     * the trials softening made thin lines read better and pen strokes read worse.
     */
    const val THIN_BELOW = 0.1f

    // A Gaussian blur with a deviation of 0.6 pixels, over two neighbours on each side.
    private const val BLUR_REACH = 2
    private val BLUR: FloatArray = run {
        val weights = FloatArray(2 * BLUR_REACH + 1) { exp(-((it - BLUR_REACH) * (it - BLUR_REACH)) / (2.0 * 0.6 * 0.6)).toFloat() }
        val sum = weights.sum()
        FloatArray(weights.size) { weights[it] / sum }
    }

    /**
     * The path through [points] as the model takes it: scaled so its larger side is
     * [GLYPH_SIDE], put in the middle, drawn [STROKE_WIDTH] wide with round ends, and
     * softened. Rows from top to bottom. A path without points gives an empty picture.
     */
    fun fromPath(points: List<PathPoint>): FloatArray {
        val picture = FloatArray(SIZE)
        if (points.isEmpty()) return picture
        val left = points.minOf { it.x }
        val right = points.maxOf { it.x }
        val top = points.minOf { it.y }
        val bottom = points.maxOf { it.y }
        val scale = GLYPH_SIDE / max(max(right - left, bottom - top), 1e-6f)
        val middleX = (left + right) / 2f
        val middleY = (top + bottom) / 2f
        val xs = FloatArray(points.size) { (points[it].x - middleX) * scale + SIDE / 2f }
        val ys = FloatArray(points.size) { (points[it].y - middleY) * scale + SIDE / 2f }

        val side = SIDE * SAMPLES
        val covered = BooleanArray(side * side)
        val radius = STROKE_WIDTH / 2f
        // A single point is a dot: a stretch from the point to itself.
        for (index in 0 until max(points.size - 1, 1)) {
            val next = min(index + 1, points.size - 1)
            cover(covered, side, xs[index], ys[index], xs[next], ys[next], radius)
        }
        for (y in 0 until SIDE) {
            for (x in 0 until SIDE) {
                var count = 0
                for (sampleY in 0 until SAMPLES) {
                    val row = (y * SAMPLES + sampleY) * side + x * SAMPLES
                    for (sampleX in 0 until SAMPLES) if (covered[row + sampleX]) count++
                }
                picture[y * SIDE + x] = count.toFloat() / (SAMPLES * SAMPLES)
            }
        }
        return soften(picture)
    }

    /** Marks the sample points of [covered] that lie within [radius] of the stretch from a to b. */
    private fun cover(covered: BooleanArray, side: Int, ax: Float, ay: Float, bx: Float, by: Float, radius: Float) {
        val fromX = max(0, floor((min(ax, bx) - radius) * SAMPLES).toInt())
        val toX = min(side - 1, ceil((max(ax, bx) + radius) * SAMPLES).toInt())
        val fromY = max(0, floor((min(ay, by) - radius) * SAMPLES).toInt())
        val toY = min(side - 1, ceil((max(ay, by) + radius) * SAMPLES).toInt())
        val dx = bx - ax
        val dy = by - ay
        val length2 = dx * dx + dy * dy
        for (sampleY in fromY..toY) {
            val y = (sampleY + 0.5f) / SAMPLES
            for (sampleX in fromX..toX) {
                val x = (sampleX + 0.5f) / SAMPLES
                // The point of the stretch nearest to the sample.
                val along = if (length2 == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / length2).coerceIn(0f, 1f)
                val offX = x - (ax + along * dx)
                val offY = y - (ay + along * dy)
                if (offX * offX + offY * offY <= radius * radius) covered[sampleY * side + sampleX] = true
            }
        }
    }

    /**
     * The one character in a picture as the model takes it, or null when nothing stands out
     * from the background. [grey] holds the brightness of [width] x [height] pixels from 0 to
     * 1, rows from top to bottom.
     *
     * The background is the brightness of the border of the picture, and the writing is
     * whatever differs from it, so dark writing on a light ground is read like light writing
     * on a dark one. The writing is cut out, scaled so its larger side is [GLYPH_SIDE] and
     * put in the middle. Thin writing is softened as well.
     */
    fun fromPicture(grey: FloatArray, width: Int, height: Int): FloatArray? {
        require(width > 0 && height > 0 && grey.size >= width * height) { "The picture has no pixels." }
        val background = background(grey, width, height)
        val range = max(background, 1f - background)
        val ink = FloatArray(width * height) { abs(grey[it] - background) / range }
        var highest = 0f
        for (value in ink) if (value > highest) highest = value
        if (highest < MIN_CONTRAST) return null

        // The box of the writing: every row and column with a pixel at least half as strong
        // as the strongest.
        val limit = highest / 2f
        var left = width
        var right = -1
        var top = height
        var bottom = -1
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (ink[y * width + x] >= limit) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        val boxWidth = right - left + 1
        val boxHeight = bottom - top + 1
        val scale = GLYPH_SIDE.toDouble() / max(boxWidth, boxHeight)
        val startX = (SIDE - boxWidth * scale) / 2.0
        val startY = (SIDE - boxHeight * scale) / 2.0

        // Every pixel of the box adds its ink to the pixels of the picture it falls on, by
        // the area it shares with each.
        val sums = DoubleArray(SIZE)
        val rowSums = DoubleArray(SIDE)
        for (sourceY in 0 until boxHeight) {
            rowSums.fill(0.0)
            for (sourceX in 0 until boxWidth) {
                val value = ink[(top + sourceY) * width + left + sourceX]
                if (value == 0f) continue
                val from = startX + sourceX * scale
                val to = startX + (sourceX + 1) * scale
                for (x in floor(from).toInt().coerceAtLeast(0)..(ceil(to).toInt() - 1).coerceAtMost(SIDE - 1)) {
                    val shared = min(to, x + 1.0) - max(from, x.toDouble())
                    if (shared > 0.0) rowSums[x] += shared * value
                }
            }
            val from = startY + sourceY * scale
            val to = startY + (sourceY + 1) * scale
            for (y in floor(from).toInt().coerceAtLeast(0)..(ceil(to).toInt() - 1).coerceAtMost(SIDE - 1)) {
                val shared = min(to, y + 1.0) - max(from, y.toDouble())
                if (shared <= 0.0) continue
                for (x in 0 until SIDE) sums[y * SIDE + x] += shared * rowSums[x]
            }
        }
        val strongest = max(sums.max(), 1e-6)
        val picture = FloatArray(SIZE) { (sums[it] / strongest).toFloat() }
        return if (innerShare(picture) < THIN_BELOW) soften(picture) else picture
    }

    /** The brightness of the background: the middle value of the pixels on the border. */
    private fun background(grey: FloatArray, width: Int, height: Int): Float {
        val border = FloatArray(2 * width + 2 * height)
        var count = 0
        for (x in 0 until width) {
            border[count++] = grey[x]
            border[count++] = grey[(height - 1) * width + x]
        }
        for (y in 0 until height) {
            border[count++] = grey[y * width]
            border[count++] = grey[y * width + width - 1]
        }
        border.sort()
        return (border[(count - 1) / 2] + border[count / 2]) / 2f
    }

    /**
     * The share of the pixels of the writing in [picture] that lie inside a stroke: those
     * whose four neighbours belong to the writing as well. A hairline has none, a pen stroke
     * of EMNIST about a third.
     */
    internal fun innerShare(picture: FloatArray): Float {
        fun isInk(x: Int, y: Int) = x in 0 until SIDE && y in 0 until SIDE && picture[y * SIDE + x] >= 0.5f
        var ink = 0
        var inner = 0
        for (y in 0 until SIDE) {
            for (x in 0 until SIDE) {
                if (!isInk(x, y)) continue
                ink++
                if (isInk(x - 1, y) && isInk(x + 1, y) && isInk(x, y - 1) && isInk(x, y + 1)) inner++
            }
        }
        return inner.toFloat() / max(ink, 1)
    }

    /**
     * [picture] with its edges softened, as the scanned pen strokes of EMNIST are, and its
     * strongest pixel brought back to 1.
     */
    internal fun soften(picture: FloatArray): FloatArray {
        val across = FloatArray(SIZE)
        for (y in 0 until SIDE) {
            for (x in 0 until SIDE) {
                var sum = 0f
                for (step in -BLUR_REACH..BLUR_REACH) {
                    val from = x + step
                    if (from in 0 until SIDE) sum += BLUR[step + BLUR_REACH] * picture[y * SIDE + from]
                }
                across[y * SIDE + x] = sum
            }
        }
        val soft = FloatArray(SIZE)
        var highest = 0f
        for (y in 0 until SIDE) {
            for (x in 0 until SIDE) {
                var sum = 0f
                for (step in -BLUR_REACH..BLUR_REACH) {
                    val from = y + step
                    if (from in 0 until SIDE) sum += BLUR[step + BLUR_REACH] * across[from * SIDE + x]
                }
                soft[y * SIDE + x] = sum
                if (sum > highest) highest = sum
            }
        }
        if (highest > 0f) for (index in soft.indices) soft[index] /= highest
        return soft
    }
}

/** Reads what the Handwriting Recognition Model answered. */
object HandwritingOutput {
    /**
     * The characters the model knows, one for each line of the labels file [text], in the
     * order of its scores.
     */
    fun labels(text: String): List<Char> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            require(line.length == 1) { "A label of the Handwriting Recognition Model is one character, not \"$line\"." }
            line[0]
        }

    /**
     * The [scores] of the model as readings, the most likely first. The probabilities of all
     * readings add up to 1.
     */
    fun readings(scores: FloatArray, labels: List<Char>): List<HandwritingReading> {
        require(scores.size == labels.size && scores.isNotEmpty()) {
            "The Handwriting Recognition Model answered ${scores.size} scores for ${labels.size} labels."
        }
        // Softmax, with the highest score taken off first so no power overflows.
        val highest = scores.max()
        val powers = DoubleArray(scores.size) { exp((scores[it] - highest).toDouble()) }
        val sum = powers.sum()
        return labels.indices
            .map { HandwritingReading(labels[it], (powers[it] / sum).toFloat()) }
            .sortedByDescending { it.probability }
    }
}
