package com.example.pocketsensor

import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Html
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlin.math.abs

class ElectricityActivity : AppCompatActivity() {

    private lateinit var circuitBoard: CircuitBoardView
    private lateinit var magnetView: MagnetFieldView

    private lateinit var tabCircuit: MaterialButton
    private lateinit var tabCalc: MaterialButton
    private lateinit var tabMagnet: MaterialButton

    private lateinit var panelCircuit: LinearLayout
    private lateinit var panelCalc: LinearLayout
    private lateinit var panelMagnet: LinearLayout

    private lateinit var tvSelectedTitle: TextView
    private lateinit var selectedParams: LinearLayout

    private var currentCalcMode = 0
    private var currentMainTab = 0 // 0=Ohm, 1=Wire, 2=Comb, 3=Source
    private val accentViolet = Color.parseColor("#10B981")

    private fun en() = LangManager.isEnglish

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)
        setContentView(R.layout.activity_electricity)

        findViewById<View>(R.id.btnSubSettings)?.setOnClickListener { SettingsSheetHelper.show(this) }
        findViewById<MaterialButton>(R.id.btnElecBack).setOnClickListener { finish() }

                tabCircuit = findViewById(R.id.tabElecCircuit)
        tabCalc = findViewById(R.id.tabElecCalc)
        tabMagnet = findViewById(R.id.tabElecMagnet)

        panelCircuit = findViewById(R.id.panelElecCircuit)
        panelCalc = findViewById(R.id.panelElecCalc)
        panelMagnet = findViewById(R.id.panelElecMagnet)

        circuitBoard = findViewById(R.id.circuitBoardView)
        magnetView = findViewById(R.id.magnetFieldView)
        tvSelectedTitle = findViewById(R.id.tvSelectedCompTitle)
        selectedParams = findViewById(R.id.selectedCompParams)

        tabCircuit.setOnClickListener { switchTab(0) }
        tabCalc.setOnClickListener { switchTab(1) }
        tabMagnet.setOnClickListener { switchTab(2) }

        LangManager.applyToView(findViewById(android.R.id.content))

        setupCircuitTab()
        setupCalcTab()
        setupMagnetTab()
        val snap = PhysicsStateCache.electricity
        if (snap != null) {
            circuitBoard.components.clear()
            circuitBoard.components.addAll(snap.circuitComps.map { it.copy() })
            circuitBoard.solveAndNotify()
            circuitBoard.invalidate()
            magnetView.elements.clear()
            magnetView.elements.addAll(snap.magnetElems.map { it.copy() })
            magnetView.notifyMetrics()
            magnetView.invalidate()
            currentCalcMode = snap.calcMode
            switchTab(snap.tabIdx)
        } else {
            switchTab(0)
        }
    }

    private fun switchTab(idx: Int) {
        currentMainTab = idx
        panelCircuit.visibility = if (idx == 0) View.VISIBLE else View.GONE
        panelCalc.visibility = if (idx == 1) View.VISIBLE else View.GONE
        panelMagnet.visibility = if (idx == 2) View.VISIBLE else View.GONE

        val secondaryBg = ContextCompat.getColor(this, R.color.btn_secondary)
        val primaryText = ContextCompat.getColor(this, R.color.text_primary)
        listOf(tabCircuit, tabCalc, tabMagnet).forEachIndexed { i, btn ->
            val active = i == idx
            btn.backgroundTintList = ColorStateList.valueOf(if (active) accentViolet else secondaryBg)
            btn.setTextColor(if (active) Color.WHITE else primaryText)
        }

        if (idx == 0) circuitBoard.solveAndNotify()
        if (idx == 2) magnetView.notifyMetrics()
    }

    private fun renderMetrics(
        row1: LinearLayout,
        row2: LinearLayout,
        tvStatus: TextView,
        items: List<Triple<String, String, String>>,
        statusText: String,
        statusHex: String
    ) {
        row1.removeAllViews()
        row2.removeAllViews()
        val dp = resources.displayMetrics.density
        val surface = ContextCompat.getColor(this, R.color.surface_inner)
        val strokeCol = ContextCompat.getColor(this, R.color.card_stroke)
        val valueCol = ContextCompat.getColor(this, R.color.text_primary)

        val split = if (items.size <= 3) items.size else (items.size + 1) / 2
        val firstRow = items.take(split)
        val secondRow = items.drop(split)

        fun fillRow(target: LinearLayout, list: List<Triple<String, String, String>>) {
            if (list.isEmpty()) {
                target.visibility = View.GONE
                return
            }
            target.visibility = View.VISIBLE
            list.forEachIndexed { idx, (labelHtml, value, hex) ->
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
                    text = Html.fromHtml(labelHtml, Html.FROM_HTML_MODE_COMPACT)
                    setTextColor(Color.parseColor(hex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.SERIF
                    gravity = Gravity.CENTER
                    maxLines = 2
                    includeFontPadding = true
                    setPadding(0, 0, 0, (3 * dp).toInt())
                }

                val v = TextView(this).apply {
                    text = value
                    setTextColor(valueCol)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    maxLines = 1
                }

                tile.addView(lbl)
                tile.addView(v)
                target.addView(tile)
            }
        }

        fillRow(row1, firstRow)
        fillRow(row2, secondRow)
        tvStatus.text = statusText
        tvStatus.setTextColor(Color.parseColor(statusHex))
    }

    // --- TAB 1: MẠCH ĐIỆN ---
    private fun setupCircuitTab() {
        val r1 = findViewById<LinearLayout>(R.id.circuitMetricsRow1)
        val r2 = findViewById<LinearLayout>(R.id.circuitMetricsRow2)
        val tvStatus = findViewById<TextView>(R.id.tvCircuitStatus)

        circuitBoard.onMetricsUpdated = { metrics, status, colorHex ->
            renderMetrics(
                r1, r2, tvStatus,
                metrics.map { Triple(it.labelHtml, it.value, it.accentHex) },
                status, colorHex
            )
        }

        circuitBoard.onSelectionChanged = { comp ->
            buildCompEditor(comp)
        }

        findViewById<MaterialButton>(R.id.btnAddComp).setOnClickListener {
            val labels = if (en()) {
                arrayOf(
                    "Power Source (E, r)",
                    "Wire",
                    "Resistor (R)",
                    "Rheostat",
                    "Bulb (U, P rated)",
                    "Switch K",
                    "Ammeter (A)",
                    "Voltmeter (V)"
                )
            } else {
                arrayOf(
                    "Nguồn điện (E, r)",
                    "Dây dẫn",
                    "Điện trở (R)",
                    "Biến trở",
                    "Bóng đèn (Uđm, Pđm)",
                    "Khóa K (Công tắc)",
                    "Ampe kế (A)",
                    "Vôn kế (V)"
                )
            }
            val types = arrayOf(
                CircuitBoardView.CompType.BATTERY,
                CircuitBoardView.CompType.WIRE,
                CircuitBoardView.CompType.RESISTOR,
                CircuitBoardView.CompType.RHEOSTAT,
                CircuitBoardView.CompType.BULB,
                CircuitBoardView.CompType.SWITCH,
                CircuitBoardView.CompType.AMMETER,
                CircuitBoardView.CompType.VOLTMETER
            )
            AlertDialog.Builder(this)
                .setTitle(if (en()) "Add Circuit Part" else "Thêm linh kiện vào mạch")
                .setItems(labels) { _, which ->
                    circuitBoard.addComponent(types[which])
                }
                .setNegativeButton(if (en()) "Cancel" else "Hủy", null)
                .show()
        }

        findViewById<MaterialButton>(R.id.btnRotateComp).setOnClickListener {
            circuitBoard.rotateSelected()
        }

        findViewById<MaterialButton>(R.id.btnDeleteComp).setOnClickListener {
            if (!circuitBoard.deleteSelected()) {
                Toast.makeText(
                    this,
                    if (en()) "No part selected" else "Chưa chọn linh kiện nào",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnResetCircuit).setOnClickListener {
            circuitBoard.loadDefaultCircuit()
        }

        buildCompEditor(circuitBoard.getSelected())
        circuitBoard.solveAndNotify()
    }

    private fun compTypeName(t: CircuitBoardView.CompType): String = if (en()) {
        when (t) {
            CircuitBoardView.CompType.BATTERY -> "Power Source (E, r)"
            CircuitBoardView.CompType.WIRE -> "Wire"
            CircuitBoardView.CompType.RESISTOR -> "Resistor (R)"
            CircuitBoardView.CompType.RHEOSTAT -> "Rheostat"
            CircuitBoardView.CompType.BULB -> "Bulb"
            CircuitBoardView.CompType.SWITCH -> "Switch K"
            CircuitBoardView.CompType.AMMETER -> "Ammeter (A)"
            CircuitBoardView.CompType.VOLTMETER -> "Voltmeter (V)"
        }
    } else {
        when (t) {
            CircuitBoardView.CompType.BATTERY -> "Nguồn điện (E, r)"
            CircuitBoardView.CompType.WIRE -> "Dây dẫn"
            CircuitBoardView.CompType.RESISTOR -> "Điện trở (R)"
            CircuitBoardView.CompType.RHEOSTAT -> "Biến trở"
            CircuitBoardView.CompType.BULB -> "Bóng đèn"
            CircuitBoardView.CompType.SWITCH -> "Khóa K"
            CircuitBoardView.CompType.AMMETER -> "Ampe kế (A)"
            CircuitBoardView.CompType.VOLTMETER -> "Vôn kế (V)"
        }
    }

    private fun buildCompEditor(comp: CircuitBoardView.CircuitComp?) {
        selectedParams.removeAllViews()
        if (comp == null) {
            tvSelectedTitle.text = if (en()) "No part selected" else "Chưa chọn linh kiện"
            return
        }
        val tag = circuitBoard.getDisplayTag(comp); val suffix = if (tag.isNotEmpty()) " ($tag)" else ""; tvSelectedTitle.text = (if (en()) "Selected: " else "Đang chọn: ") + compTypeName(comp.type) + suffix

        when (comp.type) {
            CircuitBoardView.CompType.BATTERY -> {
                addParamRow(if (en()) "EMF (E)" else "Suất điện động E", "%.1f V".format(comp.voltageV), comp.voltageV) { v ->
                    comp.voltageV = v.coerceIn(0.5f, 240f)
                    circuitBoard.solveAndNotify(); circuitBoard.invalidate(); buildCompEditor(comp)
                }
                addParamRow(if (en()) "Internal R (r)" else "Điện trở trong r", "%.2f Ω".format(comp.internalR), comp.internalR) { v ->
                    comp.internalR = v.coerceIn(0.05f, 100f)
                    circuitBoard.solveAndNotify(); circuitBoard.invalidate(); buildCompEditor(comp)
                }
            }
            CircuitBoardView.CompType.RESISTOR, CircuitBoardView.CompType.RHEOSTAT -> {
                addParamRow(if (en()) "Resistance R" else "Điện trở R", "%.1f Ω".format(comp.resistance), comp.resistance) { v ->
                    comp.resistance = v.coerceIn(0.1f, 10000f)
                    circuitBoard.solveAndNotify(); circuitBoard.invalidate(); buildCompEditor(comp)
                }
            }
            CircuitBoardView.CompType.BULB -> {
                addParamRow(if (en()) "Rated voltage U" else "Hiệu điện thế Uđm", "%.1f V".format(comp.ratedU), comp.ratedU) { v ->
                    comp.ratedU = v.coerceIn(1f, 240f)
                    circuitBoard.solveAndNotify(); circuitBoard.invalidate(); buildCompEditor(comp)
                }
                addParamRow(if (en()) "Rated power P" else "Công suất Pđm", "%.1f W".format(comp.ratedP), comp.ratedP) { v ->
                    comp.ratedP = v.coerceIn(0.1f, 500f)
                    circuitBoard.solveAndNotify(); circuitBoard.invalidate(); buildCompEditor(comp)
                }
            }
            CircuitBoardView.CompType.SWITCH -> {
                val btn = MaterialButton(this).apply {
                    text = if (comp.switchClosed) {
                        if (en()) "Switch K: CLOSED (tap to open)" else "Khóa K: ĐANG ĐÓNG (chạm để mở)"
                    } else {
                        if (en()) "Switch K: OPEN (tap to close)" else "Khóa K: ĐANG MỞ (chạm để đóng)"
                    }
                    isAllCaps = false
                    backgroundTintList = ColorStateList.valueOf(
                        Color.parseColor(if (comp.switchClosed) "#10B981" else "#EF4444")
                    )
                    setTextColor(Color.WHITE)
                    cornerRadius = (10 * resources.displayMetrics.density).toInt()
                    setOnClickListener {
                        comp.switchClosed = !comp.switchClosed
                        circuitBoard.solveAndNotify(); circuitBoard.invalidate(); buildCompEditor(comp)
                    }
                }
                selectedParams.addView(btn)
            }
            else -> {
                val tv = TextView(this).apply {
                    text = if (en()) {
                        "Ideal part — live I = %.2f A, U = %.2f V".format(abs(comp.liveI), abs(comp.liveU))
                    } else {
                        "Linh kiện lý tưởng — đo I = %.2f A, U = %.2f V".format(abs(comp.liveI), abs(comp.liveU))
                    }
                    setTextColor(ContextCompat.getColor(this@ElectricityActivity, R.color.text_secondary))
                    textSize = 12f
                }
                selectedParams.addView(tv)
            }
        }
    }

    private fun addParamRow(label: String, displayVal: String, currentVal: Float, onCommit: (Float) -> Unit) {
        val dp = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
        }
        val tv = TextView(this).apply {
            text = label
            setTextColor(ContextCompat.getColor(this@ElectricityActivity, R.color.text_primary))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pill = TextView(this).apply {
            text = "$displayVal ✎"
            setTextColor(Color.parseColor("#6EE7B7"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setPadding((12 * dp).toInt(), (6 * dp).toInt(), (12 * dp).toInt(), (6 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * dp
                setColor(Color.parseColor("#064E3B"))
                setStroke((1 * dp).toInt(), Color.parseColor("#10B981"))
            }
            setOnClickListener {
                ModernInputDialog.showNumber(
                    context = this@ElectricityActivity,
                    title = label,
                    currentValue = currentVal,
                    minVal = 0.05f,
                    maxVal = 10000f,
                    onApply = onCommit
                )
            }
        }
        row.addView(tv)
        row.addView(pill)
        selectedParams.addView(row)
    }

    // --- TAB 2: TÍNH NHANH ---
    private fun setupCalcTab() {
        val btnOhm = findViewById<MaterialButton>(R.id.btnCalcOhm)
        val btnWire = findViewById<MaterialButton>(R.id.btnCalcWire)
        val btnComb = findViewById<MaterialButton>(R.id.btnCalcComb)
        val btnSource = findViewById<MaterialButton>(R.id.btnCalcSource)
        val presets = findViewById<LinearLayout>(R.id.calcWirePresets)

        val tvTitle = findViewById<TextView>(R.id.tvCalcFormulaTitle)
        val lbl1 = findViewById<TextView>(R.id.lblCalcIn1)
        val lbl2 = findViewById<TextView>(R.id.lblCalcIn2)
        val lbl3 = findViewById<TextView>(R.id.lblCalcIn3)
        val et1 = findViewById<EditText>(R.id.etCalcIn1)
        val et2 = findViewById<EditText>(R.id.etCalcIn2)
        val et3 = findViewById<EditText>(R.id.etCalcIn3)
        val box3 = findViewById<LinearLayout>(R.id.boxCalcIn3)

        val r1 = findViewById<LinearLayout>(R.id.calcMetricsRow1)
        val r2 = findViewById<LinearLayout>(R.id.calcMetricsRow2)
        val tvStatus = findViewById<TextView>(R.id.tvCalcStatus)

        fun setCalcMode(m: Int) {
            currentCalcMode = m
            val secondaryBg = ContextCompat.getColor(this, R.color.btn_secondary)
            val primaryText = ContextCompat.getColor(this, R.color.text_primary)
            listOf(btnOhm, btnWire, btnComb, btnSource).forEachIndexed { idx, b ->
                val active = idx == m
                b.backgroundTintList = ColorStateList.valueOf(if (active) accentViolet else secondaryBg)
                b.setTextColor(if (active) Color.WHITE else primaryText)
            }
            presets.visibility = if (m == 1) View.VISIBLE else View.GONE
            box3.visibility = if (m == 2) View.GONE else View.VISIBLE

            when (m) {
                0 -> {
                    tvTitle.text = if (en()) "Ohm's Law & Power" else "Định luật Ohm & Công suất"
                    lbl1.text = "U (V)"; et1.setText("12")
                    lbl2.text = "R (Ω)"; et2.setText("6")
                    lbl3.text = "t (s)"; et3.setText("60")
                }
                1 -> {
                    tvTitle.text = if (en()) "Wire Resistance (R = ρl/S)" else "Điện trở dây dẫn (R = ρl/S)"
                    lbl1.text = "ρ (×10⁻⁸ Ωm)"; et1.setText("1.7")
                    lbl2.text = "l (m)"; et2.setText("10")
                    lbl3.text = "S (mm²)"; et3.setText("0.5")
                }
                2 -> {
                    tvTitle.text = if (en()) "Series & Parallel" else "Ghép nối tiếp & song song"
                    lbl1.text = "R₁ (Ω)"; et1.setText("10")
                    lbl2.text = "R₂ (Ω)"; et2.setText("15")
                }
                3 -> {
                    tvTitle.text = if (en()) "Closed Circuit (E, r, Rₙ)" else "Mạch kín toàn phần (E, r, Rₙ)"
                    lbl1.text = "E (V)"; et1.setText("12")
                    lbl2.text = "r (Ω)"; et2.setText("1")
                    lbl3.text = "Rₙ (Ω)"; et3.setText("5")
                }
            }
        }

        fun solveCalc() {
            val v1 = et1.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0
            val v2 = et2.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0
            val v3 = et3.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0

            when (currentCalcMode) {
                0 -> {
                    if (v2 <= 0) {
                        Toast.makeText(this, if (en()) "R must be > 0" else "R phải > 0", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val i = v1 / v2
                    val p = v1 * i
                    val a = p * v3
                    renderMetrics(
                        r1, r2, tvStatus,
                        listOf(
                            Triple("<i>I = U/R</i>", "%.2f A".format(i), "#06B6D4"),
                            Triple("<i>P = UI</i>", "%.2f W".format(p), "#F59E0B"),
                            Triple("<i>A = Q = Pt</i>", "%.1f J".format(a), "#10B981")
                        ),
                        (if (en()) "Energy used: %.4f Wh" else "Điện năng tiêu thụ: %.4f Wh").format(a / 3600.0),
                        "#10B981"
                    )
                }
                1 -> {
                    if (v3 <= 0) {
                        Toast.makeText(this, if (en()) "S must be > 0" else "S phải > 0", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val rho = v1 * 1e-8
                    val sM2 = v3 * 1e-6
                    val r = rho * v2 / sM2
                    renderMetrics(
                        r1, r2, tvStatus,
                        listOf(
                            Triple("<i>R = ρl/S</i>", "%.3f Ω".format(r), "#10B981"),
                            Triple("<i>ρ</i>", "%.2f×10⁻⁸".format(v1), "#06B6D4"),
                            Triple("<i>l / S</i>", "%.1f m/mm²".format(v2 / v3), "#F59E0B")
                        ),
                        (if (en()) "Length %.1f m, area %.2f mm²" else "Dây dài %.1f m, tiết diện %.2f mm²").format(v2, v3),
                        "#06B6D4"
                    )
                }
                2 -> {
                    if (v1 <= 0 || v2 <= 0) {
                        Toast.makeText(this, if (en()) "R₁, R₂ must be > 0" else "R₁, R₂ phải > 0", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val rNt = v1 + v2
                    val rSs = (v1 * v2) / (v1 + v2)
                    renderMetrics(
                        r1, r2, tvStatus,
                        listOf(
                            Triple(if (en()) "<i>R</i><sub><small>s</small></sub>" else "<i>R</i><sub><small>nt</small></sub>", "%.2f Ω".format(rNt), "#06B6D4"),
                            Triple(if (en()) "<i>R</i><sub><small>p</small></sub>" else "<i>R</i><sub><small>ss</small></sub>", "%.2f Ω".format(rSs), "#10B981")
                        ),
                        if (en()) "Series raises R • Parallel lowers R" else "Ghép nối tiếp tăng R • Ghép song song giảm R",
                        "#10B981"
                    )
                }
                3 -> {
                    val rTot = v2 + v3
                    if (rTot <= 0) {
                        Toast.makeText(this, if (en()) "r + Rₙ must be > 0" else "r + Rₙ phải > 0", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val i = v1 / rTot
                    val uN = i * v3
                    val pN = uN * i
                    val eff = if (v1 > 0) (uN / v1) * 100.0 else 0.0
                    renderMetrics(
                        r1, r2, tvStatus,
                        listOf(
                            Triple("<i>I</i>", "%.2f A".format(i), "#06B6D4"),
                            Triple("<i>U</i><sub><small>N</small></sub>", "%.2f V".format(uN), "#10B981"),
                            Triple("<i>P</i><sub><small>N</small></sub>", "%.2f W".format(pN), "#F59E0B"),
                            Triple(if (en()) "<i>η</i>" else "<i>H</i>", "%.1f%%".format(eff), "#10B981")
                        ),
                        if (en()) "Closed-circuit Ohm's law: I = E / (Rₙ + r)" else "Định luật Ohm toàn mạch: I = E / (Rₙ + r)",
                        "#10B981"
                    )
                }
            }
        }

        btnOhm.setOnClickListener { setCalcMode(0); solveCalc() }
        btnWire.setOnClickListener { setCalcMode(1); solveCalc() }
        btnComb.setOnClickListener { setCalcMode(2); solveCalc() }
        btnSource.setOnClickListener { setCalcMode(3); solveCalc() }
        findViewById<MaterialButton>(R.id.btnCalcSolve).setOnClickListener { solveCalc() }

        findViewById<MaterialButton>(R.id.btnMatCu).setOnClickListener { et1.setText("1.7"); solveCalc() }
        findViewById<MaterialButton>(R.id.btnMatAl).setOnClickListener { et1.setText("2.8"); solveCalc() }
        findViewById<MaterialButton>(R.id.btnMatNi).setOnClickListener { et1.setText("110"); solveCalc() }
        findViewById<MaterialButton>(R.id.btnMatFe).setOnClickListener { et1.setText("10"); solveCalc() }

        setCalcMode(0)
        solveCalc()
    }

    // --- TAB 3: TỪ TRƯỜNG (PLAYGROUND) ---
    private fun setupMagnetTab() {
        val r1 = findViewById<LinearLayout>(R.id.magMetricsRow1)
        val r2 = findViewById<LinearLayout>(R.id.magMetricsRow2)
        val tvStatus = findViewById<TextView>(R.id.tvMagStatus)
        val tvSelTitle = findViewById<TextView>(R.id.tvMagSelTitle)
        val selBox = findViewById<LinearLayout>(R.id.magSelControls)

        magnetView.onMetricsUpdated = { metrics, status, colorHex ->
            renderMetrics(
                r1, r2, tvStatus,
                metrics.map { Triple(it.labelHtml, it.value, it.accentHex) },
                status, colorHex
            )
        }

        fun magElemName(t: MagnetFieldView.ElemType): String = if (en()) {
            when (t) {
                MagnetFieldView.ElemType.BAR_MAGNET -> "Bar Magnet"
                MagnetFieldView.ElemType.COMPASS -> "Compass"
                MagnetFieldView.ElemType.SOLENOID -> "Solenoid"
                MagnetFieldView.ElemType.WIRE -> "Straight Wire"
                MagnetFieldView.ElemType.COIL_G -> "Coil + G"
            }
        } else {
            when (t) {
                MagnetFieldView.ElemType.BAR_MAGNET -> "Nam châm thanh"
                MagnetFieldView.ElemType.COMPASS -> "La bàn"
                MagnetFieldView.ElemType.SOLENOID -> "Ống dây"
                MagnetFieldView.ElemType.WIRE -> "Dây dẫn thẳng"
                MagnetFieldView.ElemType.COIL_G -> "Vòng dây gắn G"
            }
        }

        fun buildMagEditor(el: MagnetFieldView.MagElem?) {
            selBox.removeAllViews()
            if (el == null) {
                tvSelTitle.text = if (en()) "No part selected" else "Chưa chọn dụng cụ"
                return
            }
            tvSelTitle.text = (if (en()) "Selected: " else "Đang chọn: ") + "${magElemName(el.type)} (${magnetView.getTag(el)})"
            val dp = resources.displayMetrics.density

            if (el.type == MagnetFieldView.ElemType.COMPASS || el.type == MagnetFieldView.ElemType.COIL_G) {
                val tv = TextView(this).apply {
                    text = if (en()) "Compass auto-aligns to total B⃗ field." else "Kim la bàn tự quay theo tổng vector từ trường B⃗."
                    setTextColor(ContextCompat.getColor(this@ElectricityActivity, R.color.text_secondary))
                    textSize = 12f
                }
                selBox.addView(tv)
                return
            }

            // Flip / Direction button
            val dirText = when (el.type) {
                MagnetFieldView.ElemType.BAR_MAGNET -> if (en()) "Flip Poles (N ↔ S)" else "Đảo cực nam châm (N ↔ S)"
                MagnetFieldView.ElemType.SOLENOID -> if (el.dir >= 0) {
                    if (en()) "Current: ↓ (N right)" else "Chiều dòng: ↓ (cực N phải)"
                } else {
                    if (en()) "Current: ↑ (N left)" else "Chiều dòng: ↑ (cực N trái)"
                }
                MagnetFieldView.ElemType.WIRE -> if (el.dir >= 0) {
                    if (en()) "Current: ⊙ Out of screen — Tap to flip ⊗" else "Dòng điện: ⊙ Hướng ra — Chạm đổi ⊗"
                } else {
                    if (en()) "Current: ⊗ Into screen — Tap to flip ⊙" else "Dòng điện: ⊗ Hướng vào — Chạm đổi ⊙"
                }
                else -> ""
            }
            val btnFlip = MaterialButton(this).apply {
                text = dirText
                isAllCaps = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                textSize = 12f
                cornerRadius = (10 * dp).toInt()
                backgroundTintList = ColorStateList.valueOf(accentViolet)
                setTextColor(Color.WHITE)
                setOnClickListener {
                    el.dir = -el.dir
                    magnetView.notifyMetrics()
                    magnetView.invalidate()
                    buildMagEditor(el)
                }
            }
            selBox.addView(btnFlip)

            // Strength / Current seekbar
            val lblStr = TextView(this).apply {
                val unit = if (el.type == MagnetFieldView.ElemType.BAR_MAGNET) "mT" else "A"
                text = (if (el.type == MagnetFieldView.ElemType.BAR_MAGNET) {
                    if (en()) "Magnet strength: %.1f $unit" else "Độ mạnh nam châm: %.1f $unit"
                } else {
                    if (en()) "Current I: %.1f $unit" else "Cường độ dòng I: %.1f $unit"
                }).format(el.strength)
                setTextColor(ContextCompat.getColor(this@ElectricityActivity, R.color.text_primary))
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, (10 * dp).toInt(), 0, (2 * dp).toInt())
            }
            selBox.addView(lblStr)
            selBox.addView(SeekBar(this).apply {
                max = 50
                progress = (el.strength * 10f).toInt().coerceIn(0, 50)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        el.strength = (p * 0.1f).coerceAtLeast(0.2f)
                        val unit = if (el.type == MagnetFieldView.ElemType.BAR_MAGNET) "mT" else "A"
                        lblStr.text = (if (el.type == MagnetFieldView.ElemType.BAR_MAGNET) {
                            if (en()) "Magnet strength: %.1f $unit" else "Độ mạnh nam châm: %.1f $unit"
                        } else {
                            if (en()) "Current I: %.1f $unit" else "Cường độ dòng I: %.1f $unit"
                        }).format(el.strength)
                        magnetView.notifyMetrics()
                        magnetView.invalidate()
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })

            // Angle seekbar for magnet/solenoid
            if (el.type == MagnetFieldView.ElemType.BAR_MAGNET || el.type == MagnetFieldView.ElemType.SOLENOID) {
                val lblAng = TextView(this).apply {
                    text = (if (en()) "Angle: %.0f°" else "Góc xoay: %.0f°").format(el.angleDeg)
                    setTextColor(ContextCompat.getColor(this@ElectricityActivity, R.color.text_primary))
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setPadding(0, (8 * dp).toInt(), 0, (2 * dp).toInt())
                }
                selBox.addView(lblAng)
                selBox.addView(SeekBar(this).apply {
                    max = 360
                    progress = (el.angleDeg.toInt() + 180).coerceIn(0, 360)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            el.angleDeg = (p - 180).toFloat()
                            lblAng.text = (if (en()) "Angle: %.0f°" else "Góc xoay: %.0f°").format(el.angleDeg)
                            magnetView.notifyMetrics()
                            magnetView.invalidate()
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                })
            }
        }

        magnetView.onSelectionChanged = { el -> buildMagEditor(el) }

        findViewById<MaterialButton>(R.id.btnMagAdd).setOnClickListener {
            val labels = if (en()) {
                arrayOf("Bar Magnet", "Compass", "Solenoid (Coil)", "Straight Wire (I ⊙/⊗)", "Coil with Galvanometer (G)")
            } else {
                arrayOf("Nam châm thanh", "La bàn", "Ống dây (Cuộn dây)", "Dây dẫn thẳng (I ⊙/⊗)", "Vòng dây gắn G (Cảm ứng)")
            }
            val types = arrayOf(
                MagnetFieldView.ElemType.BAR_MAGNET,
                MagnetFieldView.ElemType.COMPASS,
                MagnetFieldView.ElemType.SOLENOID,
                MagnetFieldView.ElemType.WIRE,
                MagnetFieldView.ElemType.COIL_G
            )
            AlertDialog.Builder(this)
                .setTitle(if (en()) "Add Magnetic Tool" else "Thêm dụng cụ từ trường")
                .setItems(labels) { _, which ->
                    magnetView.addElement(types[which])
                }
                .setNegativeButton(if (en()) "Cancel" else "Hủy", null)
                .show()
        }

        findViewById<MaterialButton>(R.id.btnMagDelete).setOnClickListener {
            if (!magnetView.deleteSelected()) {
                Toast.makeText(
                    this,
                    if (en()) "No part selected" else "Chưa chọn dụng cụ nào",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnMagReset).setOnClickListener {
            magnetView.loadDefault()
        }

        buildMagEditor(magnetView.getSelected())
        magnetView.notifyMetrics()
    }

    override fun onPause() {
        super.onPause()
        PhysicsStateCache.electricity = PhysicsStateCache.ElectricitySnapshot(
            tabIdx = currentMainTab,
            calcMode = currentCalcMode,
            circuitComps = circuitBoard.components.map { it.copy() },
            magnetElems = magnetView.elements.map { it.copy() }
        )
    }
}
