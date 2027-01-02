package com.example.pocketsensor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

class ScreenTestActivity : AppCompatActivity() {

    private lateinit var menuContainer: LinearLayout
    private lateinit var fullOverlay: FrameLayout
    private var activeTest = 0 // 0=menu, 1=colors, 2=multitouch, 3=grid

    private fun en() = LangManager.isEnglish

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)

        val dp = resources.displayMetrics.density
        val bg = ContextCompat.getColor(this, R.color.bg_dark)
        val cardBg = ContextCompat.getColor(this, R.color.card_bg)
        val strokeCol = ContextCompat.getColor(this, R.color.card_stroke)
        val priText = ContextCompat.getColor(this, R.color.text_primary)
        val secText = ContextCompat.getColor(this, R.color.text_secondary)

        val root = FrameLayout(this).apply { setBackgroundColor(bg) }

        menuContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
        }
        header.addView(MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()).apply {
                marginEnd = (10 * dp).toInt()
            }
            insetTop = 0; insetBottom = 0
            minWidth = 0; minHeight = 0
            setPadding(0, 0, 0, 0)
            cornerRadius = (12 * dp).toInt()
            backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this@ScreenTestActivity, R.color.btn_secondary))
            setIconResource(R.drawable.ic_back)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = 0
            iconSize = (20 * dp).toInt()
            iconTint = android.content.res.ColorStateList.valueOf(priText)
            setOnClickListener { finish() }
        })
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@ScreenTestActivity).apply {
                text = if (en()) "Screen Test" else "Thử màn hình"
                setTextColor(priText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(this@ScreenTestActivity).apply {
                text = if (en()) "Pixels • Touch" else "Điểm chết • Cảm ứng"
                setTextColor(secText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
        })
        header.addView(MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()).apply {
                marginStart = (8 * dp).toInt()
            }
            insetTop = 0; insetBottom = 0; minWidth = 0; minHeight = 0
            setPadding(0, 0, 0, 0)
            cornerRadius = (12 * dp).toInt()
            backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this@ScreenTestActivity, R.color.btn_secondary))
            setIconResource(R.drawable.ic_settings)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = 0
            iconSize = (20 * dp).toInt()
            iconTint = android.content.res.ColorStateList.valueOf(priText)
            setOnClickListener { SettingsSheetHelper.show(this@ScreenTestActivity) }
        })
        menuContainer.addView(header)

        val listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (4 * dp).toInt(), (16 * dp).toInt(), (24 * dp).toInt())
        }

        fun addCard(title: String, desc: String, accentHex: String, onClick: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding((16 * dp).toInt(), (18 * dp).toInt(), (16 * dp).toInt(), (18 * dp).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 18f * dp
                    setColor(cardBg)
                    setStroke((1 * dp).toInt(), Color.parseColor(accentHex))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * dp).toInt() }
                setOnClickListener { onClick() }
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = title
                setTextColor(priText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTypeface(null, Typeface.BOLD)
            })
            col.addView(TextView(this).apply {
                text = desc
                setTextColor(secText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(0, (4 * dp).toInt(), 0, 0)
            })
            card.addView(col)
            card.addView(TextView(this).apply {
                text = "›"
                setTextColor(Color.parseColor(accentHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                setTypeface(null, Typeface.BOLD)
            })
            listBox.addView(card)
        }

        addCard(
            if (en()) "Dead Pixel Check" else "Kiểm tra điểm chết / ám màu",
            if (en()) "Tap through solid RGB, White, Black, Gray full screen." else "Chạm để chuyển qua Đỏ, Xanh lá, Xanh dương, Trắng, Đen, Xám.",
            "#06B6D4"
        ) { openColorTest() }

        addCard(
            if (en()) "Multi-Touch Test" else "Cảm ứng đa điểm",
            if (en()) "Place multiple fingers to track touch points & coordinates." else "Chạm nhiều ngón tay cùng lúc để xem số điểm và tọa độ.",
            "#10B981"
        ) { openMultiTouchTest() }

        addCard(
            if (en()) "Touch Grid Test" else "Lưới kiểm tra liệt cảm ứng",
            if (en()) "Drag across every tile to detect dead touch zones." else "Vuốt qua tất cả ô vuông để phát hiện vùng màn hình bị liệt.",
            "#8B5CF6"
        ) { openGridTest() }

        listBox.addView(TextView(this).apply {
            text = if (en()) "Press Back anytime during a test to return here." else "Nhấn phím Back bất kỳ lúc nào trong lúc thử để quay lại."
            setTextColor(secText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(0, (8 * dp).toInt(), 0, 0)
        })

        menuContainer.addView(listBox)
        root.addView(menuContainer)

        fullOverlay = FrameLayout(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(fullOverlay)
        setContentView(root)
    }

    private fun enterFull(view: View, mode: Int) {
        activeTest = mode
        fullOverlay.removeAllViews()
        fullOverlay.addView(view)
        fullOverlay.visibility = View.VISIBLE
        menuContainer.visibility = View.GONE
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
    }

    private fun exitFull() {
        activeTest = 0
        fullOverlay.removeAllViews()
        fullOverlay.visibility = View.GONE
        menuContainer.visibility = View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (activeTest != 0) exitFull() else super.onBackPressed()
    }

    private fun openColorTest() {
        val colors = intArrayOf(
            Color.RED, Color.GREEN, Color.BLUE,
            Color.WHITE, Color.BLACK, Color.GRAY,
            Color.YELLOW, Color.MAGENTA
        )
        var idx = 0
        val v = View(this).apply { setBackgroundColor(colors[0]) }
        val hint = TextView(this).apply {
            text = if (en()) "Tap to change color • Back to exit (1/8)" else "Chạm đổi màu • Back để thoát (1/8)"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(110, 0, 0, 0))
            setPadding(24, 12, 24, 12)
            textSize = 13f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = 64 }
        }
        val wrap = FrameLayout(this).apply {
            addView(v)
            addView(hint)
            setOnClickListener {
                idx = (idx + 1) % colors.size
                v.setBackgroundColor(colors[idx])
                hint.text = if (en()) {
                    "Tap to change color • Back to exit (${idx + 1}/${colors.size})"
                } else {
                    "Chạm đổi màu • Back để thoát (${idx + 1}/${colors.size})"
                }
            }
        }
        enterFull(wrap, 1)
    }

    private fun openMultiTouchTest() {
        enterFull(MultiTouchView(this), 2)
    }

    private fun openGridTest() {
        enterFull(TouchGridView(this) { exitFull() }, 3)
    }

    private inner class MultiTouchView(ctx: Context) : View(ctx) {
        private val palette = intArrayOf(
            Color.parseColor("#10B981"), Color.parseColor("#06B6D4"),
            Color.parseColor("#F59E0B"), Color.parseColor("#EF4444"),
            Color.parseColor("#8B5CF6"), Color.parseColor("#EC4899")
        )
        private val points = mutableMapOf<Int, Pair<Float, Float>>()
        private val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f }
        private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 42f; isFakeBoldText = true; textAlign = Paint.Align.CENTER
        }
        private val pSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                    points.clear()
                    for (i in 0 until event.pointerCount) {
                        points[event.getPointerId(i)] = event.getX(i) to event.getY(i)
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> points.remove(event.getPointerId(event.actionIndex))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> points.clear()
            }
            invalidate()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(Color.BLACK)
            pText.color = Color.WHITE
            canvas.drawText(
                if (en()) "Touches: ${points.size}" else "Số điểm chạm: ${points.size}",
                width / 2f, 120f, pText
            )
            points.entries.forEach { (id, pt) ->
                val col = palette[id % palette.size]
                pLine.color = Color.argb(120, Color.red(col), Color.green(col), Color.blue(col))
                canvas.drawLine(0f, pt.second, width.toFloat(), pt.second, pLine)
                canvas.drawLine(pt.first, 0f, pt.first, height.toFloat(), pLine)
                pFill.color = col
                canvas.drawCircle(pt.first, pt.second, 64f, pFill)
                pSmall.color = Color.WHITE
                canvas.drawText("#${id + 1} (${pt.first.toInt()}, ${pt.second.toInt()})", pt.first - 60f, pt.second - 80f, pSmall)
            }
        }
    }

    private inner class TouchGridView(ctx: Context, val onDone: () -> Unit) : View(ctx) {
        private val cols = 8
        private val rows = 14
        private val hit = BooleanArray(cols * rows)
        private val pCell = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.parseColor("#334155")
        }
        private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 36f; isFakeBoldText = true; textAlign = Paint.Align.CENTER
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (width <= 0 || height <= 0) return true
            val cw = width.toFloat() / cols
            val ch = height.toFloat() / rows
            for (i in 0 until event.pointerCount) {
                val c = (event.getX(i) / cw).toInt().coerceIn(0, cols - 1)
                val r = (event.getY(i) / ch).toInt().coerceIn(0, rows - 1)
                hit[r * cols + c] = true
            }
            if (hit.all { it }) onDone()
            invalidate()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(Color.parseColor("#0B1120"))
            val cw = width.toFloat() / cols
            val ch = height.toFloat() / rows
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val left = c * cw; val top = r * ch
                    pCell.color = if (hit[r * cols + c]) Color.parseColor("#10B981") else Color.parseColor("#1E293B")
                    canvas.drawRect(left + 1f, top + 1f, left + cw - 1f, top + ch - 1f, pCell)
                    canvas.drawRect(left, top, left + cw, top + ch, pStroke)
                }
            }
            val done = hit.count { it }
            canvas.drawText("$done / ${cols * rows}", width / 2f, height / 2f, pText)
        }
    }
}
