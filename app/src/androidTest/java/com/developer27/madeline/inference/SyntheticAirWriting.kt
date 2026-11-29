package com.developer27.madeline.inference

import java.util.Random
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Writes letters and digits "in the air" for tests: the path a fingertip would take, seen by
 * the Finger Recognition Model a few times a second, with a little unsteadiness.
 *
 * The shapes are plain capitals and digits in their usual stroke order. They are drawn by rule,
 * not recorded from a person, so a test with them shows that the handwriting model can read
 * paths this coarse, not how well it reads a real hand.
 */
internal object SyntheticAirWriting {
    const val FRAME_WIDTH = 1080
    const val FRAME_HEIGHT = 1920

    /** How often the Finger Recognition Model sees the fingertip on a Pixel 8a, per second. */
    const val POSITIONS_PER_SECOND = 7.5f

    /** How long the finger is not seen between two strokes when it is hidden there, in seconds. */
    private const val UNSEEN_SECONDS = 0.8f

    /** A letter is at most this high, and a word at most this wide, in pixels of the frame. */
    private const val MAX_HEIGHT = 600f
    private const val MAX_WIDTH = 900f
    private const val LETTER_GAP = 0.3f

    private fun line(vararg values: Float): List<FloatArray> =
        values.toList().chunked(2).map { floatArrayOf(it[0], it[1]) }

    /** Part of an ellipse. Angles in degrees: 0 is to the right, 90 down, rising angles run clockwise. */
    private fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, to: Float): List<FloatArray> {
        val steps = max(2, (kotlin.math.abs(to - from) / 12f).toInt())
        return (0..steps).map { step ->
            val angle = Math.toRadians((from + (to - from) * step / steps).toDouble())
            floatArrayOf(cx + rx * cos(angle).toFloat(), cy + ry * sin(angle).toFloat())
        }
    }

    /** Each character as strokes in a box 1 high: x to the right, y down. */
    private val GLYPHS: Map<Char, List<List<FloatArray>>> = mapOf(
        'A' to listOf(line(0f, 1f, 0.3f, 0f, 0.6f, 1f), line(0.12f, 0.62f, 0.48f, 0.62f)),
        'B' to listOf(
            line(0f, 0f, 0f, 1f),
            line(0f, 0f, 0.3f, 0f, 0.45f, 0.08f, 0.5f, 0.25f, 0.45f, 0.42f, 0.3f, 0.5f, 0f, 0.5f,
                0.33f, 0.5f, 0.5f, 0.6f, 0.56f, 0.75f, 0.5f, 0.92f, 0.33f, 1f, 0f, 1f)
        ),
        'C' to listOf(arc(0.35f, 0.5f, 0.35f, 0.5f, -50f, -310f)),
        'D' to listOf(
            line(0f, 0f, 0f, 1f),
            line(0f, 0f, 0.25f, 0f, 0.5f, 0.15f, 0.6f, 0.5f, 0.5f, 0.85f, 0.25f, 1f, 0f, 1f)
        ),
        'E' to listOf(line(0.55f, 0f, 0f, 0f, 0f, 1f, 0.55f, 1f), line(0f, 0.5f, 0.45f, 0.5f)),
        'F' to listOf(line(0.55f, 0f, 0f, 0f, 0f, 1f), line(0f, 0.5f, 0.42f, 0.5f)),
        'G' to listOf(arc(0.35f, 0.5f, 0.35f, 0.5f, -50f, -360f) + line(0.38f, 0.5f)),
        'H' to listOf(line(0f, 0f, 0f, 1f), line(0.6f, 0f, 0.6f, 1f), line(0f, 0.5f, 0.6f, 0.5f)),
        'I' to listOf(line(0.3f, 0f, 0.3f, 1f)),
        'J' to listOf(line(0.45f, 0f, 0.45f, 0.75f, 0.38f, 0.93f, 0.25f, 1f, 0.08f, 0.9f, 0f, 0.72f)),
        'K' to listOf(line(0f, 0f, 0f, 1f), line(0.5f, 0f, 0f, 0.55f, 0.55f, 1f)),
        'L' to listOf(line(0f, 0f, 0f, 1f, 0.5f, 1f)),
        'M' to listOf(line(0f, 1f, 0f, 0f, 0.35f, 0.65f, 0.7f, 0f, 0.7f, 1f)),
        'N' to listOf(line(0f, 1f, 0f, 0f, 0.6f, 1f, 0.6f, 0f)),
        'O' to listOf(arc(0.36f, 0.5f, 0.36f, 0.5f, -90f, -450f)),
        'P' to listOf(
            line(0f, 0f, 0f, 1f),
            line(0f, 0f, 0.3f, 0f, 0.48f, 0.08f, 0.54f, 0.25f, 0.48f, 0.42f, 0.3f, 0.5f, 0f, 0.5f)
        ),
        'Q' to listOf(arc(0.36f, 0.5f, 0.36f, 0.5f, -90f, -450f), line(0.42f, 0.7f, 0.74f, 1.05f)),
        'R' to listOf(
            line(0f, 0f, 0f, 1f),
            line(0f, 0f, 0.3f, 0f, 0.48f, 0.08f, 0.54f, 0.25f, 0.48f, 0.42f, 0.3f, 0.5f, 0.05f, 0.5f, 0.55f, 1f)
        ),
        'S' to listOf(
            line(0.55f, 0.15f, 0.4f, 0.02f, 0.2f, 0f, 0.05f, 0.12f, 0.05f, 0.3f, 0.2f, 0.45f, 0.4f, 0.55f,
                0.55f, 0.7f, 0.55f, 0.88f, 0.4f, 1f, 0.2f, 1f, 0.02f, 0.85f)
        ),
        'T' to listOf(line(0f, 0f, 0.6f, 0f), line(0.3f, 0f, 0.3f, 1f)),
        'U' to listOf(line(0f, 0f, 0f, 0.65f, 0.08f, 0.9f, 0.3f, 1f, 0.52f, 0.9f, 0.6f, 0.65f, 0.6f, 0f)),
        'V' to listOf(line(0f, 0f, 0.3f, 1f, 0.6f, 0f)),
        'W' to listOf(line(0f, 0f, 0.2f, 1f, 0.4f, 0.35f, 0.6f, 1f, 0.8f, 0f)),
        'X' to listOf(line(0f, 0f, 0.6f, 1f), line(0.6f, 0f, 0f, 1f)),
        'Y' to listOf(line(0f, 0f, 0.3f, 0.5f), line(0.6f, 0f, 0.3f, 0.5f, 0.3f, 1f)),
        'Z' to listOf(line(0f, 0f, 0.6f, 0f, 0f, 1f, 0.6f, 1f)),
        '0' to listOf(arc(0.28f, 0.5f, 0.28f, 0.5f, -90f, -450f)),
        '1' to listOf(line(0.08f, 0.28f, 0.3f, 0f, 0.3f, 1f)),
        '2' to listOf(
            line(0.05f, 0.2f, 0.15f, 0.05f, 0.3f, 0f, 0.45f, 0.05f, 0.55f, 0.2f, 0.5f, 0.4f, 0.3f, 0.65f,
                0f, 1f, 0.6f, 1f)
        ),
        '3' to listOf(
            line(0.05f, 0.12f, 0.2f, 0f, 0.4f, 0.02f, 0.52f, 0.15f, 0.5f, 0.33f, 0.38f, 0.45f, 0.2f, 0.5f,
                0.4f, 0.55f, 0.54f, 0.68f, 0.54f, 0.85f, 0.4f, 0.98f, 0.2f, 1f, 0.03f, 0.88f)
        ),
        '4' to listOf(line(0.42f, 0f, 0f, 0.68f, 0.6f, 0.68f), line(0.45f, 0.3f, 0.45f, 1f)),
        '5' to listOf(
            line(0.1f, 0f, 0.07f, 0.42f, 0.25f, 0.36f, 0.45f, 0.42f, 0.55f, 0.6f, 0.52f, 0.82f, 0.38f, 0.97f,
                0.2f, 1f, 0.03f, 0.88f),
            line(0.1f, 0f, 0.52f, 0f)
        ),
        '6' to listOf(
            line(0.5f, 0.05f, 0.32f, 0f, 0.14f, 0.18f, 0.04f, 0.5f, 0.06f, 0.8f, 0.2f, 0.98f, 0.38f, 0.98f,
                0.54f, 0.82f, 0.52f, 0.62f, 0.36f, 0.5f, 0.18f, 0.56f, 0.06f, 0.74f)
        ),
        '7' to listOf(line(0f, 0f, 0.6f, 0f, 0.22f, 1f)),
        '8' to listOf(
            line(0.5f, 0.15f, 0.3f, 0f, 0.1f, 0.12f, 0.12f, 0.3f, 0.3f, 0.47f, 0.5f, 0.68f, 0.52f, 0.86f,
                0.3f, 1f, 0.08f, 0.86f, 0.1f, 0.68f, 0.3f, 0.47f, 0.48f, 0.3f, 0.5f, 0.15f)
        ),
        '9' to listOf(
            arc(0.3f, 0.27f, 0.22f, 0.25f, 0f, -360f) +
                line(0.52f, 0.7f, 0.42f, 0.92f, 0.25f, 1f, 0.08f, 0.92f)
        )
    )

    val CHARACTERS: List<Char> = GLYPHS.keys.sorted()

    /**
     * The trajectory of [text] written from left to right at [speed] letter heights a second.
     *
     * With [unseenBetweenStrokes] the model does not see the finger on the way from the end of
     * one stroke to the start of the next (the hand is closed, or the detections are missing):
     * no positions are recorded there, and the path goes straight on at the next stroke.
     * Without it the finger is seen all the time, as the LED of RoFin is, and the way between
     * the strokes is part of the path as it was moved.
     */
    fun write(text: String, unseenBetweenStrokes: Boolean, speed: Float, seed: Long, unsteadiness: Float = 5f): Trajectory {
        val strokes = ArrayList<List<FloatArray>>()
        var offset = 0f
        for (character in text) {
            val glyph = requireNotNull(GLYPHS[character]) { "No shape for '$character'." }
            glyph.forEach { stroke -> strokes.add(stroke.map { floatArrayOf(it[0] + offset, it[1]) }) }
            offset += glyph.maxOf { stroke -> stroke.maxOf { it[0] } } + LETTER_GAP
        }
        val width = offset - LETTER_GAP
        val height = minOf(MAX_HEIGHT, MAX_WIDTH / width)
        val left = (FRAME_WIDTH - width * height) / 2f
        val top = (FRAME_HEIGHT - height) / 2f
        val inFrame = strokes.map { stroke -> stroke.map { floatArrayOf(left + it[0] * height, top + it[1] * height) } }

        val random = Random(seed)
        val step = speed * height / POSITIONS_PER_SECOND
        val interval = (1e9f / POSITIONS_PER_SECOND).toLong()
        val points = ArrayList<TrajectoryPoint>()
        var time = 0L
        fun see(position: FloatArray) {
            points.add(
                TrajectoryPoint(
                    (position[0] + random.nextGaussian().toFloat() * unsteadiness) / FRAME_WIDTH,
                    (position[1] + random.nextGaussian().toFloat() * unsteadiness) / FRAME_HEIGHT,
                    time,
                    0.9f
                )
            )
            time += interval
        }
        if (unseenBetweenStrokes) {
            for (stroke in inFrame) {
                if (points.isNotEmpty()) time += (UNSEEN_SECONDS * 1e9f).toLong()
                everyStep(stroke, step).forEach(::see)
            }
        } else {
            everyStep(inFrame.flatten(), step).forEach(::see)
        }
        return Trajectory(points, FRAME_WIDTH, FRAME_HEIGHT)
    }

    /** The positions on [path] one [step] apart, with its first and its last point. */
    private fun everyStep(path: List<FloatArray>, step: Float): List<FloatArray> {
        val seen = arrayListOf(path.first())
        var untilNext = step
        for (index in 1 until path.size) {
            val from = path[index - 1]
            val to = path[index]
            val length = hypot(to[0] - from[0], to[1] - from[1])
            var along = 0f
            while (length - along >= untilNext) {
                along += untilNext
                seen.add(floatArrayOf(from[0] + (to[0] - from[0]) * along / length, from[1] + (to[1] - from[1]) * along / length))
                untilNext = step
            }
            untilNext -= length - along
        }
        val last = path.last()
        val end = seen.last()
        // The very end of the stroke, unless the last position seen is nearly there already.
        if (hypot(last[0] - end[0], last[1] - end[1]) > step / 4f) seen.add(last)
        return seen
    }
}
