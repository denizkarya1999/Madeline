package com.developer27.madeline.inference

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min

/**
 * Draws a trajectory as the image the ResNet-50-based Gesture Recognition Model takes:
 * 224 x 224 pixels, the path on black.
 *
 * The colour of the path runs from blue where the finger started to yellow where it stopped.
 * Without it a swipe to the left and a swipe to the right would give the same image.
 */
object TrajectoryImage : TrajectoryEncoder {
    /** The input size of ResNet-50. */
    const val SIZE = 224

    private const val MARGIN = 20f
    private const val STROKE = 6f
    private val START_COLOUR = Color.rgb(0, 128, 255)
    private val END_COLOUR = Color.rgb(255, 203, 5)

    override fun encode(trajectory: Trajectory): Bitmap {
        val image = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.BLACK)

        val placed = TrajectoryLayout.fit(trajectory, SIZE, MARGIN)
        val count = placed.size / 2
        if (count == 0) return image

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = STROKE
            strokeCap = Paint.Cap.ROUND
        }
        if (count == 1) {
            paint.color = START_COLOUR
            canvas.drawPoint(placed[0], placed[1], paint)
            return image
        }
        // One segment at a time, each a little further along from the start colour to the end colour.
        for (segment in 0 until count - 1) {
            paint.color = colourAt(segment.toFloat() / (count - 2).coerceAtLeast(1))
            canvas.drawLine(
                placed[2 * segment], placed[2 * segment + 1],
                placed[2 * segment + 2], placed[2 * segment + 3],
                paint
            )
        }
        return image
    }

    /**
     * A saved trajectory image as the model takes it. One that [encode] drew is returned as it
     * is. A picture of another size is fitted into the square in its proportions, on black.
     */
    fun fit(picture: Bitmap): Bitmap {
        if (picture.width == SIZE && picture.height == SIZE) return picture
        val image = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.BLACK)
        val scale = min(SIZE.toFloat() / picture.width, SIZE.toFloat() / picture.height)
        val width = picture.width * scale
        val height = picture.height * scale
        val place = RectF((SIZE - width) / 2f, (SIZE - height) / 2f, (SIZE + width) / 2f, (SIZE + height) / 2f)
        canvas.drawBitmap(picture, null, place, Paint(Paint.FILTER_BITMAP_FLAG))
        return image
    }

    /** The colour of the path at [progress], from 0 at its start to 1 at its end. */
    internal fun colourAt(progress: Float): Int {
        val t = progress.coerceIn(0f, 1f)
        fun mix(from: Int, to: Int) = (from + (to - from) * t + 0.5f).toInt()
        return Color.rgb(
            mix(Color.red(START_COLOUR), Color.red(END_COLOUR)),
            mix(Color.green(START_COLOUR), Color.green(END_COLOUR)),
            mix(Color.blue(START_COLOUR), Color.blue(END_COLOUR))
        )
    }
}
