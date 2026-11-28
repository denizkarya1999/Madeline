package com.developer27.madeline.inference

import java.util.Locale

/**
 * One point of a pen stroke: where the fingertip was, in pixels of the upright camera frame,
 * and when, in milliseconds since the writing began.
 */
data class InkPoint(val x: Float, val y: Float, val timeMillis: Long)

/**
 * Air writing as in RoFin: between Start Tracking and Stop Tracking the finger writes one
 * letter or one digit, and each one is added to the written text. As an option it may write
 * several in one go, such as CALL or 123. This object turns the path of the fingertip into the
 * pen strokes a handwriting model reads, and picks what was written out of what the model
 * read. No Android or ML Kit classes are used here, so it can be unit tested.
 *
 * The finger is the pen. While the Finger Recognition Model sees the fingertip the pen is down.
 * When it has not seen it for longer than [PEN_LIFT_NANOS] (the hand closed, or left the
 * picture) the pen is lifted, and the next point begins a new stroke.
 */
object AirWriting {
    /**
     * The model looks at about 7 frames a second, so two neighbouring points lie about 140 ms
     * apart. It misses the finger in a frame now and then, which doubles that. A gap this long
     * is three or more frames without a finger: the writer has taken the finger away.
     */
    const val PEN_LIFT_NANOS = 500_000_000L

    /**
     * Each stretch between two fingertip positions is drawn through this many points. A touch
     * screen reports a pen about 60 times a second, the Finger Recognition Model the finger
     * about 7 times, which turns every curve into a few straight lines. In the test on a phone
     * the curves made no difference for one character and a small one for several at once.
     */
    const val POINTS_PER_SEGMENT = 4

    /**
     * A path smaller than this fraction of the longer side of the frame in both directions is
     * a finger held still, not writing.
     */
    const val MIN_EXTENT = 0.05f

    /** Whether the fingertip moved far enough in [trajectory] to have written something. */
    fun moved(trajectory: Trajectory): Boolean {
        val points = trajectory.points
        if (points.size < 2) return false
        val width = (points.maxOf { it.x } - points.minOf { it.x }) * trajectory.frameWidth
        val height = (points.maxOf { it.y } - points.minOf { it.y }) * trajectory.frameHeight
        return maxOf(width, height) >= MIN_EXTENT * maxOf(trajectory.frameWidth, trajectory.frameHeight)
    }

    /** The strokes of [trajectory], in the order they were written, as smooth curves. */
    fun strokes(trajectory: Trajectory): List<List<InkPoint>> {
        val points = trajectory.points
        if (points.isEmpty()) return emptyList()
        val began = points.first().timestampNanos
        return split(points).map { stroke ->
            smooth(
                stroke.map { point ->
                    InkPoint(
                        point.x * trajectory.frameWidth,
                        point.y * trajectory.frameHeight,
                        (point.timestampNanos - began) / 1_000_000L
                    )
                },
                POINTS_PER_SEGMENT
            )
        }
    }

    /** Cuts the path wherever the finger was not seen for longer than [penLiftNanos]. */
    fun split(points: List<TrajectoryPoint>, penLiftNanos: Long = PEN_LIFT_NANOS): List<List<TrajectoryPoint>> {
        val strokes = ArrayList<List<TrajectoryPoint>>()
        var from = 0
        for (index in 1 until points.size) {
            if (points[index].timestampNanos - points[index - 1].timestampNanos > penLiftNanos) {
                strokes.add(points.subList(from, index))
                from = index
            }
        }
        if (from < points.size) strokes.add(points.subList(from, points.size))
        return strokes
    }

    /**
     * A curve through every point of [stroke], with [pointsPerSegment] points for each stretch
     * between two neighbours (a Catmull-Rom spline). The points of [stroke] stay where they
     * are, and the time runs evenly from each one to the next.
     */
    fun smooth(stroke: List<InkPoint>, pointsPerSegment: Int): List<InkPoint> {
        if (stroke.size < 3 || pointsPerSegment < 2) return stroke
        val curve = ArrayList<InkPoint>((stroke.size - 1) * pointsPerSegment + 1)
        for (index in 0 until stroke.size - 1) {
            val before = stroke[(index - 1).coerceAtLeast(0)]
            val from = stroke[index]
            val to = stroke[index + 1]
            val after = stroke[(index + 2).coerceAtMost(stroke.size - 1)]
            for (step in 0 until pointsPerSegment) {
                val t = step.toFloat() / pointsPerSegment
                curve.add(
                    InkPoint(
                        spline(before.x, from.x, to.x, after.x, t),
                        spline(before.y, from.y, to.y, after.y, t),
                        from.timeMillis + ((to.timeMillis - from.timeMillis) * t).toLong()
                    )
                )
            }
        }
        curve.add(stroke.last())
        return curve
    }

    /**
     * What was written, picked from the [readings] of the handwriting model (the most likely
     * first), or null when none of them fits: one letter or digit, or with [several] a string
     * of them such as CALL or 123.
     *
     * Whether a shape is a letter or a digit is the model's decision: its first reading that
     * fits is taken. Letters are given as capitals, and one character is expected to be drawn
     * as a capital or a digit. So a small letter that looks like its capital, as o does, is
     * that capital. A small letter with a form of its own was not what was drawn: the model
     * reads a 9 as g before it reads it as 9. The model's next capital or digit is taken then.
     */
    fun written(readings: List<String>, several: Boolean): String? {
        val fitting = readings
            .map { reading -> reading.filterNot { it.isWhitespace() } }
            .filter { text ->
                text.isNotEmpty() && (several || text.length == 1) &&
                    text.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }
            }
        val first = fitting.firstOrNull() ?: return null
        if (first.length == 1 && first[0] in 'a'..'z' && first[0] !in DRAWN_LIKE_THEIR_CAPITAL) {
            fitting.firstOrNull { it.length == 1 && it[0] !in 'a'..'z' }?.let { return it }
        }
        return first.uppercase(Locale.ROOT)
    }

    /** The small letters that have the form of their capital, only smaller. */
    private const val DRAWN_LIKE_THEIR_CAPITAL = "ckopsuvwxyz"

    /**
     * [text] with [written] added to it. A single letter or digit continues the text; a string
     * of several stands apart from what came before it.
     */
    fun append(text: String, written: String): String =
        if (written.length > 1 && text.isNotEmpty()) "$text $written" else text + written

    /** The Catmull-Rom spline through [b] at 0 and [c] at 1, with [a] before and [d] after them. */
    private fun spline(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (2f * b + (c - a) * t + (2f * a - 5f * b + 4f * c - d) * t2 + (3f * b - a - 3f * c + d) * t3)
    }
}
