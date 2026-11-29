package com.developer27.madeline.inference

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.developer27.madeline.R
import kotlin.math.roundToInt

/**
 * Lies over the camera preview and draws what the Finger Recognition Model found in the latest
 * frame: a box round the fingertip, and the path the fingertip has taken while it is tracked.
 * It must cover exactly the view the preview is shown in.
 */
class FingerOverlayView @JvmOverloads constructor(
    context: Context,
    attributes: AttributeSet? = null
) : View(context, attributes) {
    private var detection: FingerDetection? = null
    private var trajectory: List<TrajectoryPoint> = emptyList()
    private var curved = false
    private var frameWidth = 0
    private var frameHeight = 0

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        color = ContextCompat.getColor(context, R.color.yellow)
    }
    private val labelBackground = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.yellow)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.darkBlue)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics)
        typeface = Typeface.DEFAULT_BOLD
    }

    // The path is drawn twice, dark under light, so it stays visible on any background.
    private val pathOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = ContextCompat.getColor(context, R.color.darkBlue)
    }
    private val pathPaint = Paint(pathOutline).apply {
        strokeWidth = dp(4f)
        color = ContextCompat.getColor(context, R.color.white)
    }
    private val startPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.blue)
    }
    private val path = Path()
    private val box = RectF()

    /** Shows what the model found in a frame of [frameWidth] x [frameHeight] pixels, upright. */
    fun show(detection: FingerDetection?, frameWidth: Int, frameHeight: Int) {
        this.detection = detection
        this.frameWidth = frameWidth
        this.frameHeight = frameHeight
        invalidate()
    }

    /**
     * The path to draw. The list may grow afterwards; it is read again on every [show].
     * With [curved] the points are joined by a spline, as a smoothed trajectory is, in place
     * of straight lines.
     */
    fun showTrajectory(points: List<TrajectoryPoint>, curved: Boolean = false) {
        trajectory = points
        this.curved = curved
        invalidate()
    }

    /** The path that is drawn at the moment. */
    internal val shownTrajectory: List<TrajectoryPoint> get() = trajectory

    fun clear() {
        detection = null
        trajectory = emptyList()
        curved = false
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (frameWidth <= 0 || frameHeight <= 0 || width == 0 || height == 0) return
        val shown = PreviewLayout.shownFrame(width.toFloat(), height.toFloat(), frameWidth, frameHeight)
        val left = shown[0]
        val top = shown[1]
        val shownWidth = shown[2]
        val shownHeight = shown[3]

        val points = if (curved) TrajectorySmoothing.curve(trajectory) else trajectory
        if (points.isNotEmpty()) {
            path.rewind()
            points.forEachIndexed { index, point ->
                val x = left + point.x * shownWidth
                val y = top + point.y * shownHeight
                if (index == 0) {
                    // A path of one point would not show: a line to itself draws its round cap.
                    path.moveTo(x, y)
                    path.lineTo(x, y)
                } else {
                    // One line through every position, also across frames that showed no finger.
                    path.lineTo(x, y)
                }
            }
            canvas.drawPath(path, pathOutline)
            canvas.drawPath(path, pathPaint)
            val first = points.first()
            canvas.drawCircle(left + first.x * shownWidth, top + first.y * shownHeight, dp(6f), startPaint)
        }

        val found = detection ?: return
        box.set(
            left + found.left * shownWidth, top + found.top * shownHeight,
            left + found.right * shownWidth, top + found.bottom * shownHeight
        )
        canvas.drawRoundRect(box, dp(4f), dp(4f), boxPaint)

        // The label sits above the box, or below it when there is no room above.
        val label = context.getString(R.string.finger_box_label, (found.confidence * 100).roundToInt())
        val padding = dp(4f)
        val labelWidth = labelPaint.measureText(label) + 2 * padding
        val labelHeight = labelPaint.textSize + 2 * padding
        val labelLeft = box.left.coerceIn(0f, (width - labelWidth).coerceAtLeast(0f))
        val labelTop = if (box.top - labelHeight >= 0f) box.top - labelHeight else box.bottom
        canvas.drawRoundRect(
            labelLeft, labelTop, labelLeft + labelWidth, labelTop + labelHeight,
            dp(4f), dp(4f), labelBackground
        )
        canvas.drawText(label, labelLeft + padding, labelTop + padding - labelPaint.ascent() * 0.9f, labelPaint)
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
