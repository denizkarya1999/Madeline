package com.developer27.madeline.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The picture the Handwriting Recognition Model is given, and the reading of its answer.
 *
 * The files under `resources/handwriting` hold a path and two pictures together with the
 * 28 x 28 picture each has to become. Those were made on a computer by the rules the drawing
 * was tuned and measured with, so the app draws what was measured.
 */
class HandwritingModelTest {
    private val side = HandwritingInput.SIDE

    private fun lines(name: String): List<String> =
        requireNotNull(javaClass.getResourceAsStream("/handwriting/$name")) { "$name is missing." }
            .bufferedReader().use { it.readLines() }

    /** The 28 x 28 picture in the last 28 of [lines]. */
    private fun expected(lines: List<String>): FloatArray =
        lines.takeLast(side).flatMap { row -> row.trim().split(" ").map(String::toFloat) }.toFloatArray()

    /** A picture file: its size, its grey values from 0 to 255, and the picture it has to become. */
    private class PictureFile(val width: Int, val height: Int, val grey: FloatArray, val expected: FloatArray)

    private fun pictureFile(name: String): PictureFile {
        val lines = lines(name)
        val (width, height) = lines[0].split(" ").map(String::toInt)
        val grey = lines.subList(1, 1 + height).flatMap { row -> row.split(" ").map { it.toFloat() / 255f } }
        return PictureFile(width, height, grey.toFloatArray(), expected(lines))
    }

    private fun assertSamePicture(expected: FloatArray, actual: FloatArray, tolerance: Float = 2e-3f) {
        assertEquals(expected.size, actual.size)
        for (index in expected.indices) {
            assertEquals("pixel ${index % side}, ${index / side}", expected[index], actual[index], tolerance)
        }
    }

    private fun at(picture: FloatArray, x: Int, y: Int) = picture[y * side + x]

    // ---- The picture of a path ----

    @Test
    fun `a path is drawn 20 pixels large in the middle of the picture`() {
        // A stroke from left to right, somewhere in a camera frame.
        val picture = HandwritingInput.fromPath(listOf(PathPoint(100f, 700f), PathPoint(900f, 700f)))
        assertEquals(HandwritingInput.SIZE, picture.size)
        assertEquals(1f, picture.max(), 0f)
        // It runs along the middle row, from column 4 to column 24.
        for (x in 5..22) assertTrue("column $x", at(picture, x, 14) > 0.8f || at(picture, x, 13) > 0.8f)
        assertTrue(at(picture, 0, 14) < 0.01f && at(picture, 27, 14) < 0.01f)
        // About 2.5 pixels wide: nothing three rows off the line.
        for (x in 0 until side) assertTrue(at(picture, x, 10) < 0.01f && at(picture, x, 17) < 0.01f)
        // Its edge is soft, not a step.
        assertTrue(at(picture, 14, 12) > 0.05f && at(picture, 14, 12) < 0.8f)
    }

    @Test
    fun `only the form of a path counts, not where and how large it was drawn`() {
        val small = listOf(PathPoint(10f, 10f), PathPoint(40f, 10f), PathPoint(20f, 60f))
        val large = small.map { PathPoint(300f + 7f * it.x, 900f + 7f * it.y) }
        val one = HandwritingInput.fromPath(small)
        val other = HandwritingInput.fromPath(large)
        val difference = one.indices.sumOf { abs(one[it] - other[it]).toDouble() } / one.size
        assertTrue("mean difference $difference", difference < 0.003)
    }

    @Test
    fun `a trajectory is drawn as it was when the drawing was measured`() {
        val lines = lines("path.txt")
        val (width, height) = lines[0].split(" ").map(String::toInt)
        val points = lines[1].split(" ").mapIndexed { index, point ->
            val (x, y) = point.split(",").map(String::toFloat)
            TrajectoryPoint(x, y, index * 133_000_000L, 0.9f)
        }
        // Not smoothed: the positions are joined by the curve first, then drawn.
        val picture = HandwritingInput.fromPath(AirWriting.path(Trajectory(points, width, height)))
        assertSamePicture(expected(lines), picture)
    }

    @Test
    fun `one point is a dot and no points are an empty picture`() {
        val dot = HandwritingInput.fromPath(listOf(PathPoint(321f, 123f)))
        assertEquals(1f, at(dot, 14, 14).coerceAtLeast(at(dot, 13, 13)), 0f)
        assertTrue(at(dot, 10, 14) < 0.01f && at(dot, 14, 18) < 0.01f)
        assertTrue(HandwritingInput.fromPath(emptyList()).all { it == 0f })
    }

    // ---- The picture of a picture ----

    @Test
    fun `thin dark writing on paper becomes soft white writing on black`() {
        val file = pictureFile("picture-thin.txt")
        val picture = HandwritingInput.fromPicture(file.grey, file.width, file.height)
        assertNotNull(picture)
        assertSamePicture(file.expected, picture!!)
        // The paper is black now, and the 7 fills 20 of the 28 pixels from top to bottom.
        assertEquals(0f, at(picture, 0, 0), 0f)
        assertTrue((0 until side).any { at(picture, it, 4) > 0.5f } && (0 until side).any { at(picture, it, 23) > 0.5f })
        assertTrue((0 until side).all { at(picture, it, 1) < 0.01f && at(picture, it, 26) < 0.01f })
    }

    @Test
    fun `broad writing is taken as it is`() {
        val file = pictureFile("picture-thick.txt")
        val picture = HandwritingInput.fromPicture(file.grey, file.width, file.height)
        assertNotNull(picture)
        assertSamePicture(file.expected, picture!!)
    }

    @Test
    fun `dark on light is read like light on dark`() {
        val file = pictureFile("picture-thick.txt")
        val inverted = FloatArray(file.grey.size) { 1f - file.grey[it] }
        val picture = HandwritingInput.fromPicture(inverted, file.width, file.height)
        assertNotNull(picture)
        assertSamePicture(file.expected, picture!!)
    }

    @Test
    fun `a picture without writing gives nothing to read`() {
        assertNull(HandwritingInput.fromPicture(FloatArray(40 * 30) { 0.8f }, 40, 30))
        // A faint shadow is not writing.
        val shadow = FloatArray(40 * 30) { if (it % 40 in 10..20) 0.7f else 0.8f }
        assertNull(HandwritingInput.fromPicture(shadow, 40, 30))
        assertThrows(IllegalArgumentException::class.java) { HandwritingInput.fromPicture(FloatArray(0), 0, 0) }
    }

    @Test
    fun `writing is thin when hardly any of it lies inside a stroke`() {
        val hairline = FloatArray(HandwritingInput.SIZE)
        for (y in 4..23) hairline[y * side + 14] = 1f
        assertEquals(0f, HandwritingInput.innerShare(hairline), 0f)

        val block = FloatArray(HandwritingInput.SIZE)
        for (y in 10..15) for (x in 10..15) block[y * side + x] = 1f
        // Of the 36 pixels the 16 in the middle have all four neighbours.
        assertEquals(16f / 36f, HandwritingInput.innerShare(block), 1e-6f)
        assertEquals(0f, HandwritingInput.innerShare(FloatArray(HandwritingInput.SIZE)), 0f)
    }

    @Test
    fun `softening keeps the strongest pixel at one and spreads a little to its neighbours`() {
        val point = FloatArray(HandwritingInput.SIZE)
        point[14 * side + 14] = 1f
        val soft = HandwritingInput.soften(point)
        assertEquals(1f, at(soft, 14, 14), 0f)
        assertEquals(at(soft, 13, 14), at(soft, 15, 14), 1e-6f)
        assertEquals(at(soft, 14, 13), at(soft, 15, 14), 1e-6f)
        // A deviation of 0.6 pixels: a quarter of the middle next to it, almost nothing two away.
        assertEquals(0.2494f, at(soft, 15, 14), 1e-3f)
        assertTrue(at(soft, 16, 14) < 0.005f)
        assertEquals(0f, at(soft, 17, 14), 0f)
    }

    // ---- The answer of the model ----

    @Test
    fun `the labels file names one character for each line`() {
        assertEquals(listOf('0', '1', 'A', 'Z'), HandwritingOutput.labels("0\n1\nA\r\nZ\n\n"))
        assertTrue(HandwritingOutput.labels("\n \n").isEmpty())
        assertThrows(IllegalArgumentException::class.java) { HandwritingOutput.labels("0\nten\n") }
    }

    @Test
    fun `scores become probabilities, the most likely first`() {
        val readings = HandwritingOutput.readings(floatArrayOf(1f, 3f, 2f), listOf('A', 'B', 'C'))
        assertEquals(listOf('B', 'C', 'A'), readings.map { it.character })
        assertEquals(1f, readings.sumOf { it.probability.toDouble() }.toFloat(), 1e-6f)
        // e^3 / (e + e^2 + e^3)
        assertEquals(0.66524f, readings[0].probability, 1e-4f)
        assertEquals(0.24473f, readings[1].probability, 1e-4f)
    }

    @Test
    fun `large scores do not overflow`() {
        val readings = HandwritingOutput.readings(floatArrayOf(1000f, 999f, -1000f), listOf('7', '1', 'T'))
        assertEquals('7', readings[0].character)
        assertEquals(0.73106f, readings[0].probability, 1e-4f)
        assertEquals(0f, readings[2].probability, 0f)
    }

    @Test
    fun `the scores must be one for each label`() {
        assertThrows(IllegalArgumentException::class.java) {
            HandwritingOutput.readings(floatArrayOf(1f, 2f), listOf('A', 'B', 'C'))
        }
        assertThrows(IllegalArgumentException::class.java) { HandwritingOutput.readings(FloatArray(0), emptyList()) }
    }
}
