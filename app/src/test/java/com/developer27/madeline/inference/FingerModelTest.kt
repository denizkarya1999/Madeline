package com.developer27.madeline.inference

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FingerModelTest {

    // ---- FrameFit ----

    @Test
    fun `a full HD portrait frame gets 12 grey pixels on each side`() {
        val fit = FrameFit.of(1080, 1920)
        assertEquals(360, fit.contentWidth)
        assertEquals(640, fit.contentHeight)
        assertEquals(12, fit.offsetX)
        assertEquals(0, fit.offsetY)
    }

    @Test
    fun `a frame already at its fitted size is fitted to that same size`() {
        assertEquals(FrameFit(360, 640), FrameFit.of(360, 640))
        assertEquals(FrameFit(384, 512), FrameFit.of(384, 512))
    }

    @Test
    fun `a wider frame fills the width and gets grey above and below`() {
        val fit = FrameFit.of(1080, 1440)
        assertEquals(384, fit.contentWidth)
        assertEquals(512, fit.contentHeight)
        assertEquals(0, fit.offsetX)
        assertEquals(64, fit.offsetY)
    }

    @Test
    fun `a small frame is enlarged to fill the input`() {
        assertEquals(FrameFit(360, 640), FrameFit.of(180, 320))
    }

    @Test
    fun `a box in the input maps back to fractions of the frame`() {
        val fit = FrameFit.of(1080, 1920)
        // Centre of the input, 36 x 64 pixels: a tenth of the frame each way.
        val found = fit.toFrame(FingerCandidate(192f, 320f, 36f, 64f, 0.9f))
        assertNotNull(found)
        assertEquals(0.45f, found!!.left, 1e-4f)
        assertEquals(0.45f, found.top, 1e-4f)
        assertEquals(0.55f, found.right, 1e-4f)
        assertEquals(0.55f, found.bottom, 1e-4f)
        assertEquals(0.5f, found.centerX, 1e-4f)
        assertEquals(0.5f, found.centerY, 1e-4f)
        assertEquals(0.9f, found.confidence, 0f)
    }

    @Test
    fun `a box reaching into the grey padding is cut at the edge of the frame`() {
        val fit = FrameFit.of(1080, 1920)
        val found = fit.toFrame(FingerCandidate(12f, 320f, 24f, 64f, 0.5f))
        assertNotNull(found)
        assertEquals(0f, found!!.left, 0f)
        assertEquals(12f / 360f, found.right, 1e-5f)
    }

    @Test
    fun `a box that lies wholly in the grey padding is not a finger`() {
        val fit = FrameFit.of(1080, 1920)
        assertNull(fit.toFrame(FingerCandidate(5f, 320f, 8f, 64f, 0.5f)))
    }

    // ---- FingerInput ----

    @Test
    fun `a frame is written between the grey padding as red, green and blue planes`() {
        val fit = FrameFit.of(1080, 1920)
        val argb = IntArray(fit.contentWidth * fit.contentHeight) { 0xFF_FF_80_00.toInt() }
        // The last pixel of the first row is pure blue.
        argb[fit.contentWidth - 1] = 0xFF_00_00_FF.toInt()
        val input = FloatArray(FingerInput.SIZE)
        FingerInput.clear(input)
        FingerInput.write(argb, fit, input)

        val grey = 114f / 255f
        val plane = FingerInput.PLANE
        // Padding: untouched on both sides, in all three planes.
        for (column in listOf(0, 11, 372, 383)) {
            assertEquals(grey, input[column], 0f)
            assertEquals(grey, input[plane + column], 0f)
            assertEquals(grey, input[2 * plane + column], 0f)
        }
        // First pixel of the frame: orange.
        assertEquals(1f, input[12], 0f)
        assertEquals(128f / 255f, input[plane + 12], 1e-6f)
        assertEquals(0f, input[2 * plane + 12], 0f)
        // Last pixel of the first row: blue.
        assertEquals(0f, input[371], 0f)
        assertEquals(0f, input[plane + 371], 0f)
        assertEquals(1f, input[2 * plane + 371], 0f)
        // Last row of the frame is the last row of the input.
        val lastRow = (FingerInput.HEIGHT - 1) * FingerInput.WIDTH
        assertEquals(grey, input[lastRow + 11], 0f)
        assertEquals(1f, input[lastRow + 12], 0f)
    }

    // ---- FingerOutput ----

    /** A 1 x 5 x N answer from rows of (centre x, centre y, width, height, score). */
    private fun output(vararg candidates: FloatArray): FloatArray {
        val count = candidates.size
        val values = FloatArray(FingerOutput.ROWS * count)
        candidates.forEachIndexed { index, candidate ->
            for (row in 0 until FingerOutput.ROWS) values[row * count + index] = candidate[row]
        }
        return values
    }

    @Test
    fun `the most confident candidate is the finger`() {
        val best = FingerOutput.best(
            output(
                floatArrayOf(10f, 20f, 30f, 40f, 0.30f),
                floatArrayOf(100f, 200f, 50f, 60f, 0.92f),
                floatArrayOf(101f, 201f, 51f, 61f, 0.80f)
            )
        )
        assertEquals(FingerCandidate(100f, 200f, 50f, 60f, 0.92f), best)
    }

    @Test
    fun `no candidate above the threshold means no finger`() {
        assertNull(
            FingerOutput.best(
                output(
                    floatArrayOf(10f, 20f, 30f, 40f, 0.10f),
                    floatArrayOf(100f, 200f, 50f, 60f, 0.249f)
                )
            )
        )
    }

    @Test
    fun `a candidate exactly at the threshold counts`() {
        val best = FingerOutput.best(output(floatArrayOf(10f, 20f, 30f, 40f, 0.25f)))
        assertEquals(0.25f, best!!.score, 0f)
    }

    @Test
    fun `of equally confident candidates the first is kept`() {
        val best = FingerOutput.best(
            output(
                floatArrayOf(1f, 1f, 1f, 1f, 0.7f),
                floatArrayOf(2f, 2f, 2f, 2f, 0.7f)
            )
        )
        assertEquals(1f, best!!.centerX, 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an answer that is not five rows is refused`() {
        FingerOutput.best(FloatArray(7))
    }

    @Test
    fun `the model's real output size is read as 5040 candidates`() {
        val values = FloatArray(5 * 5040)
        values[4 * 5040 + 4000] = 0.6f
        values[4000] = 111f
        values[5040 + 4000] = 222f
        values[2 * 5040 + 4000] = 33f
        values[3 * 5040 + 4000] = 44f
        assertEquals(FingerCandidate(111f, 222f, 33f, 44f, 0.6f), FingerOutput.best(values))
    }

    // ---- PreviewLayout ----

    @Test
    fun `a frame narrower than the view is shown with bars on its sides`() {
        // 9:16 frame in a 1080 x 1500 view: the height is the limit.
        val shown = PreviewLayout.shownFrame(1080f, 1500f, 1080, 1920)
        assertArrayEquals(floatArrayOf(118.125f, 0f, 843.75f, 1500f), shown, 1e-3f)
    }

    @Test
    fun `a frame wider than the view is shown with bars above and below`() {
        val shown = PreviewLayout.shownFrame(1080f, 2400f, 1080, 1920)
        assertArrayEquals(floatArrayOf(0f, 240f, 1080f, 1920f), shown, 1e-3f)
    }
}
