package com.developer27.madeline.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt

class TrajectorySmoothingTest {
    private fun points(vararg xy: Pair<Float, Float>) =
        xy.mapIndexed { index, (x, y) -> TrajectoryPoint(x, y, index * 200_000_000L, 0.5f + 0.01f * index) }

    private fun finger(x: Float, y: Float) = FingerDetection(x - 0.05f, y - 0.05f, x + 0.05f, y + 0.05f, 0.9f)

    // ---- Kalman filter ----

    @Test
    fun `the first position is taken as it is`() {
        val filtered = TrajectorySmoothing.filtered(points(0.3f to 0.7f))
        assertEquals(0.3f, filtered[0].x, 0f)
        assertEquals(0.7f, filtered[0].y, 0f)
    }

    @Test
    fun `a finger that does not move stays where it is`() {
        val filtered = TrajectorySmoothing.filtered(List(10) { TrajectoryPoint(0.4f, 0.6f, it * 1L, 0.9f) })
        for (point in filtered) {
            assertEquals(0.4f, point.x, 1e-5f)
            assertEquals(0.6f, point.y, 1e-5f)
        }
    }

    @Test
    fun `a steady movement is followed closely`() {
        val steady = points(*Array(12) { 0.1f + 0.05f * it to 0.2f + 0.03f * it })
        val filtered = TrajectorySmoothing.filtered(steady)
        // The filter starts at rest and has caught up after a few positions.
        for (index in 4 until steady.size) {
            assertEquals(steady[index].x, filtered[index].x, 0.002f)
            assertEquals(steady[index].y, filtered[index].y, 0.002f)
        }
    }

    @Test
    fun `time and confidence are left as they were`() {
        val raw = points(0.1f to 0.1f, 0.2f to 0.15f, 0.3f to 0.1f)
        val filtered = TrajectorySmoothing.filtered(raw)
        assertEquals(raw.map { it.timestampNanos }, filtered.map { it.timestampNanos })
        assertEquals(raw.map { it.confidence }, filtered.map { it.confidence })
    }

    @Test
    fun `a little of the trembling of the detections is taken out of a steady movement`() {
        val random = Random(7L)
        val trembling = 0.01f
        val line = List(200) { 0.1f + 0.004f * it }
        val measured = line.map { TrajectoryPoint(it + random.nextGaussian().toFloat() * trembling, 0.5f, 0L, 0.9f) }
        val filtered = TrajectorySmoothing.filtered(measured)

        fun off(points: List<TrajectoryPoint>) =
            sqrt(points.indices.drop(10).map { (points[it].x - line[it]).let { d -> d * d } }.average())
        // Less than was measured, though not by much: the filter is set to follow the finger.
        assertTrue("measured ${off(measured)}, filtered ${off(filtered)}", off(filtered) < 0.99 * off(measured))
    }

    @Test
    fun `a corner is turned without swinging wide`() {
        // An L: seven positions down, six to the right, 0.05 apart.
        val corner = points(
            *Array(7) { 0.2f to 0.2f + 0.05f * it },
            *Array(6) { 0.25f + 0.05f * it to 0.5f }
        )
        val filtered = TrajectorySmoothing.filtered(corner)
        // Below the corner by less than a tenth of a step, and at the end of the L at the end.
        assertTrue(filtered.maxOf { it.y } < 0.5f + 0.012f)
        assertEquals(0.5f, filtered.last().x, 0.005f)
        assertEquals(0.5f, filtered.last().y, 0.005f)
    }

    @Test
    fun `with the noise of Xamera the same corner is swung wide`() {
        // Why the process noise is not Xamera's: at a few positions a second its filter
        // overshoots a corner by most of a step and has not caught up six positions later.
        val filter = PointKalmanFilter(processNoise = 1e-4, measurementNoise = 1e-2)
        var lowest = 0f
        var lastX = 0f
        for (index in 0 until 13) {
            if (index < 7) filter.filter(0.2f, 0.2f + 0.05f * index) else filter.filter(0.25f + 0.05f * (index - 7), 0.5f)
            lowest = maxOf(lowest, filter.filteredY)
            lastX = filter.filteredX
        }
        assertTrue(lowest > 0.5f + 0.04f)
        assertTrue(abs(lastX - 0.5f) > 0.03f)
    }

    // ---- Spline ----

    @Test
    fun `the curve goes through every position and has eight points for each stretch`() {
        val positions = points(0.1f to 0.1f, 0.3f to 0.2f, 0.4f to 0.5f, 0.2f to 0.6f)
        val curve = TrajectorySmoothing.curve(positions)

        assertEquals(3 * TrajectorySmoothing.POINTS_PER_SEGMENT + 1, curve.size)
        positions.forEachIndexed { index, position ->
            assertEquals(position, curve[index * TrajectorySmoothing.POINTS_PER_SEGMENT])
        }
    }

    @Test
    fun `time and confidence run evenly along the curve`() {
        val curve = TrajectorySmoothing.curve(points(0.1f to 0.1f, 0.3f to 0.2f, 0.4f to 0.5f), pointsPerSegment = 4)
        assertEquals(listOf(0L, 50_000_000L, 100_000_000L, 150_000_000L, 200_000_000L), curve.take(5).map { it.timestampNanos })
        assertEquals(0.505f, curve[2].confidence, 1e-6f)
        assertTrue(curve.zipWithNext().all { (a, b) -> a.timestampNanos < b.timestampNanos })
    }

    @Test
    fun `positions on a straight line give a straight curve`() {
        val curve = TrajectorySmoothing.curve(points(0.1f to 0.2f, 0.2f to 0.4f, 0.3f to 0.6f, 0.4f to 0.8f))
        for (point in curve) assertEquals(2f * point.x, point.y, 1e-5f)
    }

    @Test
    fun `a bend is rounded and not cut straight`() {
        // Halfway from the corner of a right angle to its end the curve lies outside the straight line.
        val curve = TrajectorySmoothing.curve(points(0.2f to 0.2f, 0.2f to 0.4f, 0.4f to 0.4f), pointsPerSegment = 2)
        val halfway = curve[1]
        assertTrue(halfway.x < 0.2f)
        assertEquals(0.3f, halfway.y, 0.02f)
    }

    @Test
    fun `one or two positions are left as they are`() {
        val one = points(0.5f to 0.5f)
        val two = points(0.1f to 0.1f, 0.2f to 0.3f)
        assertEquals(one, TrajectorySmoothing.curve(one))
        assertEquals(two, TrajectorySmoothing.curve(two))
        assertTrue(TrajectorySmoothing.curve(emptyList()).isEmpty())
    }

    @Test
    fun `a smoothed trajectory says so and keeps its frame`() {
        val trajectory = Trajectory(points(0.1f to 0.1f, 0.3f to 0.2f, 0.4f to 0.5f), 1080, 1920)
        assertFalse(trajectory.smoothed)
        val smoothed = TrajectorySmoothing.smooth(trajectory)
        assertTrue(smoothed.smoothed)
        assertEquals(1080, smoothed.frameWidth)
        assertEquals(1920, smoothed.frameHeight)
        assertEquals(2 * TrajectorySmoothing.POINTS_PER_SEGMENT + 1, smoothed.points.size)
        assertEquals(trajectory.durationNanos, smoothed.durationNanos)
    }

    // ---- The recorder ----

    @Test
    fun `without smoothing the recorder hands out the positions as they were detected`() {
        val recorder = TrajectoryRecorder()
        recorder.startTracking(1080, 1920, smoothing = false)
        recorder.addDetection(finger(0.2f, 0.2f), 0L)
        recorder.addDetection(finger(0.3f, 0.4f), 1L)
        recorder.addDetection(finger(0.5f, 0.3f), 2L)
        val trajectory = recorder.stopTracking()

        assertFalse(trajectory.smoothed)
        assertEquals(3, trajectory.points.size)
        assertEquals(0.3f, trajectory.points[1].x, 1e-6f)
        assertEquals(0.4f, trajectory.points[1].y, 1e-6f)
    }

    @Test
    fun `with smoothing the positions are filtered as they come in and handed out as the curve`() {
        val detections = listOf(0.2f to 0.2f, 0.3f to 0.4f, 0.5f to 0.3f, 0.6f to 0.5f)
        val recorder = TrajectoryRecorder()
        recorder.startTracking(1080, 1920, smoothing = true)
        assertTrue(recorder.isSmoothing)
        detections.forEachIndexed { index, (x, y) -> recorder.addDetection(finger(x, y), index * 200_000_000L) }

        // While tracking: one filtered position for each detection, as the overlay draws them.
        val expected = TrajectorySmoothing.filtered(
            detections.mapIndexed { index, (x, y) -> TrajectoryPoint(x, y, index * 200_000_000L, 0.9f) }
        )
        assertEquals(expected.size, recorder.points.size)
        expected.forEachIndexed { index, point ->
            assertEquals(point.x, recorder.points[index].x, 1e-6f)
            assertEquals(point.y, recorder.points[index].y, 1e-6f)
        }

        val trajectory = recorder.stopTracking()
        assertTrue(trajectory.smoothed)
        assertEquals(3 * TrajectorySmoothing.POINTS_PER_SEGMENT + 1, trajectory.points.size)
        assertEquals(600_000_000L, trajectory.durationNanos)
    }

    @Test
    fun `each trajectory is filtered from its own first position`() {
        val recorder = TrajectoryRecorder()
        recorder.startTracking(1080, 1920, smoothing = true)
        recorder.addDetection(finger(0.1f, 0.1f), 0L)
        recorder.addDetection(finger(0.9f, 0.9f), 1L)
        recorder.stopTracking()

        recorder.startTracking(1080, 1920, smoothing = true)
        recorder.addDetection(finger(0.5f, 0.5f), 2L)
        // Nothing of the movement before is in it.
        assertEquals(0.5f, recorder.points[0].x, 0f)
        assertEquals(0.5f, recorder.points[0].y, 0f)
    }

    // ---- Air writing ----

    @Test
    fun `a smoothed trajectory goes to the handwriting model as the curve it is`() {
        val trajectory = Trajectory(points(0.1f to 0.1f, 0.3f to 0.2f, 0.4f to 0.5f), 1000, 1000)
        val smoothed = TrajectorySmoothing.smooth(trajectory)

        val stroke = AirWriting.strokes(smoothed).single()
        // Not drawn through a second curve: a point of the stroke for each point of the trajectory.
        assertEquals(smoothed.points.size, stroke.size)
        assertEquals(smoothed.points[5].x * 1000f, stroke[5].x, 1e-3f)
        // One that is not smoothed is still drawn through the curve of the handwriting model.
        assertEquals(2 * AirWriting.POINTS_PER_SEGMENT + 1, AirWriting.strokes(trajectory).single().size)
    }

    @Test
    fun `the curve of two positions is the same list of positions`() {
        val two = points(0.1f to 0.1f, 0.2f to 0.3f)
        // A copy: the recorder goes on adding to its own list.
        assertFalse(TrajectorySmoothing.curve(two) === two)
        assertSame(two[0], TrajectorySmoothing.curve(two)[0])
    }
}
