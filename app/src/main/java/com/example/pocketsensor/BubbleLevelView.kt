package com.example.pocketsensor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.hypot
import kotlin.math.min

class BubbleLevelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var levelMode: Int = 0 // 0=FLAT, 1=SIDE_H (horizontal edge), 2=SIDE_V (vertical edge)
        set(value) {
            field = value
            invalidate()
        }

    private var tiltXDeg: Float = 0f
    private var tiltYDeg: Float = 0f
    private var edgeDeg: Float = 0f
    private var isBalanced: Boolean = true

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = ContextCompat.getColor(context, R.color.canvas_stroke)
    }

    private val fillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.canvas_bg)
    }

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = ContextCompat.getColor(context, R.color.canvas_grid)
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = ContextCompat.getColor(context, R.color.canvas_tick_muted)
    }

    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#10B981")
    }

    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#10B981")
    }

    private val bubbleHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(95, 255, 255, 255)
    }

    private val tubeRect = RectF()

    fun updateAngles(xDeg: Float, yDeg: Float, balanced: Boolean, edgeAngleDeg: Float = 0f) {
        tiltXDeg = xDeg
        tiltYDeg = yDeg
        edgeDeg = edgeAngleDeg
        isBalanced = balanced
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        when (levelMode) {
            1 -> drawHorizontalTube(canvas, cx, cy)
            2 -> drawVerticalTube(canvas, cx, cy)
            else -> drawFlatBullseye(canvas, cx, cy)
        }
    }

    private fun drawFlatBullseye(canvas: Canvas, cx: Float, cy: Float) {
        val maxRadius = min(width, height) / 2f - 24f
        if (maxRadius <= 0f) return

        canvas.drawCircle(cx, cy, maxRadius, fillBgPaint)
        canvas.drawCircle(cx, cy, maxRadius, ringPaint)
        canvas.drawCircle(cx, cy, maxRadius * 0.65f, crosshairPaint)
        canvas.drawCircle(cx, cy, maxRadius * 0.30f, crosshairPaint)

        canvas.drawLine(cx - maxRadius, cy, cx + maxRadius, cy, crosshairPaint)
        canvas.drawLine(cx, cy - maxRadius, cx, cy + maxRadius, crosshairPaint)

        val bubbleRadius = maxRadius * 0.16f
        val targetRadius = bubbleRadius + 10f
        targetPaint.color = if (isBalanced) {
            Color.parseColor("#10B981")
        } else {
            ContextCompat.getColor(context, R.color.canvas_tick_muted)
        }
        canvas.drawCircle(cx, cy, targetRadius, targetPaint)

        val usableRadius = maxRadius - bubbleRadius - 8f
        val normX = (tiltXDeg / 30f).coerceIn(-1f, 1f)
        val normY = (tiltYDeg / 30f).coerceIn(-1f, 1f)
        var dx = -normX * usableRadius
        var dy = normY * usableRadius

        val dist = hypot(dx, dy)
        if (dist > usableRadius) {
            dx = dx / dist * usableRadius
            dy = dy / dist * usableRadius
        }

        bubblePaint.color = if (isBalanced) Color.parseColor("#10B981") else Color.parseColor("#06B6D4")
        val bx = cx + dx
        val by = cy + dy
        canvas.drawCircle(bx, by, bubbleRadius, bubblePaint)
        canvas.drawCircle(bx - bubbleRadius * 0.28f, by - bubbleRadius * 0.28f, bubbleRadius * 0.28f, bubbleHighlightPaint)
    }

    private fun drawHorizontalTube(canvas: Canvas, cx: Float, cy: Float) {
        val tubeW = (width - 36f).coerceAtLeast(120f)
        val tubeH = min(height * 0.30f, 120f)
        val r = tubeH / 2f
        tubeRect.set(cx - tubeW / 2f, cy - tubeH / 2f, cx + tubeW / 2f, cy + tubeH / 2f)

        canvas.drawRoundRect(tubeRect, r, r, fillBgPaint)
        canvas.drawRoundRect(tubeRect, r, r, ringPaint)

        // Guide lines for center zone
        val centerHalf = r * 0.95f
        targetPaint.color = if (isBalanced) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_tick_muted)
        canvas.drawLine(cx - centerHalf, tubeRect.top, cx - centerHalf, tubeRect.bottom, targetPaint)
        canvas.drawLine(cx + centerHalf, tubeRect.top, cx + centerHalf, tubeRect.bottom, targetPaint)

        // Scale ticks (-45° .. +45°)
        val usable = tubeW / 2f - r
        for (deg in listOf(-30, -15, 15, 30)) {
            val tx = cx + (deg / 45f) * usable
            canvas.drawLine(tx, tubeRect.top + 8f, tx, tubeRect.top + 22f, tickPaint)
            canvas.drawLine(tx, tubeRect.bottom - 22f, tx, tubeRect.bottom - 8f, tickPaint)
        }

        val norm = (edgeDeg / 45f).coerceIn(-1f, 1f)
        val bx = cx - norm * usable
        val bubbleR = r - 10f
        bubblePaint.color = if (isBalanced) Color.parseColor("#10B981") else Color.parseColor("#06B6D4")
        canvas.drawCircle(bx, cy, bubbleR, bubblePaint)
        canvas.drawCircle(bx - bubbleR * 0.28f, cy - bubbleR * 0.28f, bubbleR * 0.26f, bubbleHighlightPaint)
    }

    private fun drawVerticalTube(canvas: Canvas, cx: Float, cy: Float) {
        val tubeH = (height - 36f).coerceAtLeast(120f)
        val tubeW = min(width * 0.30f, 120f)
        val r = tubeW / 2f
        tubeRect.set(cx - tubeW / 2f, cy - tubeH / 2f, cx + tubeW / 2f, cy + tubeH / 2f)

        canvas.drawRoundRect(tubeRect, r, r, fillBgPaint)
        canvas.drawRoundRect(tubeRect, r, r, ringPaint)

        val centerHalf = r * 0.95f
        targetPaint.color = if (isBalanced) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_tick_muted)
        canvas.drawLine(tubeRect.left, cy - centerHalf, tubeRect.right, cy - centerHalf, targetPaint)
        canvas.drawLine(tubeRect.left, cy + centerHalf, tubeRect.right, cy + centerHalf, targetPaint)

        val usable = tubeH / 2f - r
        for (deg in listOf(-30, -15, 15, 30)) {
            val ty = cy + (deg / 45f) * usable
            canvas.drawLine(tubeRect.left + 8f, ty, tubeRect.left + 22f, ty, tickPaint)
            canvas.drawLine(tubeRect.right - 22f, ty, tubeRect.right - 8f, ty, tickPaint)
        }

        val norm = (edgeDeg / 45f).coerceIn(-1f, 1f)
        val by = cy - norm * usable
        val bubbleR = r - 10f
        bubblePaint.color = if (isBalanced) Color.parseColor("#10B981") else Color.parseColor("#06B6D4")
        canvas.drawCircle(cx, by, bubbleR, bubblePaint)
        canvas.drawCircle(cx - bubbleR * 0.28f, by - bubbleR * 0.28f, bubbleR * 0.26f, bubbleHighlightPaint)
    }
}
