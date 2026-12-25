package com.example.pocketsensor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.min

class ScrewGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var diameterMm: Float = 6.0f
    private var labelText: String = "M6"

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_bg)
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_grid)
        strokeWidth = 2f
    }

    private val circleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(55, 16, 185, 129)
    }

    private val circleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#10B981")
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F59E0B")
    }

    private val dimensionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_text)
        textSize = 36f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }

    private val pxPerMm: Float
        get() {
            val dm = resources.displayMetrics
            val avgDpi = ((dm.xdpi + dm.ydpi) / 2f).coerceAtLeast(160f)
            return avgDpi / 25.4f
        }

    fun setGauge(diameter: Float, label: String) {
        diameterMm = diameter.coerceIn(1f, 30f)
        labelText = label
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Lưới mm mảnh làm nền
        val stepPx = pxPerMm * 5f
        var x = cx % stepPx
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, gridPaint)
            x += stepPx
        }
        var y = cy % stepPx
        while (y < h) {
            canvas.drawLine(0f, y, w, y, gridPaint)
            y += stepPx
        }

        // Đường chữ thập tâm
        canvas.drawLine(0f, cy, w, cy, gridPaint)
        canvas.drawLine(cx, 0f, cx, h, gridPaint)

        val maxRadius = min(w, h) / 2f - 28f
        val radiusPx = (diameterMm / 2f * pxPerMm).coerceAtMost(maxRadius)

        canvas.drawCircle(cx, cy, radiusPx, circleFillPaint)
        canvas.drawCircle(cx, cy, radiusPx, circleStrokePaint)
        canvas.drawCircle(cx, cy, 4f, centerDotPaint)

        // Đường kính ngang đo thực tế
        canvas.drawLine(cx - radiusPx, cy, cx + radiusPx, cy, circleStrokePaint)

        val inch = diameterMm / 25.4f
        val topText = "$labelText  •  Ø ${String.format(Locale.getDefault(), "%.1f", diameterMm)} mm"
        canvas.drawText(topText, cx, 46f, dimensionPaint)
        canvas.drawText(String.format(Locale.getDefault(), LangManager.tr("≈ %.3f inch  (1 ô lưới = 5 mm)"), inch), cx, h - 24f, hintPaint)
    }
}
