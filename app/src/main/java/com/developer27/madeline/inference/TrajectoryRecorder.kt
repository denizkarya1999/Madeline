package com.developer27.madeline.inference

import kotlin.math.max

/**
 * Collects the fingertip positions between Start Tracking and Stop Tracking. A frame in which
 * no finger was found adds nothing, so the path simply continues at the next frame that shows
 * one. Used from one thread only.
 *
 * With Kalman Filter-Based Smoothing every position goes through the Kalman filter as it
 * comes in, and the trajectory handed out at the end is the curve through the filtered
 * positions (see [TrajectorySmoothing]).
 */
class TrajectoryRecorder : TrajectoryTracker {
    private val recorded = ArrayList<TrajectoryPoint>()
    private val filter = PointKalmanFilter()
    private var frameWidth = 0
    private var frameHeight = 0

    var isTracking = false
        private set

    /** Whether the trajectory being tracked, or tracked last, is smoothed. */
    var isSmoothing = false
        private set

    /**
     * The positions tracked so far, filtered when the trajectory is smoothed. The list grows
     * while tracking goes on.
     */
    val points: List<TrajectoryPoint> get() = recorded

    /** Starts a trajectory of the positions as they are detected. */
    override fun startTracking(frameWidth: Int, frameHeight: Int) = startTracking(frameWidth, frameHeight, false)

    fun startTracking(frameWidth: Int, frameHeight: Int, smoothing: Boolean) {
        require(frameWidth > 0 && frameHeight > 0) { "The frame is empty." }
        recorded.clear()
        filter.reset()
        this.frameWidth = frameWidth
        this.frameHeight = frameHeight
        isSmoothing = smoothing
        isTracking = true
    }

    override fun addDetection(detection: FingerDetection, timestampNanos: Long) {
        if (!isTracking) return
        var x = detection.centerX
        var y = detection.centerY
        if (isSmoothing) {
            filter.filter(x, y)
            x = filter.filteredX
            y = filter.filteredY
        }
        recorded.add(TrajectoryPoint(x, y, timestampNanos, detection.confidence))
    }

    override fun stopTracking(): Trajectory {
        isTracking = false
        return if (isSmoothing) {
            Trajectory(TrajectorySmoothing.curve(recorded), frameWidth, frameHeight, smoothed = true)
        } else {
            Trajectory(recorded.toList(), frameWidth, frameHeight)
        }
    }
}

/** Where the points of a trajectory go in the square image the gesture model takes. */
internal object TrajectoryLayout {
    /**
     * A movement smaller than this fraction of the longer side of the frame is drawn at that
     * size instead of being blown up to fill the image: a finger held still stays a small mark.
     */
    const val MIN_EXTENT = 0.05f

    /**
     * The points of [trajectory] as x0, y0, x1, y1, ... in pixels of a [size] x [size] image.
     * The path keeps its proportions, is centred, and is made as large as fits with [margin]
     * pixels left free on every side, so the same gesture gives the same image wherever in the
     * frame, and however large, it was drawn.
     */
    fun fit(trajectory: Trajectory, size: Int, margin: Float): FloatArray {
        val points = trajectory.points
        val placed = FloatArray(points.size * 2)
        if (points.isEmpty()) return placed

        val width = trajectory.frameWidth.toFloat()
        val height = trajectory.frameHeight.toFloat()
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (point in points) {
            val x = point.x * width
            val y = point.y * height
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        val extent = max(max(right - left, bottom - top), MIN_EXTENT * max(width, height))
        val scale = (size - 2f * margin) / extent
        val centreX = (left + right) / 2f
        val centreY = (top + bottom) / 2f
        points.forEachIndexed { index, point ->
            placed[2 * index] = size / 2f + (point.x * width - centreX) * scale
            placed[2 * index + 1] = size / 2f + (point.y * height - centreY) * scale
        }
        return placed
    }
}
