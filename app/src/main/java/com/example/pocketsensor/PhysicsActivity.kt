package com.example.pocketsensor

import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Html
import android.view.Gravity
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

class PhysicsActivity : AppCompatActivity() {

    private lateinit var opticsView: OpticsPlaygroundView
    private lateinit var tvReadout: TextView
    private lateinit var metricsRow1: LinearLayout
    private lateinit var metricsRow2: LinearLayout
    private var lastMetricsKey: String = ""

    private lateinit var tabButtons: List<MaterialButton>
    private lateinit var panels: List<LinearLayout>

    private lateinit var btnToggleAxis: MaterialButton
    private lateinit var btnToggleGround: MaterialButton
    private lateinit var btnToggleFov: MaterialButton

    private lateinit var tvSelectedName: TextView
    private lateinit var rowHeight: LinearLayout
    private lateinit var tvHeightVal: TextView
    private lateinit var seekHeight: SeekBar
    private lateinit var rowFocal: LinearLayout
    private lateinit var tvFocalLabel: TextView
    private lateinit var tvFocalVal: TextView
    private lateinit var seekFocal: SeekBar
    private lateinit var rowAngle: LinearLayout
    private lateinit var tvAngleVal: TextView
    private lateinit var seekAngle: SeekBar
    private lateinit var rowSize: LinearLayout
    private lateinit var tvSizeVal: TextView
    private lateinit var seekSize: SeekBar

    private lateinit var etSolF: EditText
    private lateinit var etSolD: EditText
    private lateinit var etSolH: EditText
    private var suppressSeek = false
    private var currentOpticsTab = 0

    private val accentViolet = Color.parseColor("#10B981")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)
        setContentView(R.layout.activity_physics)
        LangManager.applyToView(findViewById(android.R.id.content))

        opticsView = findViewById(R.id.opticsView)
        tvReadout = findViewById(R.id.tvOpticsReadout)
        metricsRow1 = findViewById(R.id.metricsRow1)
        metricsRow2 = findViewById(R.id.metricsRow2)
        findViewById<View>(R.id.btnSubSettings)?.setOnClickListener { SettingsSheetHelper.show(this) }
        findViewById<MaterialButton>(R.id.btnPhysBack).setOnClickListener { finish() }

                tabButtons = listOf(
            findViewById(R.id.tabOptPlayground),
            findViewById(R.id.tabOptRefraction),
            findViewById(R.id.tabOptPrism),
            findViewById(R.id.tabOptSolver)
        )
        panels = listOf(
            findViewById(R.id.panelOptPlayground),
            findViewById(R.id.panelOptRefraction),
            findViewById(R.id.panelOptPrism),
            findViewById(R.id.panelOptSolver)
        )

        tabButtons.forEachIndexed { idx, btn -> btn.setOnClickListener { selectTab(idx) } }

        opticsView.onReadoutUpdated = { msg -> tvReadout.text = msg }
        opticsView.onMetricsUpdated = { list, badge, hex -> renderMetrics(list, badge, hex) }
        opticsView.onSelectionChanged = { elem -> syncSelectedSliders(elem) }
        opticsView.onSolverDragged = { d -> etSolD.setText("%.1f".format(d)) }

        setupPlaygroundControls()
        setupRefractionControls()
        setupPrismControls()
        setupSolverControls()

        selectTab(0)
        syncSelectedSliders(opticsView.getSelected())
    }

    private fun renderMetrics(
        items: List<OpticsPlaygroundView.ReadoutMetric>,
        badgeText: String,
        badgeHex: String
    ) {
        val key = items.joinToString("|") { "${it.labelHtml}:${it.value}" } + "#" + badgeText
        if (key == lastMetricsKey) return
        lastMetricsKey = key

        metricsRow1.removeAllViews()
        metricsRow2.removeAllViews()

        val row1Items = if (items.size > 4) items.take(3) else items
        val row2Items = if (items.size > 4) items.drop(3) else emptyList()

        val isDark = Color.red(ContextCompat.getColor(this, R.color.bg_dark)) < 80
        val tileBgColor = if (isDark) Color.argb(22, 255, 255, 255) else Color.argb(16, 15, 23, 42)
        val dp = resources.displayMetrics.density

        fun populateRow(row: LinearLayout, list: List<OpticsPlaygroundView.ReadoutMetric>) {
            row.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
            list.forEachIndexed { idx, m ->
                val accent = try {
                    if (m.accentHex.isNotEmpty()) Color.parseColor(m.accentHex)
                    else ContextCompat.getColor(this, R.color.text_primary)
                } catch (_: Exception) {
                    ContextCompat.getColor(this, R.color.text_primary)
                }

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding((6 * dp).toInt(), (5 * dp).toInt(), (6 * dp).toInt(), (5 * dp).toInt())
                    background = GradientDrawable().apply {
                        cornerRadius = 10f * dp
                        setColor(tileBgColor)
                        setStroke((1f * dp).toInt(), Color.argb(65, Color.red(accent), Color.green(accent), Color.blue(accent)))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = if (idx == 0) 0 else (4 * dp).toInt()
                    }
                }

                val lbl = TextView(this).apply {
                    text = Html.fromHtml(m.labelHtml, Html.FROM_HTML_MODE_COMPACT)
                    typeface = Typeface.SERIF
                    textSize = 11.5f
                    includeFontPadding = true
                    setPadding(0, 0, 0, (3 * dp).toInt())
                    setTextColor(accent)
                    gravity = Gravity.CENTER
                    maxLines = 2
                }
                val valTv = TextView(this).apply {
                    text = m.value
                    textSize = 12.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(this@PhysicsActivity, R.color.text_primary))
                    gravity = Gravity.CENTER
                    maxLines = 1
                }
                card.addView(lbl)
                card.addView(valTv)
                row.addView(card)
            }
        }

        populateRow(metricsRow1, row1Items)
        populateRow(metricsRow2, row2Items)

        tvReadout.text = if (badgeText.isNotEmpty()) "● $badgeText" else ""
        tvReadout.visibility = if (badgeText.isNotEmpty()) View.VISIBLE else View.GONE
        val badgeColor = try {
            Color.parseColor(badgeHex)
        } catch (_: Exception) {
            ContextCompat.getColor(this, R.color.text_secondary)
        }
        tvReadout.setTextColor(badgeColor)
    }

    private fun stylePill(btn: MaterialButton, active: Boolean) {
        if (active) {
            btn.backgroundTintList = ColorStateList.valueOf(accentViolet)
            btn.setTextColor(Color.WHITE)
        } else {
            btn.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.btn_secondary))
            btn.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
    }

    private fun selectTab(idx: Int) {
        currentOpticsTab = idx
        tabButtons.forEachIndexed { i, btn -> stylePill(btn, i == idx) }
        panels.forEachIndexed { i, p -> p.visibility = if (i == idx) View.VISIBLE else View.GONE }
        opticsView.mode = when (idx) {
            0 -> OpticsPlaygroundView.Mode.PLAYGROUND
            1 -> OpticsPlaygroundView.Mode.REFRACTION
            2 -> OpticsPlaygroundView.Mode.PRISM
            else -> OpticsPlaygroundView.Mode.SOLVER
        }
    }

    private fun promptNumberInput(
        title: String,
        currentValue: Float,
        minVal: Float,
        maxVal: Float,
        allowSigned: Boolean = false,
        onApply: (Float) -> Unit
    ) {
        ModernInputDialog.showNumber(
            context = this,
            title = title,
            currentValue = currentValue,
            minVal = minVal,
            maxVal = maxVal,
            allowSigned = allowSigned,
            onApply = onApply
        )
    }

    private fun elementLabel(type: OpticsPlaygroundView.ElemType): String = when (type) {
        OpticsPlaygroundView.ElemType.OBJECT_ARROW -> LangManager.tr("Vật mũi tên AB")
        OpticsPlaygroundView.ElemType.CONVEX_LENS -> if (LangManager.isEnglish) "Convex Lens (↑↓)" else "TK hội tụ (↑↓)"
        OpticsPlaygroundView.ElemType.CONCAVE_LENS -> if (LangManager.isEnglish) "Concave Lens (∨∧)" else "TK phân kỳ (∨∧)"
        OpticsPlaygroundView.ElemType.FLAT_MIRROR -> if (LangManager.isEnglish) "Flat Mirror" else "Gương phẳng (GP)"
        OpticsPlaygroundView.ElemType.CONCAVE_MIRROR -> if (LangManager.isEnglish) "Concave Mirror" else "Gương cầu lõm"
        OpticsPlaygroundView.ElemType.CONVEX_MIRROR -> if (LangManager.isEnglish) "Convex Mirror" else "Gương cầu lồi"
        OpticsPlaygroundView.ElemType.PRISM -> if (LangManager.isEnglish) "Prism" else "Lăng kính (LK)"
        OpticsPlaygroundView.ElemType.EYE -> LangManager.tr("Mắt (thị trường)")
    }

    private fun showAddElementDialog() {
        val types = arrayOf(
            OpticsPlaygroundView.ElemType.OBJECT_ARROW,
            OpticsPlaygroundView.ElemType.CONVEX_LENS,
            OpticsPlaygroundView.ElemType.CONCAVE_LENS,
            OpticsPlaygroundView.ElemType.FLAT_MIRROR,
            OpticsPlaygroundView.ElemType.CONCAVE_MIRROR,
            OpticsPlaygroundView.ElemType.CONVEX_MIRROR,
            OpticsPlaygroundView.ElemType.PRISM
        )
        val labels = types.map { elementLabel(it) }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(LangManager.tr("Thêm quang cụ"))
            .setItems(labels) { _, which -> opticsView.addElement(types[which]) }
            .setNegativeButton(LangManager.tr("Hủy"), null)
            .show()
    }

    private fun setupPlaygroundControls() {
        findViewById<MaterialButton>(R.id.btnEditD1).text = if (LangManager.isEnglish) "Set d₁ ✎" else "Nhập d₁ ✎"
        findViewById<MaterialButton>(R.id.btnEditL).text = if (LangManager.isEnglish) "Set L (O₁O₂) ✎" else "Nhập L (O₁O₂) ✎"

        findViewById<MaterialButton>(R.id.btnAddElement).setOnClickListener { showAddElementDialog() }

        findViewById<MaterialButton>(R.id.btnEditD1).setOnClickListener {
            val cur = opticsView.getD1Cm()
            if (cur == null) {
                Toast.makeText(this, if (LangManager.isEnglish) "Add a lens/mirror first" else "Hãy thêm thấu kính/gương trước", Toast.LENGTH_SHORT).show()
            } else {
                promptNumberInput(if (LangManager.isEnglish) "Distance d₁ (cm)" else "Khoảng cách d₁ (cm)", cur, 1f, 200f) { v ->
                    opticsView.setD1Cm(v)
                }
            }
        }
        findViewById<MaterialButton>(R.id.btnEditL).setOnClickListener {
            val cur = opticsView.getLCm()
            if (cur == null) {
                Toast.makeText(this, if (LangManager.isEnglish) "Add at least 2 lenses/mirrors" else "Cần ít nhất 2 quang cụ để nhập L", Toast.LENGTH_SHORT).show()
            } else {
                promptNumberInput(if (LangManager.isEnglish) "Distance L = O₁O₂ (cm)" else "Khoảng cách L = O₁O₂ (cm)", cur, 2f, 250f) { v ->
                    opticsView.setLCm(v)
                }
            }
        }
                findViewById<MaterialButton>(R.id.btnOptDelete).setOnClickListener {
            val removed = opticsView.deleteSelected()
            Toast.makeText(
                this,
                if (removed) {
                    if (LangManager.isEnglish) "Element deleted" else "Đã xóa quang cụ"
                } else {
                    if (LangManager.isEnglish) "Select an element first" else "Chưa chọn quang cụ để xóa"
                },
                Toast.LENGTH_SHORT
            ).show()
        }

        findViewById<MaterialButton>(R.id.btnOptDefault).setOnClickListener { opticsView.loadDefaultPlayground() }

        btnToggleAxis = findViewById(R.id.btnToggleAxis)
        btnToggleGround = findViewById(R.id.btnToggleGround)
        btnToggleFov = findViewById(R.id.btnToggleFov)

        btnToggleAxis.setOnClickListener {
            opticsView.showPrincipalAxis = !opticsView.showPrincipalAxis
            stylePill(btnToggleAxis, opticsView.showPrincipalAxis)
        }
        btnToggleGround.setOnClickListener {
            opticsView.showGround = !opticsView.showGround
            stylePill(btnToggleGround, opticsView.showGround)
        }
        btnToggleFov.setOnClickListener {
            opticsView.showFieldOfView = !opticsView.showFieldOfView
            stylePill(btnToggleFov, opticsView.showFieldOfView)
        }

        tvSelectedName = findViewById(R.id.tvOptSelectedName)
        rowHeight = findViewById(R.id.rowOptHeight)
        tvHeightVal = findViewById(R.id.tvOptHeightVal)
        seekHeight = findViewById(R.id.seekOptHeight)
        rowFocal = findViewById(R.id.rowOptFocal)
        tvFocalLabel = findViewById(R.id.tvOptFocalLabel)
        tvFocalVal = findViewById(R.id.tvOptFocalVal)
        seekFocal = findViewById(R.id.seekOptFocal)
        rowAngle = findViewById(R.id.rowOptAngle)
        tvAngleVal = findViewById(R.id.tvOptAngleVal)
        seekAngle = findViewById(R.id.seekOptAngle)
        rowSize = findViewById(R.id.rowOptSize)
        tvSizeVal = findViewById(R.id.tvOptSizeVal)
        seekSize = findViewById(R.id.seekOptSize)

        tvHeightVal.setOnClickListener {
            val el = opticsView.getSelected() ?: return@setOnClickListener
            promptNumberInput(
                if (LangManager.isEnglish) "Object height h (cm)" else "Chiều cao vật h (cm)",
                el.heightCm, 0.5f, 30f
            ) { v ->
                el.heightCm = v
                syncSelectedSliders(el)
                opticsView.invalidate()
            }
        }

        tvFocalVal.setOnClickListener {
            val el = opticsView.getSelected() ?: return@setOnClickListener
            if (el.type == OpticsPlaygroundView.ElemType.PRISM) {
                promptNumberInput(
                    if (LangManager.isEnglish) "Refractive index n" else "Chiết suất n",
                    el.ior, 1.05f, 3.0f
                ) { v ->
                    el.ior = v
                    syncSelectedSliders(el)
                    opticsView.invalidate()
                }
            } else {
                promptNumberInput(
                    if (LangManager.isEnglish) "Focal length f (cm)" else "Tiêu cự f (cm)",
                    el.focalCm, 1f, 200f
                ) { v ->
                    el.focalCm = v
                    syncSelectedSliders(el)
                    opticsView.invalidate()
                }
            }
        }

        tvAngleVal.setOnClickListener {
            val el = opticsView.getSelected() ?: return@setOnClickListener
            promptNumberInput(
                if (LangManager.isEnglish) "Rotation angle (°)" else "Góc xoay (°)",
                el.angleDeg, -360f, 360f, allowSigned = true
            ) { v ->
                el.angleDeg = v
                syncSelectedSliders(el)
                opticsView.invalidate()
            }
        }

        tvSizeVal.setOnClickListener {
            val el = opticsView.getSelected() ?: return@setOnClickListener
            promptNumberInput(
                if (LangManager.isEnglish) "Element size (%)" else "Kích thước (%)",
                el.length * 100f, 20f, 200f
            ) { v ->
                el.length = v / 100f
                syncSelectedSliders(el)
                opticsView.invalidate()
            }
        }

        seekHeight.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (suppressSeek) return
                val el = opticsView.getSelected() ?: return
                if (el.type == OpticsPlaygroundView.ElemType.OBJECT_ARROW) {
                    el.heightCm = 0.5f + p / 10f
                    tvHeightVal.text = "%.1f cm ✎".format(el.heightCm)
                    opticsView.invalidate()
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        seekFocal.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (suppressSeek) return
                val el = opticsView.getSelected() ?: return
                if (el.type == OpticsPlaygroundView.ElemType.PRISM) {
                    el.ior = 1.10f + (p / 156f) * 1.40f
                    tvFocalVal.text = "%.2f ✎".format(el.ior)
                } else {
                    el.focalCm = 2.0f + p * 0.5f
                    tvFocalVal.text = "%.1f cm ✎".format(el.focalCm)
                }
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        seekAngle.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (suppressSeek) return
                val deg = (p - 180).toFloat()
                opticsView.getSelected()?.let {
                    it.angleDeg = deg
                    tvAngleVal.text = "${deg.toInt()}° ✎"
                    opticsView.invalidate()
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        seekSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (suppressSeek) return
                val el = opticsView.getSelected() ?: return
                el.length = (20 + p) / 100f
                tvSizeVal.text = "${20 + p}% ✎"
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })
    }

    private fun syncSelectedSliders(el: OpticsPlaygroundView.OpticsElement?) {
        if (!::seekAngle.isInitialized) return
        suppressSeek = true

        if (el == null) {
            tvSelectedName.text = if (LangManager.isEnglish) "Selected: None" else "Chưa chọn quang cụ"
            rowHeight.visibility = View.GONE
            rowFocal.visibility = View.GONE
            rowAngle.visibility = View.GONE
            rowSize.visibility = View.GONE
            suppressSeek = false
            return
        }

        tvSelectedName.text = (if (LangManager.isEnglish) "Selected: " else "Đang chọn: ") + elementLabel(el.type)

        val showHeight = el.type == OpticsPlaygroundView.ElemType.OBJECT_ARROW
        val showFocal = el.type == OpticsPlaygroundView.ElemType.CONVEX_LENS ||
            el.type == OpticsPlaygroundView.ElemType.CONCAVE_LENS ||
            el.type == OpticsPlaygroundView.ElemType.CONCAVE_MIRROR ||
            el.type == OpticsPlaygroundView.ElemType.CONVEX_MIRROR ||
            el.type == OpticsPlaygroundView.ElemType.PRISM
        val showAngle = el.type != OpticsPlaygroundView.ElemType.EYE
        val showSize = el.type != OpticsPlaygroundView.ElemType.OBJECT_ARROW &&
            el.type != OpticsPlaygroundView.ElemType.EYE

        rowHeight.visibility = if (showHeight) View.VISIBLE else View.GONE
        rowFocal.visibility = if (showFocal) View.VISIBLE else View.GONE
        rowAngle.visibility = if (showAngle) View.VISIBLE else View.GONE
        rowSize.visibility = if (showSize) View.VISIBLE else View.GONE

        if (showHeight) {
            seekHeight.progress = ((el.heightCm - 0.5f) * 10f).toInt().coerceIn(0, 195)
            tvHeightVal.text = "%.1f cm ✎".format(el.heightCm)
        }
        if (showFocal) {
            if (el.type == OpticsPlaygroundView.ElemType.PRISM) {
                tvFocalLabel.text = if (LangManager.isEnglish) "Index n" else "Chiết suất n"
                seekFocal.progress = (((el.ior - 1.10f) / 1.40f) * 156f).toInt().coerceIn(0, 156)
                tvFocalVal.text = "%.2f ✎".format(el.ior)
            } else {
                tvFocalLabel.text = if (LangManager.isEnglish) "Focal f" else "Tiêu cự f"
                seekFocal.progress = ((el.focalCm - 2.0f) / 0.5f).toInt().coerceIn(0, 156)
                tvFocalVal.text = "%.1f cm ✎".format(el.focalCm)
            }
        }
        if (showAngle) {
            val normDeg = (((el.angleDeg.toInt() + 180) % 360) + 360) % 360
            seekAngle.progress = normDeg.coerceIn(0, 360)
            tvAngleVal.text = "${el.angleDeg.toInt()}° ✎"
        }
        if (showSize) {
            val pct = (el.length * 100f).toInt()
            seekSize.progress = (pct - 20).coerceIn(0, 130)
            tvSizeVal.text = "$pct% ✎"
        }

        suppressSeek = false
    }

    private fun setupRefractionControls() {
        val bRay = findViewById<MaterialButton>(R.id.btnRefRay)
        val bPt = findViewById<MaterialButton>(R.id.btnRefPoint)
        val bBeam = findViewById<MaterialButton>(R.id.btnRefBeam)
        val kindBtns = listOf(bRay, bPt, bBeam)
        fun setKind(idx: Int, kind: OpticsPlaygroundView.SourceKind) {
            kindBtns.forEachIndexed { i, b -> stylePill(b, i == idx) }
            opticsView.refSourceKind = kind
            opticsView.invalidate()
        }
        bRay.setOnClickListener { setKind(0, OpticsPlaygroundView.SourceKind.RAY) }
        bPt.setOnClickListener { setKind(1, OpticsPlaygroundView.SourceKind.POINT) }
        bBeam.setOnClickListener { setKind(2, OpticsPlaygroundView.SourceKind.BEAM) }

        val tvAng = findViewById<TextView>(R.id.tvRefAngleVal)
        val seekAng = findViewById<SeekBar>(R.id.seekRefAngle)
        tvAng.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Incidence i (°)" else "Góc tới i (°)", opticsView.refIncidenceDeg, 0f, 85f) { v ->
                opticsView.refIncidenceDeg = v
                seekAng.progress = v.toInt()
                tvAng.text = "${v.toInt()}° ✎"
                opticsView.invalidate()
            }
        }
        seekAng.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refIncidenceDeg = p.toFloat()
                tvAng.text = "$p° ✎"
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvN1 = findViewById<TextView>(R.id.tvRefN1Val)
        val seekN1 = findViewById<SeekBar>(R.id.seekRefN1)
        tvN1.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Medium 1 (n₁)" else "Môi trường 1 (n₁)", opticsView.refN1, 1.0f, 2.5f) { v ->
                opticsView.refN1 = v
                seekN1.progress = ((v - 1.0f) * 100f).toInt().coerceIn(0, 150)
                tvN1.text = "%.2f ✎".format(v)
                opticsView.invalidate()
            }
        }
        seekN1.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refN1 = 1.00f + p / 100f
                tvN1.text = "%.2f ✎".format(opticsView.refN1)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvN2 = findViewById<TextView>(R.id.tvRefN2Val)
        val seekN2 = findViewById<SeekBar>(R.id.seekRefN2)
        tvN2.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Medium 2 (n₂)" else "Môi trường 2 (n₂)", opticsView.refN2, 1.0f, 2.5f) { v ->
                opticsView.refN2 = v
                seekN2.progress = ((v - 1.0f) * 100f).toInt().coerceIn(0, 150)
                tvN2.text = "%.2f ✎".format(v)
                opticsView.invalidate()
            }
        }
        seekN2.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refN2 = 1.00f + p / 100f
                tvN2.text = "%.2f ✎".format(opticsView.refN2)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvDepth = findViewById<TextView>(R.id.tvRefDepthVal)
        val seekDepth = findViewById<SeekBar>(R.id.seekRefDepth)
        tvDepth.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Depth h₂ (cm)" else "Độ sâu đáy h₂ (cm)", opticsView.refDepth, 1f, 30f) { v ->
                opticsView.refDepth = v
                seekDepth.progress = (v - 2f).toInt().coerceIn(0, 18)
                tvDepth.text = "%.1f cm ✎".format(v)
                opticsView.invalidate()
            }
        }
        seekDepth.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refDepth = 2f + p
                tvDepth.text = "%.1f cm ✎".format(opticsView.refDepth)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })
    }

    private fun setupPrismControls() {
        val tvApex = findViewById<TextView>(R.id.tvPrismApexVal)
        val seekApex = findViewById<SeekBar>(R.id.seekPrismApex)
        tvApex.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Apex angle A (°)" else "Góc chiết quang A (°)", opticsView.prismApexDeg, 20f, 90f) { v ->
                opticsView.prismApexDeg = v
                seekApex.progress = (v - 20f).toInt().coerceIn(0, 70)
                tvApex.text = "%.0f° ✎".format(v)
                opticsView.invalidate()
            }
        }
        seekApex.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.prismApexDeg = 20f + p
                tvApex.text = "%.0f° ✎".format(opticsView.prismApexDeg)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvIor = findViewById<TextView>(R.id.tvPrismIorVal)
        val seekIor = findViewById<SeekBar>(R.id.seekPrismIor)
        tvIor.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Refractive index n" else "Chiết suất n", opticsView.prismIor, 1.1f, 2.4f) { v ->
                opticsView.prismIor = v
                seekIor.progress = ((v - 1.20f) * 100f).toInt().coerceIn(0, 100)
                tvIor.text = "%.2f ✎".format(v)
                opticsView.invalidate()
            }
        }
        seekIor.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.prismIor = 1.20f + p / 100f
                tvIor.text = "%.2f ✎".format(opticsView.prismIor)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvInc = findViewById<TextView>(R.id.tvPrismIncVal)
        val seekInc = findViewById<SeekBar>(R.id.seekPrismInc)
        tvInc.setOnClickListener {
            promptNumberInput(if (LangManager.isEnglish) "Incidence i₁ (°)" else "Góc tới i₁ (°)", opticsView.prismIncidenceDeg, 0f, 88f) { v ->
                opticsView.prismIncidenceDeg = v
                seekInc.progress = v.toInt().coerceIn(0, 85)
                tvInc.text = "%.0f° ✎".format(v)
                opticsView.invalidate()
            }
        }
        seekInc.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.prismIncidenceDeg = p.toFloat()
                tvInc.text = "%.0f° ✎".format(opticsView.prismIncidenceDeg)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val btnDisp = findViewById<MaterialButton>(R.id.btnPrismDisperse)
        btnDisp.setOnClickListener {
            opticsView.prismDisperse = !opticsView.prismDisperse
            stylePill(btnDisp, opticsView.prismDisperse)
            btnDisp.text = if (LangManager.isEnglish) {
                "White light dispersion: ${if (opticsView.prismDisperse) "ON" else "OFF"}"
            } else {
                "Tán sắc ánh sáng trắng: ${if (opticsView.prismDisperse) "BẬT" else "TẮT"}"
            }
            opticsView.invalidate()
        }
    }

    private fun setupSolverControls() {
        etSolF = findViewById(R.id.etSolF)
        etSolD = findViewById(R.id.etSolD)
        etSolH = findViewById(R.id.etSolH)

        val b1 = findViewById<MaterialButton>(R.id.btnSolConvexLens)
        val b2 = findViewById<MaterialButton>(R.id.btnSolConcaveLens)
        val b3 = findViewById<MaterialButton>(R.id.btnSolConcaveMirror)
        val b4 = findViewById<MaterialButton>(R.id.btnSolConvexMirror)
        val all = listOf(b1, b2, b3, b4)

        fun pick(idx: Int, type: OpticsPlaygroundView.SolverType) {
            all.forEachIndexed { i, b -> stylePill(b, i == idx) }
            opticsView.solverType = type
            opticsView.invalidate()
        }
        b1.setOnClickListener { pick(0, OpticsPlaygroundView.SolverType.CONVEX_LENS) }
        b2.setOnClickListener { pick(1, OpticsPlaygroundView.SolverType.CONCAVE_LENS) }
        b3.setOnClickListener { pick(2, OpticsPlaygroundView.SolverType.CONCAVE_MIRROR) }
        b4.setOnClickListener { pick(3, OpticsPlaygroundView.SolverType.CONVEX_MIRROR) }

        findViewById<MaterialButton>(R.id.btnSolApply).setOnClickListener {
            val f = etSolF.text.toString().replace(',', '.').toFloatOrNull()
            val d = etSolD.text.toString().replace(',', '.').toFloatOrNull()
            val h = etSolH.text.toString().replace(',', '.').toFloatOrNull()
            if (f == null || f <= 0f || d == null || d <= 0f || h == null || h <= 0f) {
                Toast.makeText(
                    this,
                    if (LangManager.isEnglish) "Enter valid positive numbers" else "Nhập số dương hợp lệ nhé",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            opticsView.solverFocalCm = f
            opticsView.solverObjDistCm = d
            opticsView.solverObjHeightCm = h
            opticsView.invalidate()
        }

        // Restore last Optics session instantly
        PhysicsStateCache.optics?.let { snap ->
            opticsView.elements.clear()
            opticsView.elements.addAll(snap.elements.map { it.copy() })
            opticsView.viewScale = snap.viewScale
            opticsView.viewPanX = snap.viewPanX
            opticsView.viewPanY = snap.viewPanY
            opticsView.showPrincipalAxis = snap.showPrincipalAxis
            opticsView.showGround = snap.showGround
            opticsView.snapEnabled = snap.snapEnabled
            opticsView.showFieldOfView = snap.showFieldOfView
            opticsView.refN1 = snap.refN1
            opticsView.refN2 = snap.refN2
            opticsView.refIncidenceDeg = snap.refIncidenceDeg
            opticsView.refSourceKind = snap.refSourceKind
            opticsView.refSourceHeight = snap.refSourceHeight
            opticsView.refDepth = snap.refDepth
            opticsView.prismApexDeg = snap.prismApexDeg
            opticsView.prismIor = snap.prismIor
            opticsView.prismIncidenceDeg = snap.prismIncidenceDeg
            opticsView.prismDisperse = snap.prismDisperse
            opticsView.solverType = snap.solverType
            opticsView.solverFocalCm = snap.solverFocalCm
            opticsView.solverObjDistCm = snap.solverObjDistCm
            opticsView.solverObjHeightCm = snap.solverObjHeightCm
            selectTab(snap.tabIdx)
            opticsView.invalidate()
        }
    }

    override fun onPause() {
        super.onPause()
        PhysicsStateCache.optics = PhysicsStateCache.OpticsSnapshot(
            tabIdx = currentOpticsTab,
            elements = opticsView.elements.map { it.copy() },
            viewScale = opticsView.viewScale,
            viewPanX = opticsView.viewPanX,
            viewPanY = opticsView.viewPanY,
            showPrincipalAxis = opticsView.showPrincipalAxis,
            showGround = opticsView.showGround,
            snapEnabled = opticsView.snapEnabled,
            showFieldOfView = opticsView.showFieldOfView,
            refN1 = opticsView.refN1,
            refN2 = opticsView.refN2,
            refIncidenceDeg = opticsView.refIncidenceDeg,
            refSourceKind = opticsView.refSourceKind,
            refSourceHeight = opticsView.refSourceHeight,
            refDepth = opticsView.refDepth,
            prismApexDeg = opticsView.prismApexDeg,
            prismIor = opticsView.prismIor,
            prismIncidenceDeg = opticsView.prismIncidenceDeg,
            prismDisperse = opticsView.prismDisperse,
            solverType = opticsView.solverType,
            solverFocalCm = opticsView.solverFocalCm,
            solverObjDistCm = opticsView.solverObjDistCm,
            solverObjHeightCm = opticsView.solverObjHeightCm
        )
    }
}
