package com.example.pocketsensor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

class RulerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private enum class DragTarget {
        NONE,
        VERTICAL_Y,
        HORIZONTAL_X,
        BOTH
    }

    private var markerY: Float = -1f
    private var markerX: Float = -1f
    private var dragTarget: DragTarget = DragTarget.NONE

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_bg)
    }

    private val measureAreaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#18F59E0B")
        style = Paint.Style.FILL
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_tick)
        strokeWidth = 2.5f
    }

    private val majorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        strokeWidth = 4f
    }

    private val inchTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        strokeWidth = 3f
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_text)
        textSize = 26f
    }

    private val originDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        style = Paint.Style.FILL
    }

    private val markerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        strokeWidth = 4f
    }

    private val markerHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.FILL
    }

    private val markerHandleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_bg)
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    private val diagLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        strokeWidth = 4.5f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(18f, 10f), 0f)
    }

    private val diagBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_badge_bg)
        style = Paint.Style.FILL
    }

    private val diagBadgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val diagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        textSize = 26f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val readoutBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_readout_bg)
        style = Paint.Style.FILL
    }

    private val readoutStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_stroke)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val readoutLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_marker_text)
        textSize = 28f
        textAlign = Paint.Align.LEFT
        isFakeBoldText = true
    }

    private val readoutDiagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        textSize = 30f
        textAlign = Paint.Align.LEFT
        isFakeBoldText = true
    }

    private val readoutRect = RectF()
    private val diagBadgeRect = RectF()

    private val xdpi: Float
        get() = resources.displayMetrics.xdpi.coerceAtLeast(160f)

    private val ydpi: Float
        get() = resources.displayMetrics.ydpi.coerceAtLeast(160f)

    private val pxPerMmX: Float
        get() = xdpi / 25.4f

    private val pxPerMmY: Float
        get() = ydpi / 25.4f

    private val pxPerInchX: Float
        get() = xdpi

    private val pxPerInchY: Float
        get() = ydpi

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (markerY < 0f) markerY = (pxPerMmY * 40f).coerceIn(0f, h)
                if (markerX < 0f) markerX = (pxPerMmX * 30f).coerceIn(0f, w)

                val distToCorner = hypot(event.x - markerX, event.y - markerY)
                val distToX = abs(event.x - markerX)
                val distToY = abs(event.y - markerY)

                dragTarget = when {
                    distToCorner <= 64f -> DragTarget.BOTH
                    distToX <= 68f && distToX <= distToY -> DragTarget.HORIZONTAL_X
                    distToY <= 68f -> DragTarget.VERTICAL_Y
                    distToX < distToY -> DragTarget.HORIZONTAL_X
                    else -> DragTarget.VERTICAL_Y
                }
                updateMarkers(event.x, event.y, w, h)
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragTarget != DragTarget.NONE) {
                    updateMarkers(event.x, event.y, w, h)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    invalidate()
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragTarget = DragTarget.NONE
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateMarkers(x: Float, y: Float, w: Float, h: Float) {
        when (dragTarget) {
            DragTarget.HORIZONTAL_X -> markerX = x.coerceIn(0f, w)
            DragTarget.VERTICAL_Y -> markerY = y.coerceIn(0f, h)
            DragTarget.BOTH -> {
                markerX = x.coerceIn(0f, w)
                markerY = y.coerceIn(0f, h)
            }
            DragTarget.NONE -> Unit
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Default to 3 cm × 4 cm (5 cm diagonal) on first open
        if (markerY < 0f) markerY = (pxPerMmY * 40f).coerceIn(0f, h)
        if (markerX < 0f) markerX = (pxPerMmX * 30f).coerceIn(0f, w)

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Translucent measured region between origin (0,0) and (markerX, markerY)
        canvas.drawRect(0f, 0f, markerX, markerY, measureAreaPaint)

        // 1. Vertical ruler cm/mm along left edge (y from 0)
        val totalMmY = (h / pxPerMmY).toInt()
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.parseColor("#10B981")
        for (mm in 0..totalMmY) {
            val y = mm * pxPerMmY
            val len = when {
                mm % 10 == 0 -> 72f
                mm % 5 == 0 -> 46f
                else -> 28f
            }
            val paint = if (mm % 10 == 0) majorTickPaint else tickPaint
            canvas.drawLine(0f, y, len, y, paint)
            if (mm % 10 == 0 && mm > 0) {
                val cmLabel = "${mm / 10} cm"
                val tx = len + 16f
                val tw = textPaint.measureText(cmLabel)
                diagBadgeRect.set(tx - 6f, y - 16f, tx + tw + 6f, y + 16f)
                canvas.drawRoundRect(diagBadgeRect, 8f, 8f, readoutBgPaint)
                canvas.drawText(cmLabel, tx, y + 9f, textPaint)
            }
        }

        // 2. Horizontal ruler cm/mm along top edge (x from 0), perpendicular to vertical ruler
        val totalMmX = (w / pxPerMmX).toInt()
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.parseColor("#10B981")
        for (mm in 0..totalMmX) {
            val x = mm * pxPerMmX
            val len = when {
                mm % 10 == 0 -> 72f
                mm % 5 == 0 -> 46f
                else -> 28f
            }
            val paint = if (mm % 10 == 0) majorTickPaint else tickPaint
            canvas.drawLine(x, 0f, x, len, paint)
            if (mm % 10 == 0 && mm > 0) {
                canvas.drawText("${mm / 10}", x, len + 26f, textPaint)
            }
        }

        // 3. Vertical inch ticks (1/8 in) along right edge
        val totalEighthsY = ((h / pxPerInchY) * 8f).toInt()
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.parseColor("#06B6D4")
        for (e in 0..totalEighthsY) {
            val y = (e / 8f) * pxPerInchY
            val len = when {
                e % 8 == 0 -> 70f
                e % 4 == 0 -> 46f
                e % 2 == 0 -> 32f
                else -> 20f
            }
            val paint = if (e % 8 == 0) inchTickPaint else tickPaint
            canvas.drawLine(w - len, y, w, y, paint)
            if (e % 8 == 0 && e > 0) {
                canvas.drawText("${e / 8} in", w - len - 10f, y + 9f, textPaint)
            }
        }

        // Shared origin (0, 0) indicator
        canvas.drawCircle(0f, 0f, 12f, originDotPaint)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.parseColor("#10B981")
        canvas.drawText("0", 16f, 34f, textPaint)

        // Diagonal line from origin (0, 0) to intersection (markerX, markerY)
        canvas.drawLine(0f, 0f, markerX, markerY, diagLinePaint)

        // Independent measurement lines
        canvas.drawLine(0f, markerY, w, markerY, markerLinePaint)
        canvas.drawLine(markerX, 0f, markerX, h, markerLinePaint)

        // Handles on each line + intersection corner
        canvas.drawCircle(markerX, markerY, 16f, markerHandlePaint)
        canvas.drawCircle(markerX, markerY, 16f, markerHandleStrokePaint)

        val handleXPos = (markerX * 0.5f).coerceIn(36f, (w - 36f).coerceAtLeast(36f))
        if (abs(handleXPos - markerX) > 48f) {
            canvas.drawCircle(handleXPos, markerY, 10f, markerHandlePaint)
            canvas.drawCircle(handleXPos, markerY, 10f, markerHandleStrokePaint)
        }

        val handleYPos = (markerY * 0.5f).coerceIn(36f, (h - 36f).coerceAtLeast(36f))
        if (abs(handleYPos - markerY) > 48f) {
            canvas.drawCircle(markerX, handleYPos, 10f, markerHandlePaint)
            canvas.drawCircle(markerX, handleYPos, 10f, markerHandleStrokePaint)
        }

        // Compute real-world dimensions in cm and inch
        val yCm = markerY / pxPerMmY / 10f
        val xCm = markerX / pxPerMmX / 10f
        val diagCm = hypot(xCm, yCm)

        val yIn = markerY / pxPerInchY
        val xIn = markerX / pxPerInchX
        val diagIn = hypot(xIn, yIn)

        // Inline midpoint badge on diagonal when long enough
        val diagPx = hypot(markerX, markerY)
        if (diagPx > 140f) {
            val label = String.format(Locale.getDefault(), "↗ %.2f cm • %.2f in", diagCm, diagIn)
            val tw = diagTextPaint.measureText(label)
            val halfBadge = tw / 2f + 18f
            val minMidX = (halfBadge + 12f).coerceAtMost(w / 2f)
            val maxMidX = (w - halfBadge - 12f).coerceAtLeast(minMidX)
            val midX = (markerX / 2f).coerceIn(minMidX, maxMidX)
            val midY = (markerY / 2f).coerceIn(90f, (h - 190f).coerceAtLeast(90f))
            diagBadgeRect.set(midX - halfBadge, midY - 26f, midX + halfBadge, midY + 14f)
            canvas.drawRoundRect(diagBadgeRect, 12f, 12f, diagBadgeBgPaint)
            canvas.drawRoundRect(diagBadgeRect, 12f, 12f, diagBadgeStrokePaint)
            canvas.drawText(label, midX, midY + 3f, diagTextPaint)
        }

        // Bottom readout panel showing Dọc / Ngang / Chéo in both cm and inch
        val pad = 22f
        val boxHeight = 140f
        val boxBottom = h - 20f
        val boxTop = (boxBottom - boxHeight).coerceAtLeast(16f)
        val boxLeft = 20f
        val boxRight = w - 20f
        readoutRect.set(boxLeft, boxTop, boxRight, boxBottom)
        canvas.drawRoundRect(readoutRect, 18f, 18f, readoutBgPaint)
        canvas.drawRoundRect(readoutRect, 18f, 18f, readoutStrokePaint)

        val tx = boxLeft + pad
        val line1 = String.format(Locale.getDefault(), LangManager.tr("Dọc:    %.2f cm  •  %.2f in"), yCm, yIn)
        val line2 = String.format(Locale.getDefault(), LangManager.tr("Ngang: %.2f cm  •  %.2f in"), xCm, xIn)
        val line3 = String.format(Locale.getDefault(), LangManager.tr("Chéo:   %.2f cm  •  %.2f in"), diagCm, diagIn)

        canvas.drawText(line1, tx, boxTop + 40f, readoutLinePaint)
        canvas.drawText(line2, tx, boxTop + 80f, readoutLinePaint)
        canvas.drawText(line3, tx, boxTop + 121f, readoutDiagPaint)
    }
}
