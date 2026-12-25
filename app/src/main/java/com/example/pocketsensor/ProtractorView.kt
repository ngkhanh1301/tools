package com.example.pocketsensor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ProtractorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onAngleChanged: ((Float) -> Unit)? = null

    private var angleDeg = 0f
    private var smoothAngleDeg = 0f
    private var isInitialized = false
    private var baseAngleDeg: Float? = null

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_stroke)
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val innerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_bg)
        style = Paint.Style.FILL
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_tick_muted)
        strokeWidth = 2f
    }
    private val medTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        strokeWidth = 2.5f
    }
    private val majorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_text)
        strokeWidth = 3.5f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_tick)
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
    }
    private val baseLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#06B6D4")
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val fillSweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2E10B981")
        style = Paint.Style.FILL
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val readoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        textSize = 62f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val subReadoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }
    private val arcRect = RectF()

    private fun normalize360(deg: Float): Float {
        var d = deg % 360f
        if (d < 0f) d += 360f
        return d
    }

    private fun shortestDelta(from: Float, to: Float): Float {
        var diff = normalize360(to) - normalize360(from)
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    fun getDeltaAngle(): Float {
        val base = baseAngleDeg ?: return angleDeg
        return abs(shortestDelta(base, angleDeg))
    }

    fun setAngleFromSensor(rawDeg: Float) {
        val target = normalize360(rawDeg)
        if (!isInitialized) {
            smoothAngleDeg = target
            angleDeg = target
            isInitialized = true
            invalidate()
            onAngleChanged?.invoke(angleDeg)
            return
        }
        val diff = shortestDelta(smoothAngleDeg, target)
        // Deadband chống nhảy số li ti giống la bàn
        if (abs(diff) < 0.45f) return
        smoothAngleDeg = normalize360(smoothAngleDeg + diff * 0.12f)
        if (abs(shortestDelta(angleDeg, smoothAngleDeg)) >= 0.35f) {
            angleDeg = smoothAngleDeg
            invalidate()
            onAngleChanged?.invoke(angleDeg)
        }
    }

    fun setAngleDirect(deg: Float) {
        val n = normalize360(deg)
        angleDeg = n
        smoothAngleDeg = n
        isInitialized = true
        invalidate()
        onAngleChanged?.invoke(angleDeg)
    }

    fun setBaseAngle(deg: Float?) {
        baseAngleDeg = deg?.let { normalize360(it) }
        invalidate()
    }

    fun getCurrentAngle(): Float = angleDeg

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = (minOf(w, h) * 0.43f).coerceAtLeast(90f)

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        // Inner AMOLED circle base
        canvas.drawCircle(cx, cy, radius, innerBgPaint)

        // Angle sweep fill (shortest arc between base A and current angle)
        val base = baseAngleDeg
        if (base != null) {
            val delta = shortestDelta(base, angleDeg)
            canvas.drawArc(arcRect, base - 90f, delta, true, fillSweepPaint)
        } else {
            canvas.drawArc(arcRect, -90f, angleDeg, true, fillSweepPaint)
        }

        // Outer ring
        canvas.drawCircle(cx, cy, radius, ringPaint)

        // 360° ticks (every 2° minor, 10° med, 30° major + numbers)
        for (d in 0 until 360 step 2) {
            val rad = (d - 90.0) * PI / 180.0
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val (inner, paint) = when {
                d % 30 == 0 -> (radius - 30f) to majorTickPaint
                d % 10 == 0 -> (radius - 20f) to medTickPaint
                else -> (radius - 10f) to tickPaint
            }
            val x1 = cx + cosA * radius
            val y1 = cy + sinA * radius
            val x2 = cx + cosA * inner
            val y2 = cy + sinA * inner
            canvas.drawLine(x1, y1, x2, y2, paint)

            if (d % 30 == 0) {
                val tx = cx + cosA * (radius - 54f)
                val ty = cy + sinA * (radius - 54f) + 9f
                canvas.drawText("$d°", tx, ty, textPaint)
            }
        }

        // Optional base reference line (Mốc A)
        if (base != null) {
            val bRad = (base - 90.0) * PI / 180.0
            val bx = cx + cos(bRad).toFloat() * (radius - 6f)
            val by = cy + sin(bRad).toFloat() * (radius - 6f)
            canvas.drawLine(cx, cy, bx, by, baseLinePaint)
        }

        // Active needle
        val nRad = (angleDeg - 90.0) * PI / 180.0
        val nx = cx + cos(nRad).toFloat() * (radius - 6f)
        val ny = cy + sin(nRad).toFloat() * (radius - 6f)
        canvas.drawLine(cx, cy, nx, ny, needlePaint)

        // Small center badge circle behind text so readout is crisp & readable
        canvas.drawCircle(cx, cy, radius * 0.44f, innerBgPaint)

        val displayDeg = if (base != null) abs(shortestDelta(base, angleDeg)) else angleDeg
        val formatted = String.format(Locale.getDefault(), "%.1f°", displayDeg)
        canvas.drawText(formatted, cx, cy + 16f, readoutPaint)
        canvas.drawText(if (base != null) LangManager.tr("Góc lệch Δα") else "0° – 360°", cx, cy + 48f, subReadoutPaint)
        canvas.drawCircle(cx, cy - 34f, 6f, centerDotPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            val cx = width / 2f
            val cy = height / 2f
            val dx = event.x - cx
            val dy = event.y - cy
            val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
            setAngleDirect(deg)
            return true
        }
        return super.onTouchEvent(event)
    }
}
