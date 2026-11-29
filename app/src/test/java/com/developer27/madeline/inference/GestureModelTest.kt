package com.developer27.madeline.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GestureModelTest {

    // ---- GestureInput ----

    @Test
    fun `the input is the trajectory image as three planes`() {
        assertEquals(TrajectoryImage.SIZE, GestureInput.SIDE)
        assertEquals(224 * 224, GestureInput.PLANE)
        assertEquals(3 * 224 * 224, GestureInput.SIZE)
    }

    @Test
    fun `a pixel is written to the red, the green and the blue plane`() {
        val argb = IntArray(GestureInput.PLANE) { 0xFF000000.toInt() }
        // Maize, the colour a path ends in, as the second pixel of the first row.
        argb[1] = 0xFFFFCB05.toInt()
        val input = FloatArray(GestureInput.SIZE)

        GestureInput.write(argb, input)

        // Brought to the range ResNet-50 was pretrained with: value minus mean, over the spread.
        assertEquals((1f - 0.485f) / 0.229f, input[1], 0.0001f)
        assertEquals((203 / 255f - 0.456f) / 0.224f, input[GestureInput.PLANE + 1], 0.0001f)
        assertEquals((5 / 255f - 0.406f) / 0.225f, input[2 * GestureInput.PLANE + 1], 0.0001f)
        // Black, the background of a trajectory image.
        assertEquals(-0.485f / 0.229f, input[0], 0.0001f)
        assertEquals(-0.456f / 0.224f, input[GestureInput.PLANE], 0.0001f)
        assertEquals(-0.406f / 0.225f, input[2 * GestureInput.PLANE], 0.0001f)
    }

    @Test
    fun `a picture or a buffer that is too small is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            GestureInput.write(IntArray(GestureInput.PLANE - 1), FloatArray(GestureInput.SIZE))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GestureInput.write(IntArray(GestureInput.PLANE), FloatArray(GestureInput.SIZE - 1))
        }
    }

    // ---- GestureOutput ----

    @Test
    fun `labels are read one on a line`() {
        assertEquals(
            listOf("Circle", "Swipe Left", "Swipe Right"),
            GestureOutput.labels("Circle\nSwipe Left\r\n\n  Swipe Right  \n")
        )
        assertEquals(emptyList<String>(), GestureOutput.labels(" \n"))
    }

    @Test
    fun `the highest score is the gesture and its share after softmax the confidence`() {
        val prediction = GestureOutput.best(floatArrayOf(1f, 3f, 2f), listOf("Circle", "Swipe Left", "Swipe Right"))

        assertEquals("Swipe Left", prediction.label)
        // e^3 / (e^1 + e^3 + e^2)
        assertEquals(0.6652f, prediction.confidence, 0.0001f)
    }

    @Test
    fun `of equal scores the first gesture stays and the confidence is shared`() {
        val prediction = GestureOutput.best(floatArrayOf(0.5f, 0.5f), listOf("Circle", "Square"))

        assertEquals("Circle", prediction.label)
        assertEquals(0.5f, prediction.confidence, 0.0001f)
    }

    @Test
    fun `large scores do not overflow`() {
        val prediction = GestureOutput.best(floatArrayOf(-900f, 1200f, 1199f), listOf("A", "B", "C"))

        assertEquals("B", prediction.label)
        // e^0 / (e^0 + e^-1): the far lower score adds nothing.
        assertEquals(0.7311f, prediction.confidence, 0.0001f)
    }

    @Test
    fun `a model that answers for another number of gestures than there are labels is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            GestureOutput.best(floatArrayOf(1f, 2f, 3f), listOf("Circle", "Square"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            GestureOutput.best(FloatArray(0), emptyList())
        }
    }
}
