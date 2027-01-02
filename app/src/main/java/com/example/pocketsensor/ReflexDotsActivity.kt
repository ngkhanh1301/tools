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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.random.Random

class ReflexDotsActivity : AppCompatActivity() {

    private lateinit var arena: FrameLayout
    private lateinit var hud: LinearLayout
    private lateinit var tvHudLeft: TextView
    private lateinit var tvHudRight: TextView
    private lateinit var targetDot: View

    private val handler = Handler(Looper.getMainLooper())
    private var toneGen: ToneGenerator? = null
    private var difficulty = 1 // 0=easy, 1=medium, 2=hard
    private var modeTimed = false // false=20 dots, true=30s
    private var running = false
    private var awaitingFirstTap = true

    private var hits = 0
    private var misses = 0
    private var spawnTimeMs = 0L
    private var startTimeMs = 0L
    private var topInsetPx = 0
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
        if (!running || awaitingFirstTap) return@Runnable
        misses++
        spawnNextDot()
    }

    private val timerTick = object : Runnable {
        override fun run() {
            if (!running || awaitingFirstTap) return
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
                if (running && !awaitingFirstTap) {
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
                buzz()
                try { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 45) } catch (_: Exception) {}
                if (awaitingFirstTap) {
                    // First dot starts the session clock — fair start with zero premature penalty
                    awaitingFirstTap = false
                    startTimeMs = System.currentTimeMillis()
                    handler.post(timerTick)
                    spawnNextDot()
                    return@setOnClickListener
                }
                val rt = (System.currentTimeMillis() - spawnTimeMs).coerceAtLeast(1L)
                reactions.add(rt)
                hits++
                handler.removeCallbacks(missRunnable)
                if (!modeTimed && hits >= 20) {
                    finishGame()
                } else {
                    spawnNextDot()
                }
            }
        }
        arena.addView(targetDot, FrameLayout.LayoutParams(dotSizePx, dotSizePx))

        // Pinned TOP HUD
        val statusRes = resources.getIdentifier("status_bar_height", "dimen", "android")
        val fallbackTop = if (statusRes > 0) resources.getDimensionPixelSize(statusRes) else (24 * dp).toInt()
        topInsetPx = fallbackTop

        hud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.argb(175, 5, 8, 17))
            setPadding((16 * dp).toInt(), fallbackTop + (10 * dp).toInt(), (12 * dp).toInt(), (12 * dp).toInt())
        }
        tvHudLeft = TextView(this).apply {
            text = if (en()) "Tap first dot to start" else "Chạm chấm đầu để bắt đầu"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tvHudRight = TextView(this).apply {
            text = if (modeTimed) "30.0s" else "0 / 20"
            setTextColor(Color.parseColor("#6EE7B7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(null, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            setPadding(0, 0, (12 * dp).toInt(), 0)
        }
        val btnExit = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding((12 * dp).toInt(), (4 * dp).toInt(), (12 * dp).toInt(), (4 * dp).toInt())
            setOnClickListener { finish() }
        }
        hud.addView(tvHudLeft)
        hud.addView(tvHudRight)
        hud.addView(btnExit)
        root.addView(
            hud,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        )

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            topInsetPx = bars.top.coerceAtLeast(fallbackTop)
            hud.setPadding((16 * dp).toInt(), topInsetPx + (10 * dp).toInt(), (12 * dp).toInt(), (12 * dp).toInt())
            insets
        }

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
        awaitingFirstTap = true
        tvHudRight.text = if (modeTimed) "30.0s" else "0 / 20"
        updateHud()
        spawnNextDot()
    }

    private fun updateHud() {
        if (awaitingFirstTap) {
            tvHudLeft.text = if (en()) "Tap first dot to start" else "Chạm chấm đầu để bắt đầu"
            return
        }
        val avg = if (reactions.isNotEmpty()) reactions.average().toInt() else 0
        tvHudLeft.text = if (en()) {
            if (avg > 0) "Avg: ${avg}ms • Miss: $misses" else "Hits: $hits • Miss: $misses"
        } else {
            if (avg > 0) "TB: ${avg}ms • Trượt: $misses" else "Trúng: $hits • Trượt: $misses"
        }
    }

    private fun spawnNextDot() {
        if (!running) return
        val dp = resources.displayMetrics.density
        val w = arena.width
        val h = arena.height
        val padTop = (hud.height + (16 * dp).toInt()).coerceAtLeast((88 * dp).toInt())
        val padEdge = (18 * dp).toInt()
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
        if (!awaitingFirstTap && timeoutMs > 0L) {
            handler.postDelayed(missRunnable, timeoutMs)
        }
    }

    private fun finishGame() {
        running = false
        handler.removeCallbacks(missRunnable)
        handler.removeCallbacks(timerTick)
        targetDot.visibility = View.GONE

        val avg = if (reactions.isNotEmpty()) reactions.average().toInt() else 0
        val fastest = reactions.minOrNull()?.toInt() ?: 0
        val prefs = getSharedPreferences("galaxy_sensor_prefs", Context.MODE_PRIVATE)
        val key = "reflex_dots_best_${if (modeTimed) "t" else "c"}_$difficulty"
        val prevBest = prefs.getInt(key, if (modeTimed) 0 else 99999)

        val isRecord = (misses == 0) && if (modeTimed) hits > prevBest else (avg in 1 until prevBest)
        val edit = prefs.edit()
        if (isRecord) edit.putInt(key, if (modeTimed) hits else avg)

        edit.putBoolean("reflex_dots_last_has", true)
        edit.putInt("reflex_dots_last_diff", difficulty)
        edit.putBoolean("reflex_dots_last_timed", modeTimed)
        edit.putInt("reflex_dots_last_hits", hits)
        edit.putInt("reflex_dots_last_misses", misses)
        edit.putInt("reflex_dots_last_avg", avg)
        edit.putInt("reflex_dots_last_fastest", fastest)
        edit.putBoolean("reflex_dots_last_record", isRecord)

        val entry = "$difficulty|${if (modeTimed) 1 else 0}|$hits|$misses|$avg|$fastest|${if (isRecord) 1 else 0}"
        val raw = prefs.getString("reflex_dots_recent", "") ?: ""
        val list = if (raw.isBlank()) mutableListOf() else raw.split(";").filter { it.isNotBlank() }.toMutableList()
        list.add(0, entry)
        while (list.size > 5) list.removeAt(list.lastIndex)
        edit.putString("reflex_dots_recent", list.joinToString(";"))
        edit.apply()

        setResult(RESULT_OK)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        running = false
        handler.removeCallbacksAndMessages(null)
        try { toneGen?.release() } catch (_: Exception) {}
    }
}
