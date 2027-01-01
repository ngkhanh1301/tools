package com.example.pocketsensor

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

class BatteryGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val tempHistory = ArrayDeque<Float>(60)
    private val wattHistory = ArrayDeque<Float>(60)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#F59E0B")
    }
    private val wattPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#10B981")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 22f
        isFakeBoldText = true
    }

    fun pushSample(tempC: Float, watts: Float) {
        if (tempHistory.size >= 60) tempHistory.removeFirst()
        if (wattHistory.size >= 60) wattHistory.removeFirst()
        tempHistory.addLast(tempC)
        wattHistory.addLast(watts.coerceAtLeast(0f))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        bgPaint.color = ContextCompat.getColor(context, R.color.surface_inner)
        gridPaint.color = ContextCompat.getColor(context, R.color.canvas_grid)
        canvas.drawRoundRect(RectF(0f, 0f, w, h), 20f, 20f, bgPaint)

        val padL = 16f; val padR = 16f; val padT = 38f; val padB = 18f
        val plotW = (w - padL - padR).coerceAtLeast(1f)
        val plotH = (h - padT - padB).coerceAtLeast(1f)

        for (i in 0..3) {
            val gy = padT + (plotH * i / 3f)
            canvas.drawLine(padL, gy, w - padR, gy, gridPaint)
        }

        val en = LangManager.isEnglish
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.parseColor("#F59E0B")
        val curT = tempHistory.lastOrNull() ?: 0f
        canvas.drawText(if (en) "Temp: %.1f°C".format(curT) else "Nhiệt: %.1f°C".format(curT), padL, 26f, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.parseColor("#10B981")
        val curW = wattHistory.lastOrNull() ?: 0f
        canvas.drawText(if (en) "Power: %.1f W".format(curW) else "Công suất: %.1f W".format(curW), w - padR, 26f, textPaint)

        if (tempHistory.size > 1) {
            val minT = 20f; val maxT = 55f
            val tp = Path()
            tempHistory.forEachIndexed { i, v ->
                val x = padL + (i.toFloat() / 59f) * plotW
                val y = padT + plotH - (((v - minT) / (maxT - minT)).coerceIn(0f, 1f)) * plotH
                if (i == 0) tp.moveTo(x, y) else tp.lineTo(x, y)
            }
            canvas.drawPath(tp, tempPaint)

            val maxW = (wattHistory.maxOrNull() ?: 10f).coerceAtLeast(15f)
            val wp = Path()
            wattHistory.forEachIndexed { i, v ->
                val x = padL + (i.toFloat() / 59f) * plotW
                val y = padT + plotH - ((v / maxW).coerceIn(0f, 1f)) * plotH
                if (i == 0) wp.moveTo(x, y) else wp.lineTo(x, y)
            }
            canvas.drawPath(wp, wattPaint)
        }
    }
}
