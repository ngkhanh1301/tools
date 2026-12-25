package com.example.pocketsensor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class LedActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        val text = intent.getStringExtra("LED_TEXT")?.takeIf { it.isNotBlank() } ?: "GALAXY SENSOR"
        val colorInt = intent.getIntExtra("LED_COLOR", Color.parseColor("#10B981"))
        val speedPxPerSec = intent.getFloatExtra("LED_SPEED", 360f)

        val scroller = LedScrollerView(this, text, colorInt, speedPxPerSec)
        scroller.setOnClickListener { finish() }
        setContentView(scroller)

        Toast.makeText(this, LangManager.tr("Chạm màn hình để thoát LED"), Toast.LENGTH_SHORT).show()
    }

    private class LedScrollerView(
        context: Context,
        private val message: String,
        textColor: Int,
        private val speedPxPerSec: Float
    ) : View(context) {

        private var offsetX = 0f
        private var lastTimeNs = 0L
        private var textWidth = 0f

        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            isFakeBoldText = true
            textAlign = Paint.Align.LEFT
        }

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
            isFakeBoldText = true
            textAlign = Paint.Align.LEFT
        }

        init {
            setBackgroundColor(Color.BLACK)
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val targetSize = (h * 0.62f).coerceIn(80f, 520f)
            textPaint.textSize = targetSize
            glowPaint.textSize = targetSize + 6f
            textWidth = textPaint.measureText(message)
            offsetX = w.toFloat()
            lastTimeNs = System.nanoTime()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now = System.nanoTime()
            val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
            lastTimeNs = now

            offsetX -= speedPxPerSec * dt
            if (offsetX + textWidth < -40f) {
                offsetX = width.toFloat()
            }

            val baseline = height / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(message, offsetX - 3f, baseline, glowPaint)
            canvas.drawText(message, offsetX, baseline, textPaint)

            postInvalidateOnAnimation()
        }
    }
}
