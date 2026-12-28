package com.example.pocketsensor

import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Html
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlin.math.roundToInt

class MechanicsActivity : AppCompatActivity() {

    private lateinit var mechView: MechanicsView
    private lateinit var tabProj: MaterialButton
    private lateinit var tabPend: MaterialButton
    private lateinit var tabCol: MaterialButton
    private lateinit var tabGrav: MaterialButton
    private lateinit var btnRun: MaterialButton
    private lateinit var btnReset: MaterialButton
    private lateinit var controlsCard: LinearLayout
    private lateinit var gravZoomBar: View
    private lateinit var sbGravZoom: SeekBar
    private val metricLabelViews = mutableListOf<TextView>()
    private val metricValueViews = mutableListOf<TextView>()
    private var lastMetricCount = -1
    private var syncingZoom = false

    private var currentTab = 0
    private var isLandscape = false
    private val violet = Color.parseColor("#10B981")

    private fun en() = LangManager.isEnglish

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)
        setContentView(R.layout.activity_mechanics)

        findViewById<MaterialButton>(R.id.btnMechBack).setOnClickListener { finish() }
        val btnRotate = findViewById<MaterialButton>(R.id.btnMechRotate)
        btnRotate.text = if (en()) "Landscape" else "Xoay ngang"
        btnRotate.setOnClickListener {
            isLandscape = !isLandscape
            requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            btnRotate.text = if (isLandscape) {
                if (en()) "Portrait" else "Xoay dọc"
            } else {
                if (en()) "Landscape" else "Xoay ngang"
            }
        }

        mechView = findViewById(R.id.mechanicsView)
        tabProj = findViewById(R.id.tabMechProj)
        tabPend = findViewById(R.id.tabMechPend)
        tabCol = findViewById(R.id.tabMechCol)
        tabGrav = findViewById(R.id.tabMechGrav)
        btnRun = findViewById(R.id.btnMechRun)
        btnReset = findViewById(R.id.btnMechReset)
        controlsCard = findViewById(R.id.mechControlsCard)
        gravZoomBar = findViewById(R.id.gravZoomBar)
        sbGravZoom = findViewById(R.id.sbGravZoom)
        val btnZoomIn = findViewById<TextView>(R.id.btnGravZoomIn)
        val btnZoomOut = findViewById<TextView>(R.id.btnGravZoomOut)

        fun applyZoom(z: Float) {
            val clamped = z.coerceIn(0.45f, 3.0f)
            mechView.gravZoom = clamped
            syncingZoom = true
            sbGravZoom.progress = (((clamped - 0.45f) / 2.55f) * 255f).roundToInt().coerceIn(0, 255)
            syncingZoom = false
            mechView.invalidate()
        }
        sbGravZoom.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (!fromUser || syncingZoom) return
                mechView.gravZoom = 0.45f + (p / 255f) * 2.55f
                mechView.invalidate()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        btnZoomIn.setOnClickListener { applyZoom(mechView.gravZoom + 0.25f) }
        btnZoomOut.setOnClickListener { applyZoom(mechView.gravZoom - 0.25f) }
        mechView.onGravZoomChanged = { z ->
            syncingZoom = true
            sbGravZoom.progress = (((z - 0.45f) / 2.55f) * 255f).roundToInt().coerceIn(0, 255)
            syncingZoom = false
        }

        val r1 = findViewById<LinearLayout>(R.id.mechMetricsRow1)
        val r2 = findViewById<LinearLayout>(R.id.mechMetricsRow2)
        val tvStatus = findViewById<TextView>(R.id.tvMechStatus)

        mechView.onParamsChangedByTouch = {
            if (!mechView.isRunning) buildControls()
        }
        mechView.onMetricsUpdated = { metrics, status, colorHex ->
            renderMetrics(r1, r2, tvStatus, metrics, status, colorHex)
            updateRunButtonLabel()
        }

        tabProj.setOnClickListener { switchTab(0) }
        tabPend.setOnClickListener { switchTab(1) }
        tabCol.setOnClickListener { switchTab(2) }
        tabGrav.setOnClickListener { switchTab(3) }

        btnRun.setOnClickListener {
            mechView.startPause()
            updateRunButtonLabel()
        }
        btnReset.setOnClickListener {
            mechView.resetSim()
            updateRunButtonLabel()
        }

        LangManager.applyToView(findViewById(android.R.id.content))
        switchTab(0)
    }

    private fun updateRunButtonLabel() {
        val running = mechView.isRunning
        btnRun.text = when {
            running -> if (en()) "⏸ Pause" else "⏸ Tạm dừng"
            currentTab == 0 -> if (en()) "▶ Launch" else "▶ Bắn thử"
            else -> if (en()) "▶ Run" else "▶ Chạy"
        }
        btnRun.backgroundTintList = ColorStateList.valueOf(
            Color.parseColor(if (running) "#F59E0B" else "#10B981")
        )
    }

    private fun switchTab(idx: Int) {
        currentTab = idx
        val secBg = ContextCompat.getColor(this, R.color.btn_secondary)
        val priText = ContextCompat.getColor(this, R.color.text_primary)
        listOf(tabProj, tabPend, tabCol, tabGrav).forEachIndexed { i, b ->
            val act = i == idx
            b.backgroundTintList = ColorStateList.valueOf(if (act) violet else secBg)
            b.setTextColor(if (act) Color.WHITE else priText)
        }
        mechView.mode = when (idx) {
            1 -> MechanicsView.Mode.PENDULUM
            2 -> MechanicsView.Mode.COLLISION
            3 -> MechanicsView.Mode.GRAVITY
            else -> MechanicsView.Mode.PROJECTILE
        }
        gravZoomBar.visibility = if (idx == 3) View.VISIBLE else View.GONE
        buildControls()
        updateRunButtonLabel()
    }

    private fun renderMetrics(
        row1: LinearLayout,
        row2: LinearLayout,
        tvStatus: TextView,
        items: List<MechanicsView.MechMetric>,
        statusText: String,
        statusHex: String
    ) {
        if (lastMetricCount == items.size && metricValueViews.size == items.size) {
            items.forEachIndexed { i, m ->
                metricLabelViews[i].text = Html.fromHtml(m.labelHtml, Html.FROM_HTML_MODE_COMPACT)
                metricLabelViews[i].setTextColor(Color.parseColor(m.accentHex))
                metricValueViews[i].text = m.value
            }
            tvStatus.text = statusText
            tvStatus.setTextColor(Color.parseColor(statusHex))
            return
        }
        lastMetricCount = items.size
        metricLabelViews.clear()
        metricValueViews.clear()
        row1.removeAllViews()
        row2.removeAllViews()
        val dp = resources.displayMetrics.density
        val surface = ContextCompat.getColor(this, R.color.surface_inner)
        val strokeCol = ContextCompat.getColor(this, R.color.card_stroke)
        val valueCol = ContextCompat.getColor(this, R.color.text_primary)

        val split = if (items.size <= 3) items.size else (items.size + 1) / 2
        val firstRow = items.take(split)
        val secondRow = items.drop(split)

        fun fillRow(target: LinearLayout, list: List<MechanicsView.MechMetric>) {
            if (list.isEmpty()) { target.visibility = View.GONE; return }
            target.visibility = View.VISIBLE
            list.forEachIndexed { idx, m ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding((6 * dp).toInt(), (7 * dp).toInt(), (6 * dp).toInt(), (7 * dp).toInt())
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 10f * dp
                        setColor(surface)
                        setStroke((1 * dp).toInt(), strokeCol)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = (6 * dp).toInt()
                    }
                }
                val lbl = TextView(this).apply {
                    text = Html.fromHtml(m.labelHtml, Html.FROM_HTML_MODE_COMPACT)
                    setTextColor(Color.parseColor(m.accentHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.SERIF
                    gravity = Gravity.CENTER
                    maxLines = 2
                    includeFontPadding = true
                    setPadding(0, 0, 0, (3 * dp).toInt())
                }
                val v = TextView(this).apply {
                    text = m.value
                    setTextColor(valueCol)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    maxLines = 1
                }
                tile.addView(lbl)
                tile.addView(v)
                metricLabelViews.add(lbl)
                metricValueViews.add(v)
                target.addView(tile)
            }
        }
        fillRow(row1, firstRow)
        fillRow(row2, secondRow)
        tvStatus.text = statusText
        tvStatus.setTextColor(Color.parseColor(statusHex))
    }

    private fun makeChipButton(textStr: String, active: Boolean, marginEndDp: Int = 0, onClick: () -> Unit): MaterialButton {
        val dp = resources.displayMetrics.density
        val secBg = ContextCompat.getColor(this, R.color.btn_secondary)
        val priText = ContextCompat.getColor(this, R.color.text_primary)
        return MaterialButton(this).apply {
            text = textStr
            isAllCaps = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            minWidth = 0; minHeight = 0
            insetTop = 0; insetBottom = 0
            setPadding((4 * dp).toInt(), 0, (4 * dp).toInt(), 0)
            cornerRadius = (10 * dp).toInt()
            backgroundTintList = ColorStateList.valueOf(if (active) violet else secBg)
            setTextColor(if (active) Color.WHITE else priText)
            layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
                if (marginEndDp > 0) marginEnd = (marginEndDp * dp).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun addSliderRow(
        label: String,
        displayVal: String,
        currentVal: Float,
        minVal: Float,
        maxVal: Float,
        steps: Int,
        unit: String,
        allowSigned: Boolean = false,
        onValue: (Float) -> Unit
    ) {
        val dp = resources.displayMetrics.density
        val priText = ContextCompat.getColor(this, R.color.text_primary)

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * dp).toInt(), 0, (2 * dp).toInt())
        }
        val tvLbl = TextView(this).apply {
            text = label
            setTextColor(priText)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pill = TextView(this).apply {
            text = "$displayVal ✎"
            setTextColor(Color.parseColor("#6EE7B7"))
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 9f * dp
                setColor(Color.parseColor("#064E3B"))
                setStroke((1 * dp).toInt(), violet)
            }
            setOnClickListener {
                ModernInputDialog.showNumber(
                    context = this@MechanicsActivity,
                    title = label,
                    currentValue = currentVal,
                    minVal = minVal,
                    maxVal = maxVal,
                    allowSigned = allowSigned,
                    unit = unit
                ) { v ->
                    onValue(v)
                    buildControls()
                }
            }
        }
        head.addView(tvLbl)
        head.addView(pill)
        controlsCard.addView(head)

        val sb = SeekBar(this).apply {
            max = steps
            progress = (((currentVal - minVal) / (maxVal - minVal)) * steps).roundToInt().coerceIn(0, steps)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val valNow = minVal + (p.toFloat() / steps) * (maxVal - minVal)
                    onValue(valNow)
                    pill.text = (if (unit == "°") "%.0f° ✎" else "%.1f $unit ✎").format(valNow)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        controlsCard.addView(sb)
    }

    private fun buildControls() {
        controlsCard.removeAllViews()
        val dp = resources.displayMetrics.density

        when (currentTab) {
            0 -> { // PROJECTILE
                val gRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 3f
                    setPadding(0, 0, 0, (8 * dp).toInt())
                }
                val isEarth = mechView.projG > 8f
                val isMoon = mechView.projG < 2.5f
                val isMars = !isEarth && !isMoon
                gRow.addView(makeChipButton(if (en()) "Earth" else "Trái Đất", isEarth, 4) {
                    mechView.projG = 9.81f; mechView.resetSim(); buildControls()
                })
                gRow.addView(makeChipButton(if (en()) "Moon" else "Mặt Trăng", isMoon, 4) {
                    mechView.projG = 1.62f; mechView.resetSim(); buildControls()
                })
                gRow.addView(makeChipButton(if (en()) "Mars" else "Sao Hỏa", isMars, 0) {
                    mechView.projG = 3.72f; mechView.resetSim(); buildControls()
                })
                controlsCard.addView(gRow)

                val dragRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 2f
                    setPadding(0, 0, 0, (4 * dp).toInt())
                }
                dragRow.addView(makeChipButton(if (en()) "Vacuum" else "Bỏ qua cản khí", !mechView.projDrag, 4) {
                    mechView.projDrag = false; mechView.resetSim(); buildControls()
                })
                dragRow.addView(makeChipButton(if (en()) "Air Drag" else "Có sức cản khí", mechView.projDrag, 0) {
                    mechView.projDrag = true; mechView.resetSim(); buildControls()
                })
                controlsCard.addView(dragRow)

                addSliderRow(if (en()) "Initial speed v₀" else "Vận tốc đầu v₀", "%.1f m/s".format(mechView.projV0), mechView.projV0, 1f, 60f, 59, "m/s") {
                    mechView.projV0 = it; mechView.resetSim()
                }
                addSliderRow(if (en()) "Launch angle α" else "Góc ném α", "%.0f°".format(mechView.projAngleDeg), mechView.projAngleDeg, 0f, 90f, 90, "°") {
                    mechView.projAngleDeg = it; mechView.resetSim()
                }
                addSliderRow(if (en()) "Initial height h₀" else "Độ cao h₀", "%.1f m".format(mechView.projH0), mechView.projH0, 0f, 50f, 50, "m") {
                    mechView.projH0 = it; mechView.resetSim()
                }
            }
            1 -> { // PENDULUM
                val tRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 2f
                    setPadding(0, 0, 0, (8 * dp).toInt())
                }
                val isSimple = mechView.pendType == MechanicsView.PendulumType.SIMPLE
                tRow.addView(makeChipButton(if (en()) "Simple Pendulum" else "Con lắc đơn", isSimple, 4) {
                    mechView.pendType = MechanicsView.PendulumType.SIMPLE; mechView.resetSim(); buildControls()
                })
                tRow.addView(makeChipButton(if (en()) "Spring-Mass" else "Con lắc lò xo", !isSimple, 0) {
                    mechView.pendType = MechanicsView.PendulumType.SPRING; mechView.resetSim(); buildControls()
                })
                controlsCard.addView(tRow)

                val dampRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 2f
                    setPadding(0, 0, 0, (4 * dp).toInt())
                }
                dampRow.addView(makeChipButton(if (en()) "No Damping" else "Không cản khí", !mechView.pendDamping, 4) {
                    mechView.pendDamping = false; mechView.resetSim(); buildControls()
                })
                dampRow.addView(makeChipButton(if (en()) "Air Damping" else "Có cản khí", mechView.pendDamping, 0) {
                    mechView.pendDamping = true; mechView.resetSim(); buildControls()
                })
                controlsCard.addView(dampRow)

                if (isSimple) {
                    addSliderRow(if (en()) "String length l" else "Chiều dài dây l", "%.1f m".format(mechView.pendLength), mechView.pendLength, 0.2f, 3.0f, 28, "m") {
                        mechView.pendLength = it; mechView.notifyMetrics(); mechView.invalidate()
                    }
                    addSliderRow(if (en()) "Initial angle θ₀" else "Biên độ góc θ₀", "%.0f°".format(mechView.pendAngleDeg), mechView.pendAngleDeg, 5f, 70f, 65, "°") {
                        mechView.pendAngleDeg = it; mechView.notifyMetrics(); mechView.invalidate()
                    }
                    addSliderRow(if (en()) "Mass m" else "Khối lượng m", "%.1f kg".format(mechView.pendMass), mechView.pendMass, 0.2f, 5.0f, 48, "kg") {
                        mechView.pendMass = it; mechView.notifyMetrics(); mechView.invalidate()
                    }
                } else {
                    addSliderRow(if (en()) "Stiffness k" else "Độ cứng k", "%.0f N/m".format(mechView.springK), mechView.springK, 5f, 150f, 29, "N/m") {
                        mechView.springK = it; mechView.notifyMetrics(); mechView.invalidate()
                    }
                    addSliderRow(if (en()) "Mass m" else "Khối lượng m", "%.1f kg".format(mechView.pendMass), mechView.pendMass, 0.2f, 5.0f, 48, "kg") {
                        mechView.pendMass = it; mechView.notifyMetrics(); mechView.invalidate()
                    }
                    addSliderRow(if (en()) "Amplitude A" else "Biên độ A", "%.2f m".format(mechView.springAmp), mechView.springAmp, 0.05f, 0.50f, 45, "m") {
                        mechView.springAmp = it; mechView.notifyMetrics(); mechView.invalidate()
                    }
                }
            }
            2 -> { // COLLISION
                val eRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 3f
                    setPadding(0, 0, 0, (6 * dp).toInt())
                }
                val eVal = mechView.colRestitution
                eRow.addView(makeChipButton(if (en()) "Elastic" else "Đàn hồi", eVal >= 0.95f, 4) {
                    mechView.colRestitution = 1.0f; mechView.resetSim(); buildControls()
                })
                eRow.addView(makeChipButton("e = 0.5", eVal in 0.1f..0.9f, 4) {
                    mechView.colRestitution = 0.5f; mechView.resetSim(); buildControls()
                })
                eRow.addView(makeChipButton(if (en()) "Soft (e=0)" else "Mềm (e=0)", eVal <= 0.05f, 0) {
                    mechView.colRestitution = 0.0f; mechView.resetSim(); buildControls()
                })
                controlsCard.addView(eRow)

                val wallRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 2f
                    setPadding(0, 0, 0, (6 * dp).toInt())
                }
                wallRow.addView(makeChipButton(if (en()) "Walls: ON" else "Tường bật lại: BẬT", mechView.colWallsEnabled, 4) {
                    mechView.colWallsEnabled = true; mechView.resetSim(); buildControls()
                })
                wallRow.addView(makeChipButton(if (en()) "Walls: OFF" else "Tường bật lại: TẮT", !mechView.colWallsEnabled, 0) {
                    mechView.colWallsEnabled = false; mechView.resetSim(); buildControls()
                })
                controlsCard.addView(wallRow)

                addSliderRow(if (en()) "Mass m₁" else "Khối lượng m₁", "%.1f kg".format(mechView.colM1), mechView.colM1, 0.5f, 10f, 19, "kg") {
                    mechView.colM1 = it; mechView.resetSim()
                }
                addSliderRow(if (en()) "Speed v₁" else "Vận tốc v₁", "%.1f m/s".format(mechView.colV1Init), mechView.colV1Init, -8f, 8f, 32, "m/s", true) {
                    mechView.colV1Init = it; mechView.resetSim()
                }
                addSliderRow(if (en()) "Mass m₂" else "Khối lượng m₂", "%.1f kg".format(mechView.colM2), mechView.colM2, 0.5f, 10f, 19, "kg") {
                    mechView.colM2 = it; mechView.resetSim()
                }
                addSliderRow(if (en()) "Speed v₂" else "Vận tốc v₂", "%.1f m/s".format(mechView.colV2Init), mechView.colV2Init, -8f, 8f, 32, "m/s", true) {
                    mechView.colV2Init = it; mechView.resetSim()
                }
            }
            3 -> { // GRAVITY
                val pRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 2f
                    setPadding(0, 0, 0, (6 * dp).toInt())
                }
                val isSolar = mechView.gravPreset == MechanicsView.GravPreset.SOLAR
                pRow.addView(makeChipButton(if (en()) "Solar System" else "Hệ Mặt Trời", isSolar, 4) {
                    mechView.loadGravityPreset(MechanicsView.GravPreset.SOLAR); buildControls()
                })
                pRow.addView(makeChipButton(if (en()) "Earth – Moon" else "Trái Đất – Trăng", !isSolar, 0) {
                    mechView.loadGravityPreset(MechanicsView.GravPreset.EARTH_MOON); buildControls()
                })
                controlsCard.addView(pRow)

                val actRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 3f
                    setPadding(0, 0, 0, (6 * dp).toInt())
                }
                actRow.addView(makeChipButton(if (en()) "+ Satellite" else "+ Vệ tinh", true, 4) {
                    mechView.addGravitySatellite()
                })
                actRow.addView(makeChipButton(if (en()) "Trails" else "Vệt quỹ đạo", mechView.gravShowTrails, 4) {
                    mechView.gravShowTrails = !mechView.gravShowTrails; mechView.invalidate(); buildControls()
                })
                actRow.addView(makeChipButton(if (en()) "Vectors" else "Vector F,v", mechView.gravShowVectors, 0) {
                    mechView.gravShowVectors = !mechView.gravShowVectors; mechView.invalidate(); buildControls()
                })
                controlsCard.addView(actRow)

                addSliderRow(if (en()) "Central mass M" else "Khối lượng M", "%.1f×".format(mechView.gravMassScale), mechView.gravMassScale, 0.4f, 2.5f, 21, "×") {
                    mechView.gravMassScale = it; mechView.notifyMetrics()
                }
                /* speed slider added globally below */
            }
        }
        addSliderRow(
            if (en()) "Speed" else "Tốc độ",
            "%.1f×".format(mechView.simSpeed),
            mechView.simSpeed,
            0.5f, 2.0f, 15, "×"
        ) {
            mechView.simSpeed = it
        }
    }
}
