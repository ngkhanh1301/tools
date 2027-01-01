package com.example.pocketsensor

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import kotlin.random.Random

class ReflexDotsActivity : AppCompatActivity() {

    private lateinit var arena: FrameLayout
    private lateinit var tvHudLeft: TextView
    private lateinit var tvHudRight: TextView
    private lateinit var targetDot: View
    private lateinit var summaryOverlay: LinearLayout
    private lateinit var tvSumBody: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var toneGen: ToneGenerator? = null
    private var difficulty = 1 // 0=easy, 1=medium, 2=hard
    private var modeTimed = false // false=20 dots, true=30s
    private var running = false

    private var hits = 0
    private var misses = 0
    private var spawnTimeMs = 0L
    private var startTimeMs = 0L
    private val reactions = mutableListOf<Long>()

    private val dotSizePx by lazy {
        val dp = resources.displayMetrics.density
        when (difficulty) {
            0 -> (82 * dp).toInt()
            2 -> (48 * dp).toInt()
            else -> (64 * dp).toInt()
        }
    }
    private val timeoutMs: Long
        get() = when (difficulty) {
            1 -> 1100L
            2 -> 700L
            else -> 0L
        }

    private val missRunnable = Runnable {
        if (!running) return@Runnable
        misses++
        spawnNextDot()
    }

    private val timerTick = object : Runnable {
        override fun run() {
            if (!running) return
            val elapsed = System.currentTimeMillis() - startTimeMs
            if (modeTimed) {
                val left = ((30000L - elapsed) / 1000f).coerceAtLeast(0f)
                tvHudRight.text = "%.1fs".format(left)
                if (elapsed >= 30000L) {
                    finishGame()
                    return
                }
            } else {
                tvHudRight.text = "$hits / 20"
            }
            handler.postDelayed(this, 100L)
        }
    }

    private fun en() = LangManager.isEnglish

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)

        difficulty = intent.getIntExtra("difficulty", 1)
        modeTimed = intent.getBooleanExtra("mode_timed", false)
        try { toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 60) } catch (_: Exception) {}

        val dp = resources.displayMetrics.density
        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#050811")) }

        // Full-screen arena
        arena = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener {
                if (running) {
                    misses++
                    updateHud()
                }
            }
        }
        root.addView(arena)

        // Glowing target dot
        targetDot = View(this).apply {
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#10B981"))
                setStroke((4 * dp).toInt(), Color.parseColor("#A7F3D0"))
            }
            setOnClickListener {
                if (!running) return@setOnClickListener
                val rt = (System.currentTimeMillis() - spawnTimeMs).coerceAtLeast(1L)
                reactions.add(rt)
                hits++
                buzz()
                try { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 45) } catch (_: Exception) {}
                handler.removeCallbacks(missRunnable)
                if (!modeTimed && hits >= 20) {
                    finishGame()
                } else {
                    spawnNextDot()
                }
            }
        }
        arena.addView(targetDot, FrameLayout.LayoutParams(dotSizePx, dotSizePx))

        // Top HUD
        val hud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * dp).toInt(), (18 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
        }
        tvHudLeft = TextView(this).apply {
            text = if (en()) "Avg: —" else "TB: —"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tvHudRight = TextView(this).apply {
            text = if (modeTimed) "30.0s" else "0 / 20"
            setTextColor(Color.parseColor("#6EE7B7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, (12 * dp).toInt(), 0)
        }
        val btnExit = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            setOnClickListener { finish() }
        }
        hud.addView(tvHudLeft)
        hud.addView(tvHudRight)
        hud.addView(btnExit)
        root.addView(hud)

        // End summary overlay
        summaryOverlay = LinearLayout(this).apply {
            visibility = View.GONE
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(225, 5, 8, 17))
            setPadding((24 * dp).toInt(), (24 * dp).toInt(), (24 * dp).toInt(), (24 * dp).toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        summaryOverlay.addView(TextView(this).apply {
            text = if (en()) "Round Complete" else "Kết thúc lượt chơi"
            setTextColor(Color.parseColor("#10B981"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        })
        tvSumBody = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setLineSpacing(8 * dp, 1f)
            setPadding(0, (16 * dp).toInt(), 0, (22 * dp).toInt())
        }
        summaryOverlay.addView(tvSumBody)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        btnRow.addView(MaterialButton(this).apply {
            text = if (en()) "Play Again" else "Chơi lại"
            isAllCaps = false
            cornerRadius = (12 * dp).toInt()
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (44 * dp).toInt()).apply {
                marginEnd = (10 * dp).toInt()
            }
            setOnClickListener { startGame() }
        })
        btnRow.addView(MaterialButton(this).apply {
            text = if (en()) "Done" else "Đóng"
            isAllCaps = false
            cornerRadius = (12 * dp).toInt()
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#1F2937"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (44 * dp).toInt())
            setOnClickListener { finish() }
        })
        summaryOverlay.addView(btnRow)
        root.addView(summaryOverlay)

        setContentView(root)
        arena.post { startGame() }
    }

    private fun buzz() {
        try {
            @Suppress("DEPRECATION")
            (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(20L)
        } catch (_: Exception) {}
    }

    private fun startGame() {
        hits = 0
        misses = 0
        reactions.clear()
        running = true
        summaryOverlay.visibility = View.GONE
        startTimeMs = System.currentTimeMillis()
        updateHud()
        spawnNextDot()
        handler.post(timerTick)
    }

    private fun updateHud() {
        val avg = if (reactions.isNotEmpty()) reactions.average().toInt() else 0
        tvHudLeft.text = if (en()) {
            if (avg > 0) "Avg: ${avg}ms • Miss: $misses" else "Hits: $hits"
        } else {
            if (avg > 0) "TB: ${avg}ms • Hụt: $misses" else "Trúng: $hits"
        }
    }

    private fun spawnNextDot() {
        if (!running) return
        val w = arena.width
        val h = arena.height
        val padTop = (86 * resources.displayMetrics.density).toInt()
        val padEdge = (18 * resources.displayMetrics.density).toInt()
        val maxX = (w - dotSizePx - padEdge).coerceAtLeast(padEdge + 1)
        val maxY = (h - dotSizePx - padEdge).coerceAtLeast(padTop + 1)

        val nx = Random.nextInt(padEdge, maxX)
        val ny = Random.nextInt(padTop, maxY)
        val lp = targetDot.layoutParams as FrameLayout.LayoutParams
        lp.leftMargin = nx
        lp.topMargin = ny
        targetDot.layoutParams = lp
        targetDot.visibility = View.VISIBLE
        spawnTimeMs = System.currentTimeMillis()
        updateHud()

        handler.removeCallbacks(missRunnable)
        if (timeoutMs > 0L) handler.postDelayed(missRunnable, timeoutMs)
    }

    private fun finishGame() {
        running = false
        handler.removeCallbacks(missRunnable)
        handler.removeCallbacks(timerTick)
        targetDot.visibility = View.GONE

        val avg = if (reactions.isNotEmpty()) reactions.average().toInt() else 0
        val best = reactions.minOrNull()?.toInt() ?: 0
        val prefs = getSharedPreferences("galaxy_sensor_prefs", Context.MODE_PRIVATE)
        val key = "reflex_dots_best_${if (modeTimed) "t" else "c"}_$difficulty"
        val prevBest = prefs.getInt(key, if (modeTimed) 0 else 99999)

        val isRecord = if (modeTimed) hits > prevBest else (avg in 1 until prevBest)
        if (isRecord) prefs.edit().putInt(key, if (modeTimed) hits else avg).apply()
        val savedBest = prefs.getInt(key, 0)

        tvSumBody.text = if (en()) {
            "Hits: $hits  •  Misses: $misses\nAverage: ${avg} ms\nFastest: ${best} ms\nBest record: " +
                (if (modeTimed) "$savedBest hits" else "${savedBest} ms")
        } else {
            "Trúng: $hits  •  Hụt: $misses\nTrung bình: ${avg} ms\nNhanh nhất: ${best} ms\nKỷ lục: " +
                (if (modeTimed) "$savedBest điểm" else "${savedBest} ms")
        }
        summaryOverlay.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        super.onDestroy()
        running = false
        handler.removeCallbacksAndMessages(null)
        try { toneGen?.release() } catch (_: Exception) {}
    }
}
