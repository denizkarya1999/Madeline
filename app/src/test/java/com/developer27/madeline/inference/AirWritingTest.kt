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

    /** What the model answered: characters with their probabilities, in any order. */
    private fun readings(vararg answers: Pair<Char, Float>) =
        answers.map { (character, probability) -> HandwritingReading(character, probability) }
            .sortedByDescending { it.probability }

    // ---- One line, whatever the detections ----

    @Test
    fun `the whole trajectory is one path`() {
        // Four positions, each stretch between two of them drawn through four points.
        assertEquals(3 * AirWriting.POINTS_PER_SEGMENT + 1, AirWriting.path(path(0, 1, 2, 3)).size)
    }

    @Test
    fun `frames without a finger do not break the path`() {
        // The model missed the finger for half a second, and later for more than a second.
        val line = AirWriting.path(path(0, 1, 2, 8, 9, 20))
        assertEquals(5 * AirWriting.POINTS_PER_SEGMENT + 1, line.size)
        assertEquals(0.1f * 1000, line.first().x, 1e-3f)
        assertEquals(0.35f * 1000, line.last().x, 1e-3f)
        // The path goes on from where the finger was last seen to where it is seen again.
        assertTrue(line.zipWithNext().all { (from, to) -> to.x >= from.x })
    }

    @Test
    fun `no points give no path`() {
        assertTrue(AirWriting.path(Trajectory(emptyList(), 1080, 1920)).isEmpty())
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

    // ---- The path ----

    @Test
    fun `the path is in pixels of the frame`() {
        val trajectory = Trajectory(
            listOf(
                TrajectoryPoint(0.25f, 0.5f, 7_000_000_000L, 0.9f),
                TrajectoryPoint(0.75f, 0.25f, 7_150_000_000L, 0.9f)
            ),
            1080, 1920
        )
        // A frame is higher than wide: fractions of it would squeeze what was written.
        assertEquals(listOf(PathPoint(270f, 960f), PathPoint(810f, 480f)), AirWriting.path(trajectory))
    }

    @Test
    fun `the curve goes through every fingertip position`() {
        val seen = listOf(PathPoint(0f, 0f), PathPoint(100f, 0f), PathPoint(100f, 100f), PathPoint(0f, 100f))
        val curve = AirWriting.smooth(seen, 4)
        assertEquals(3 * 4 + 1, curve.size)
        seen.forEachIndexed { index, point -> assertEquals(point, curve[index * 4]) }
    }

    @Test
    fun `the curve rounds a corner instead of cutting it`() {
        val corner = listOf(PathPoint(0f, 0f), PathPoint(100f, 0f), PathPoint(100f, 100f))
        val curve = AirWriting.smooth(corner, 4)
        // Half way along the first stretch the straight line is at y = 0; the curve bulges outwards.
        assertTrue(curve[2].y < 0f)
    }

    @Test
    fun `a straight path stays straight and two points stay as they are`() {
        val straight = (0..4).map { PathPoint(it * 10f, it * 20f) }
        AirWriting.smooth(straight, 4).forEach { assertEquals(2f * it.x, it.y, 1e-3f) }
        val two = listOf(PathPoint(0f, 0f), PathPoint(10f, 10f))
        assertSame(two, AirWriting.smooth(two, 4))
    }

    // ---- What was written ----

    @Test
    fun `the most likely reading is what was written`() {
        assertEquals("C", AirWriting.written(readings('C' to 0.9f, 'G' to 0.06f, '6' to 0.04f), ""))
        assertEquals("7", AirWriting.written(readings('7' to 0.55f, 'T' to 0.3f, 'Z' to 0.15f), ""))
    }

    @Test
    fun `a reading the model is not sure of is not taken`() {
        // A scribble: the model spreads its answer over many characters.
        assertNull(AirWriting.written(readings('W' to 0.29f, 'M' to 0.25f, 'N' to 0.24f, '4' to 0.22f), ""))
        assertEquals("W", AirWriting.written(readings('W' to 0.31f, 'M' to 0.25f, 'N' to 0.24f, '4' to 0.2f), ""))
        // Nothing the text before could change: unsure stays unsure.
        assertNull(AirWriting.written(readings('W' to 0.29f, 'M' to 0.25f, 'N' to 0.24f, '4' to 0.22f), "NO"))
        assertNull(AirWriting.written(emptyList(), ""))
    }

    @Test
    fun `a circle is 0 at the beginning and after a digit, and O after a letter`() {
        val circle = readings('O' to 0.6f, '0' to 0.3f, 'Q' to 0.1f)
        assertEquals("0", AirWriting.written(circle, ""))
        assertEquals("0", AirWriting.written(circle, "2"))
        assertEquals("O", AirWriting.written(circle, "N"))
        // Whichever of the two the model itself prefers.
        val zero = readings('0' to 0.7f, 'O' to 0.2f, 'D' to 0.1f)
        assertEquals("0", AirWriting.written(zero, ""))
        assertEquals("O", AirWriting.written(zero, "SOL"))
    }

    @Test
    fun `a stroke down is 1 at the beginning and after a digit, and I after a letter`() {
        val stroke = readings('1' to 0.5f, 'I' to 0.4f, 'L' to 0.1f)
        assertEquals("1", AirWriting.written(stroke, ""))
        assertEquals("1", AirWriting.written(stroke, "20"))
        assertEquals("I", AirWriting.written(stroke, "H"))
    }

    @Test
    fun `what the model gives the two of a pair is added up`() {
        // Neither O nor 0 is the first reading, but together the circle is.
        assertEquals("0", AirWriting.written(readings('Q' to 0.35f, 'O' to 0.33f, '0' to 0.32f), ""))
        // And together they are sure enough to be taken.
        assertEquals("1", AirWriting.written(readings('I' to 0.28f, '1' to 0.27f, 'L' to 0.25f, 'J' to 0.2f), ""))
    }

    @Test
    fun `after a digit a digit is more likely, after a letter a letter`() {
        // An S and a 5 look alike.
        val drawn = readings('S' to 0.5f, '5' to 0.3f, '9' to 0.2f)
        assertEquals("S", AirWriting.written(drawn, ""))
        assertEquals("S", AirWriting.written(drawn, "ME"))
        assertEquals("5", AirWriting.written(drawn, "12"))
        val other = readings('5' to 0.5f, 'S' to 0.3f, '9' to 0.2f)
        assertEquals("5", AirWriting.written(other, ""))
        assertEquals("S", AirWriting.written(other, "ME"))
    }

    @Test
    fun `the other kind is still read when the model is sure of it`() {
        val sure = readings('M' to 0.9f, '4' to 0.06f, 'N' to 0.04f)
        assertEquals("M", AirWriting.written(sure, "2"))
        // 0.6 against three times 0.25
        assertEquals("4", AirWriting.written(readings('M' to 0.6f, '4' to 0.25f, 'N' to 0.15f), "2"))
        // A circle after a digit fits, whichever of the pair the model named.
        assertEquals("0", AirWriting.written(readings('O' to 0.4f, 'D' to 0.35f, 'Q' to 0.25f), "12"))
    }

    @Test
    fun `a text of only circles and strokes down does not say what follows`() {
        val drawn = readings('S' to 0.5f, '5' to 0.3f, '9' to 0.2f)
        // 10 may be the beginning of 105 or of IOS.
        assertEquals("S", AirWriting.written(drawn, "10"))
        // A circle or a stroke after it follows the text as it stands.
        assertEquals("0", AirWriting.written(readings('O' to 0.9f, '0' to 0.1f), "1"))
        assertEquals("I", AirWriting.written(readings('1' to 0.9f, 'I' to 0.1f), "O"))
    }

    // ---- The written text ----

    @Test
    fun `one letter or digit continues the text`() {
        assertEquals("C", AirWriting.append("", "C"))
        assertEquals("CA", AirWriting.append("C", "A"))
        assertEquals("12", AirWriting.append("1", "2"))
        assertEquals("10", AirWriting.append("1", "0"))
    }

    @Test
    fun `a beginning of circles and strokes takes the kind of the first character that tells`() {
        assertEquals("OK", AirWriting.append("0", "K"))
        assertEquals("IN", AirWriting.append("1", "N"))
        assertEquals("IOU", AirWriting.append("10", "U"))
        assertEquals("105", AirWriting.append("10", "5"))
        // After a letter was taken back, a digit turns the beginning into digits again.
        assertEquals("05", AirWriting.append("O", "5"))
        // A text that has told what it is stays as it is.
        assertEquals("B0K", AirWriting.append("B0", "K"))
        assertEquals("OK1", AirWriting.append("OK", "1"))
    }

    @Test
    fun `words and numbers that begin with a circle or a stroke come out right`() {
        fun spell(vararg written: String) = written.fold("") { text, next -> AirWriting.append(text, next) }
        // What written() gives for each: a digit at the beginning, then the kind of the text.
        assertEquals("OK", spell("0", "K"))
        assertEquals("ON", spell("0", "N"))
        assertEquals("ICE", spell("1", "C", "E"))
        assertEquals("100", spell("1", "0", "0"))
        assertEquals("1024", spell("1", "0", "2", "4"))
    }

    @Test
    fun `while readings add up each trajectory adds to the text`() {
        var text = ""
        for (written in listOf("C", "A", "L", "L")) text = AirWriting.after(text, written, adding = true)
        assertEquals("CALL", text)
        // A trajectory that could not be read changes nothing.
        assertEquals("CALL", AirWriting.after(text, null, adding = true))
    }

    @Test
    fun `otherwise each trajectory is the whole prediction`() {
        assertEquals("A", AirWriting.after("C", "A", adding = false))
        assertEquals("0", AirWriting.after("K", "0", adding = false))
        // A trajectory that could not be read leaves no prediction.
        assertEquals("", AirWriting.after("C", null, adding = false))
    }
}
