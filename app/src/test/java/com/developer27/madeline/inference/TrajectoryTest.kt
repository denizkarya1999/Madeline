package com.developer27.madeline.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrajectoryTest {
    private fun finger(x: Float, y: Float, confidence: Float = 0.9f) =
        FingerDetection(x - 0.05f, y - 0.05f, x + 0.05f, y + 0.05f, confidence)

    private fun trajectory(vararg xy: Pair<Float, Float>, width: Int = 1080, height: Int = 1920) =
        Trajectory(xy.mapIndexed { index, (x, y) -> TrajectoryPoint(x, y, index * 100_000_000L, 0.9f) }, width, height)

    // ---- TrajectoryRecorder ----

    @Test
    fun `the centres of the fingertip boxes are collected in order`() {
        val recorder = TrajectoryRecorder()
        recorder.startTracking(1080, 1920)
        assertTrue(recorder.isTracking)
        recorder.addDetection(finger(0.2f, 0.3f, 0.8f), 1_000L)
        recorder.addDetection(finger(0.4f, 0.5f, 0.7f), 2_000L)
        val trajectory = recorder.stopTracking()

        assertFalse(recorder.isTracking)
        assertEquals(1080, trajectory.frameWidth)
        assertEquals(1920, trajectory.frameHeight)
        assertEquals(2, trajectory.points.size)
        assertEquals(0.2f, trajectory.points[0].x, 1e-6f)
        assertEquals(0.3f, trajectory.points[0].y, 1e-6f)
        assertEquals(1_000L, trajectory.points[0].timestampNanos)
        assertEquals(0.8f, trajectory.points[0].confidence, 0f)
        assertEquals(0.4f, trajectory.points[1].x, 1e-6f)
        assertEquals(1_000L, trajectory.durationNanos)
    }

    @Test
    fun `nothing is collected before tracking starts or after it stops`() {
        val recorder = TrajectoryRecorder()
        recorder.addDetection(finger(0.1f, 0.1f), 1L)
        recorder.startTracking(1080, 1920)
        recorder.addDetection(finger(0.2f, 0.2f), 2L)
        val trajectory = recorder.stopTracking()
        recorder.addDetection(finger(0.3f, 0.3f), 3L)

        assertEquals(1, trajectory.points.size)
        assertEquals(1, recorder.points.size)
    }

    @Test
    fun `starting again begins an empty trajectory and leaves the returned one alone`() {
        val recorder = TrajectoryRecorder()
        recorder.startTracking(1080, 1920)
        recorder.addDetection(finger(0.2f, 0.2f), 1L)
        val first = recorder.stopTracking()
        recorder.startTracking(1080, 1920)

        assertTrue(recorder.points.isEmpty())
        assertEquals(1, first.points.size)
    }

    @Test
    fun `a trajectory of fewer than two points has no duration`() {
        assertEquals(0L, trajectory().durationNanos)
        assertEquals(0L, trajectory(0.5f to 0.5f).durationNanos)
    }

    // ---- TrajectoryLayout ----

    @Test
    fun `a wide movement fills the image from margin to margin, centred`() {
        // 540 px wide and 96 px high in the frame.
        val placed = TrajectoryLayout.fit(trajectory(0.25f to 0.5f, 0.75f to 0.55f), 224, 20f)
        assertEquals(20f, placed[0], 1e-3f)
        assertEquals(204f, placed[2], 1e-3f)
        // 96 px at the same scale (184 / 540), centred on the middle row.
        val half = 96f * (184f / 540f) / 2f
        assertEquals(112f - half, placed[1], 1e-3f)
        assertEquals(112f + half, placed[3], 1e-3f)
    }

    @Test
    fun `the same movement gives the same image wherever in the frame it was made`() {
        val here = TrajectoryLayout.fit(trajectory(0.1f to 0.1f, 0.3f to 0.2f, 0.2f to 0.3f), 224, 20f)
        val there = TrajectoryLayout.fit(trajectory(0.6f to 0.5f, 0.8f to 0.6f, 0.7f to 0.7f), 224, 20f)
        for (index in here.indices) assertEquals(here[index], there[index], 1e-2f)
    }

    @Test
    fun `the frame's proportions are kept, so equal fractions are not equal distances`() {
        // 0.2 of the width is 216 px, 0.2 of the height is 384 px.
        val placed = TrajectoryLayout.fit(trajectory(0.4f to 0.4f, 0.6f to 0.6f), 224, 20f)
        val width = placed[2] - placed[0]
        val height = placed[3] - placed[1]
        assertEquals(184f, height, 1e-3f)
        assertEquals(184f * 216f / 384f, width, 1e-3f)
    }

    @Test
    fun `a finger held still stays a small mark in the middle`() {
        val placed = TrajectoryLayout.fit(trajectory(0.5f to 0.5f, 0.501f to 0.5f), 224, 20f)
        assertEquals(112f, (placed[0] + placed[2]) / 2f, 1e-3f)
        assertEquals(112f, placed[1], 1e-3f)
        // 1.08 px of movement, drawn at the scale of the smallest movement that fills the image (96 px).
        assertEquals(1.08f * 184f / 96f, placed[2] - placed[0], 1e-2f)
    }

    @Test
    fun `a single point lands in the middle and no points give nothing`() {
        val placed = TrajectoryLayout.fit(trajectory(0.9f to 0.1f), 224, 20f)
        assertEquals(112f, placed[0], 1e-3f)
        assertEquals(112f, placed[1], 1e-3f)
        assertEquals(0, TrajectoryLayout.fit(trajectory(), 224, 20f).size)
    }
}
