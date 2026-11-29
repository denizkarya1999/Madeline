package com.developer27.madeline.inference

/**
 * The Kalman filter Xamera smooths its trace with, for one tracked point: the point is taken
 * to keep its speed from one position to the next, and every position measured is weighed
 * against where that would have put it. The state is the position and the speed in x and in
 * y; what is measured is the position.
 *
 * Xamera runs it with OpenCV. Here it is written out, which is short: x and y do not mix in
 * this model, so each is a filter of two numbers, and both share one covariance.
 *
 * @param processNoise how far the point may leave its steady course between two positions
 * @param measurementNoise how far a measured position may lie off the true one
 */
internal class PointKalmanFilter(
    private val processNoise: Double = TrajectorySmoothing.PROCESS_NOISE,
    private val measurementNoise: Double = TrajectorySmoothing.MEASUREMENT_NOISE
) {
    private var started = false
    private var x = 0.0
    private var y = 0.0
    private var speedX = 0.0
    private var speedY = 0.0

    // The covariance of position and speed, the same for x and for y.
    private var pp = 1.0
    private var ps = 0.0
    private var ss = 1.0

    /** The filtered position, after [filter]. */
    val filteredX: Float get() = x.toFloat()
    val filteredY: Float get() = y.toFloat()

    fun reset() {
        started = false
    }

    /** Takes the next measured position. The first one is taken as it is. */
    fun filter(measuredX: Float, measuredY: Float) {
        if (!started) {
            started = true
            x = measuredX.toDouble()
            y = measuredY.toDouble()
            speedX = 0.0
            speedY = 0.0
            pp = 1.0
            ps = 0.0
            ss = 1.0
            return
        }
        // Predict: one step on at the same speed.
        x += speedX
        y += speedY
        val predictedPp = pp + 2.0 * ps + ss + processNoise
        val predictedPs = ps + ss
        val predictedSs = ss + processNoise

        // Correct: how much of the difference to the measurement is taken over.
        val gainPosition = predictedPp / (predictedPp + measurementNoise)
        val gainSpeed = predictedPs / (predictedPp + measurementNoise)
        val offX = measuredX - x
        val offY = measuredY - y
        x += gainPosition * offX
        y += gainPosition * offY
        speedX += gainSpeed * offX
        speedY += gainSpeed * offY
        pp = (1.0 - gainPosition) * predictedPp
        ps = (1.0 - gainPosition) * predictedPs
        ss = predictedSs - gainSpeed * predictedPs
    }
}

/**
 * Kalman Filter-Based Smoothing of a trajectory, as Xamera's spline trace: every position of
 * the fingertip goes through a Kalman filter, and the filtered positions are joined by a
 * spline, a curve through all of them, in place of straight lines. It is an option, switched
 * on unless Options says otherwise.
 */
object TrajectorySmoothing {
    /**
     * Xamera sets this to 0.0001. Madeline gets a few positions a second, so the finger is
     * much further along at the next one, and a filter that trusts the steady course that
     * much swings wide at every corner of a letter. Measured on a Pixel 8a with writing drawn
     * by rule, of 108 single characters the handwriting model read 100 without a filter, 82
     * with 0.0001, 90 with 0.001, 98 with 0.01 and 101 with 0.1.
     *
     * So it is 0.1: the filter follows the finger closely and takes only a little of the
     * trembling out, and what makes the trajectory smooth to the eye is the curve.
     */
    const val PROCESS_NOISE = 1e-1

    /** As in Xamera. */
    const val MEASUREMENT_NOISE = 1e-2

    /** The curve has this many points for each stretch between two filtered positions. */
    const val POINTS_PER_SEGMENT = 8

    /** [points] with their positions put through the Kalman filter, one after another. */
    fun filtered(points: List<TrajectoryPoint>): List<TrajectoryPoint> {
        val filter = PointKalmanFilter()
        return points.map { point ->
            filter.filter(point.x, point.y)
            point.copy(x = filter.filteredX, y = filter.filteredY)
        }
    }

    /**
     * A curve through every one of [points], with [pointsPerSegment] points for each stretch
     * between two neighbours (a Catmull-Rom spline). The points themselves stay where they
     * are; time and confidence run evenly from each one to the next.
     */
    fun curve(points: List<TrajectoryPoint>, pointsPerSegment: Int = POINTS_PER_SEGMENT): List<TrajectoryPoint> {
        if (points.size < 3 || pointsPerSegment < 2) return points.toList()
        val curve = ArrayList<TrajectoryPoint>((points.size - 1) * pointsPerSegment + 1)
        for (index in 0 until points.size - 1) {
            val before = points[(index - 1).coerceAtLeast(0)]
            val from = points[index]
            val to = points[index + 1]
            val after = points[(index + 2).coerceAtMost(points.size - 1)]
            for (step in 0 until pointsPerSegment) {
                val t = step.toFloat() / pointsPerSegment
                curve.add(
                    TrajectoryPoint(
                        catmullRom(before.x, from.x, to.x, after.x, t),
                        catmullRom(before.y, from.y, to.y, after.y, t),
                        from.timestampNanos + ((to.timestampNanos - from.timestampNanos) * t.toDouble()).toLong(),
                        from.confidence + (to.confidence - from.confidence) * t
                    )
                )
            }
        }
        curve.add(points.last())
        return curve
    }

    /** [trajectory] smoothed: its positions filtered and joined by the curve. */
    fun smooth(trajectory: Trajectory): Trajectory =
        trajectory.copy(points = curve(filtered(trajectory.points)), smoothed = true)

    /** The Catmull-Rom spline through [b] at 0 and [c] at 1, with [a] before and [d] after them. */
    internal fun catmullRom(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (2f * b + (c - a) * t + (2f * a - 5f * b + 4f * c - d) * t2 + (3f * b - a - 3f * c + d) * t3)
    }
}
