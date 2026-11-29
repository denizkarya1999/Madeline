package com.developer27.madeline.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AirWritingTest {
    private val frame = 100_000_000L // The model sees the finger about every 100 ms in these tests.

    /** A path with a point at each of [times], in frames, moving a little to the right each time. */
    private fun path(vararg times: Int, width: Int = 1000, height: Int = 2000) = Trajectory(
        times.mapIndexed { index, time -> TrajectoryPoint(0.1f + 0.05f * index, 0.5f, time * frame, 0.9f) },
        width,
        height
    )

    // ---- One stroke, whatever the detections ----

    @Test
    fun `the whole trajectory is one stroke`() {
        val strokes = AirWriting.strokes(path(0, 1, 2, 3))
        assertEquals(1, strokes.size)
        // Four positions, each stretch between two of them drawn through four points.
        assertEquals(3 * AirWriting.POINTS_PER_SEGMENT + 1, strokes[0].size)
    }

    @Test
    fun `frames without a finger do not break the stroke`() {
        // The model missed the finger for half a second, and later for more than a second.
        val trajectory = path(0, 1, 2, 8, 9, 20)
        val stroke = AirWriting.strokes(trajectory).single()
        assertEquals(5 * AirWriting.POINTS_PER_SEGMENT + 1, stroke.size)
        assertEquals(0.1f * 1000, stroke.first().x, 1e-3f)
        assertEquals(0.35f * 1000, stroke.last().x, 1e-3f)
        assertEquals(2000L, stroke.last().timeMillis)
        // The path goes on from where the finger was last seen to where it is seen again.
        assertTrue(stroke.zipWithNext().all { (from, to) -> to.x >= from.x })
    }

    @Test
    fun `no points give no strokes`() {
        assertTrue(AirWriting.strokes(Trajectory(emptyList(), 1080, 1920)).isEmpty())
    }

    @Test
    fun `a finger held still has not written anything`() {
        val still = Trajectory((0..9).map { TrajectoryPoint(0.5f + 0.001f * it, 0.5f, it * frame, 0.9f) }, 1080, 1920)
        assertTrue(!AirWriting.moved(still))
        assertTrue(!AirWriting.moved(path(0)))
        assertTrue(!AirWriting.moved(Trajectory(emptyList(), 1080, 1920)))
        // 0.05 x 3 = 15% of the width of 1000, which is 7.5% of the longer side.
        assertTrue(AirWriting.moved(path(0, 1, 2, 3)))
    }

    // ---- Strokes ----

    @Test
    fun `strokes are in pixels of the frame and their time starts at zero`() {
        val trajectory = Trajectory(
            listOf(
                TrajectoryPoint(0.25f, 0.5f, 7_000_000_000L, 0.9f),
                TrajectoryPoint(0.75f, 0.25f, 7_150_000_000L, 0.9f)
            ),
            1080, 1920
        )
        val stroke = AirWriting.strokes(trajectory).single()
        assertEquals(InkPoint(270f, 960f, 0L), stroke.first())
        assertEquals(InkPoint(810f, 480f, 150L), stroke.last())
    }

    @Test
    fun `the curve goes through every fingertip position`() {
        val seen = listOf(
            InkPoint(0f, 0f, 0L), InkPoint(100f, 0f, 100L), InkPoint(100f, 100f, 200L), InkPoint(0f, 100f, 300L)
        )
        val curve = AirWriting.smooth(seen, 4)
        assertEquals(3 * 4 + 1, curve.size)
        seen.forEachIndexed { index, point -> assertEquals(point, curve[index * 4]) }
    }

    @Test
    fun `the curve rounds a corner instead of cutting it`() {
        val corner = listOf(InkPoint(0f, 0f, 0L), InkPoint(100f, 0f, 100L), InkPoint(100f, 100f, 200L))
        val curve = AirWriting.smooth(corner, 4)
        // Half way along the first stretch the straight line is at y = 0; the curve bulges outwards.
        assertTrue(curve[2].y < 0f)
        assertEquals(50L, curve[2].timeMillis)
        assertTrue(curve.zipWithNext().all { (from, to) -> to.timeMillis >= from.timeMillis })
    }

    @Test
    fun `a straight path stays straight and two points stay as they are`() {
        val straight = (0..4).map { InkPoint(it * 10f, it * 20f, it * 100L) }
        AirWriting.smooth(straight, 4).forEach { assertEquals(2f * it.x, it.y, 1e-3f) }
        val two = listOf(InkPoint(0f, 0f, 0L), InkPoint(10f, 10f, 100L))
        assertSame(two, AirWriting.smooth(two, 4))
    }

    // ---- What was written ----

    @Test
    fun `the first reading that is one letter or digit is taken`() {
        assertEquals("C", AirWriting.written(listOf("C", "c", "("), several = false))
        assertEquals("7", AirWriting.written(listOf("7", "T", "1"), several = false))
    }

    @Test
    fun `whether it is a letter or a digit is left to the model`() {
        assertEquals("O", AirWriting.written(listOf("O", "0", "o"), several = false))
        assertEquals("0", AirWriting.written(listOf("0", "O", "o"), several = false))
    }

    @Test
    fun `letters are given as capitals`() {
        assertEquals("A", AirWriting.written(listOf("a", "A"), several = false))
        assertEquals("CALL", AirWriting.written(listOf("Call", "CALL"), several = true))
    }

    @Test
    fun `a small letter with a form of its own gives way to the next capital or digit`() {
        // What the model answered on a Pixel 8a for a 9 and a Q drawn in the air.
        assertEquals("9", AirWriting.written(listOf("g", "9", "s", "S", "5", "G", "a"), several = false))
        assertEquals("Q", AirWriting.written(listOf("a", "Q", "o", "0", "O", "e", "q"), several = false))
        // A stroke down is not a capital L.
        assertEquals("I", AirWriting.written(listOf("l", "I", "1"), several = false))
        // The same for one character drawn while several at once are allowed.
        assertEquals("9", AirWriting.written(listOf("g", "9", "go", "S"), several = true))
    }

    @Test
    fun `a small letter that looks like its capital is that capital`() {
        assertEquals("C", AirWriting.written(listOf("c", "C", "o", "a", "e", "cl", "Cl"), several = false))
        // After a letter the model reads a circle as o: that stays a letter, the 0 behind it is not taken.
        assertEquals("O", AirWriting.written(listOf("o", "0", "O"), several = false))
        assertEquals("S", AirWriting.written(listOf("s", "5", "S"), several = false))
    }

    @Test
    fun `a small letter is taken as its capital when the model offers nothing else`() {
        assertEquals("A", AirWriting.written(listOf("a", "t", "Al", "An"), several = false))
    }

    @Test
    fun `a reading of several characters is not replaced by a later one in capitals`() {
        assertEquals("HELLO", AirWriting.written(listOf("hello", "4110", "HELLO"), several = true))
    }

    @Test
    fun `signs and longer readings are passed over for one letter or digit`() {
        assertEquals("L", AirWriting.written(listOf("(", "Li", "L", "1"), several = false))
        assertNull(AirWriting.written(listOf(".", "--", "lo"), several = false))
        assertNull(AirWriting.written(emptyList(), several = false))
    }

    @Test
    fun `with the option several letters or digits are read at once`() {
        assertEquals("CALL", AirWriting.written(listOf("CALL", "CAll"), several = true))
        assertEquals("123", AirWriting.written(listOf("123", "l23"), several = true))
        assertEquals("C", AirWriting.written(listOf("C"), several = true))
        // A reading in separate letters is the same word; one with a sign in it is passed over.
        assertEquals("CALL", AirWriting.written(listOf("C ALL"), several = true))
        assertEquals("HELLO", AirWriting.written(listOf("HELLO!", "HELLO"), several = true))
        assertNull(AirWriting.written(listOf("...", " "), several = true))
    }

    // ---- The written text ----

    @Test
    fun `one letter or digit continues the text`() {
        assertEquals("C", AirWriting.append("", "C"))
        assertEquals("CA", AirWriting.append("C", "A"))
        assertEquals("12", AirWriting.append("1", "2"))
    }

    @Test
    fun `several at once stand apart from the text before them`() {
        assertEquals("CALL", AirWriting.append("", "CALL"))
        assertEquals("CALL 123", AirWriting.append("CALL", "123"))
    }

    @Test
    fun `while readings add up each trajectory adds to the text`() {
        var text = ""
        for (written in listOf("C", "A", "L", "L")) text = AirWriting.after(text, written, adding = true)
        assertEquals("CALL", text)
        // A trajectory that could not be read changes nothing.
        assertEquals("CALL", AirWriting.after(text, null, adding = true))
        assertEquals("CALL 911", AirWriting.after(text, "911", adding = true))
    }

    @Test
    fun `otherwise each trajectory is the whole prediction`() {
        assertEquals("A", AirWriting.after("C", "A", adding = false))
        assertEquals("123", AirWriting.after("C", "123", adding = false))
        // A trajectory that could not be read leaves no prediction.
        assertEquals("", AirWriting.after("C", null, adding = false))
    }
}
