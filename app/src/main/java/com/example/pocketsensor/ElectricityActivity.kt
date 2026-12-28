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

    private var currentCalcMode = 0 // 0=Ohm, 1=Wire, 2=Comb, 3=Source
    private var isLandscape = false

    private val accentViolet = Color.parseColor("#8B5CF6")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_electricity)

        findViewById<MaterialButton>(R.id.btnElecBack).setOnClickListener { finish() }
        val btnRotate = findViewById<MaterialButton>(R.id.btnElecRotate)
        btnRotate.setOnClickListener {
            isLandscape = !isLandscape
            requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            btnRotate.text = if (isLandscape) "Xoay dọc" else "Xoay ngang"
        }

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

        setupCircuitTab()
        setupCalcTab()
        setupMagnetTab()

        switchTab(0)
        LangManager.init(this)
        LangManager.applyToView(findViewById(android.R.id.content))
    }

    private fun switchTab(idx: Int) {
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

    // --- Shared LaTeX-style metric grid renderer (with safe subscript padding) ---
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
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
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
            val labels = arrayOf(
                "Nguồn điện (E, r)",
                "Dây dẫn",
                "Điện trở (R)",
                "Biến trở",
                "Bóng đèn (Uđm, Pđm)",
                "Khóa K (Công tắc)",
                "Ampe kế (A)",
                "Vôn kế (V)"
            )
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
                .setTitle("Thêm linh kiện vào mạch")
                .setItems(labels) { _, which ->
                    circuitBoard.addComponent(types[which])
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        findViewById<MaterialButton>(R.id.btnRotateComp).setOnClickListener {
            circuitBoard.rotateSelected()
        }

        findViewById<MaterialButton>(R.id.btnDeleteComp).setOnClickListener {
            if (!circuitBoard.deleteSelected()) {
                Toast.makeText(this, "Chưa chọn linh kiện nào", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnResetCircuit).setOnClickListener {
            circuitBoard.loadDefaultCircuit()
        }

        buildCompEditor(circuitBoard.getSelected())
        circuitBoard.solveAndNotify()
    }

    private fun compTypeName(t: CircuitBoardView.CompType): String = when (t) {
        CircuitBoardView.CompType.BATTERY -> "Nguồn điện (E, r)"
        CircuitBoardView.CompType.WIRE -> "Dây dẫn"
        CircuitBoardView.CompType.RESISTOR -> "Điện trở (R)"
        CircuitBoardView.CompType.RHEOSTAT -> "Biến trở"
        CircuitBoardView.CompType.BULB -> "Bóng đèn"
        CircuitBoardView.CompType.SWITCH -> "Khóa K"
        CircuitBoardView.CompType.AMMETER -> "Ampe kế (A)"
        CircuitBoardView.CompType.VOLTMETER -> "Vôn kế (V)"
    }

    private fun buildCompEditor(comp: CircuitBoardView.CircuitComp?) {
        selectedParams.removeAllViews()
        if (comp == null) {
            tvSelectedTitle.text = "Chưa chọn linh kiện"
            return
        }
        tvSelectedTitle.text = "Đang chọn: ${compTypeName(comp.type)}"

        when (comp.type) {
            CircuitBoardView.CompType.BATTERY -> {
                addParamRow("Suất điện động E", "%.1f V".format(comp.voltageV), comp.voltageV) { v ->
                    comp.voltageV = v.coerceIn(0.5f, 240f)
                    circuitBoard.solveAndNotify()
                    circuitBoard.invalidate()
                    buildCompEditor(comp)
                }
                addParamRow("Điện trở trong r", "%.2f Ω".format(comp.internalR), comp.internalR) { v ->
                    comp.internalR = v.coerceIn(0.05f, 100f)
                    circuitBoard.solveAndNotify()
                    circuitBoard.invalidate()
                    buildCompEditor(comp)
                }
            }
            CircuitBoardView.CompType.RESISTOR, CircuitBoardView.CompType.RHEOSTAT -> {
                addParamRow("Điện trở R", "%.1f Ω".format(comp.resistance), comp.resistance) { v ->
                    comp.resistance = v.coerceIn(0.1f, 10000f)
                    circuitBoard.solveAndNotify()
                    circuitBoard.invalidate()
                    buildCompEditor(comp)
                }
            }
            CircuitBoardView.CompType.BULB -> {
                addParamRow("Hiệu điện thế Uđm", "%.1f V".format(comp.ratedU), comp.ratedU) { v ->
                    comp.ratedU = v.coerceIn(1f, 240f)
                    circuitBoard.solveAndNotify()
                    circuitBoard.invalidate()
                    buildCompEditor(comp)
                }
                addParamRow("Công suất Pđm", "%.1f W".format(comp.ratedP), comp.ratedP) { v ->
                    comp.ratedP = v.coerceIn(0.1f, 500f)
                    circuitBoard.solveAndNotify()
                    circuitBoard.invalidate()
                    buildCompEditor(comp)
                }
            }
            CircuitBoardView.CompType.SWITCH -> {
                val btn = MaterialButton(this).apply {
                    text = if (comp.switchClosed) "Khóa K: ĐANG ĐÓNG (chạm để mở)" else "Khóa K: ĐANG MỞ (chạm để đóng)"
                    isAllCaps = false
                    backgroundTintList = ColorStateList.valueOf(
                        Color.parseColor(if (comp.switchClosed) "#10B981" else "#EF4444")
                    )
                    setTextColor(Color.WHITE)
                    cornerRadius = (10 * resources.displayMetrics.density).toInt()
                    setOnClickListener {
                        comp.switchClosed = !comp.switchClosed
                        circuitBoard.solveAndNotify()
                        circuitBoard.invalidate()
                        buildCompEditor(comp)
                    }
                }
                selectedParams.addView(btn)
            }
            else -> {
                val tv = TextView(this).apply {
                    text = "Linh kiện lý tưởng — đo I = %.2f A, U = %.2f V".format(abs(comp.liveI), abs(comp.liveU))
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
            setTextColor(Color.parseColor("#C4B5FD"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setPadding((12 * dp).toInt(), (6 * dp).toInt(), (12 * dp).toInt(), (6 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * dp
                setColor(Color.parseColor("#2E1065"))
                setStroke((1 * dp).toInt(), Color.parseColor("#8B5CF6"))
            }
            setOnClickListener {
                val input = EditText(this@ElectricityActivity).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    setText(if (currentVal == currentVal.toInt().toFloat()) currentVal.toInt().toString() else currentVal.toString())
                    selectAll()
                }
                AlertDialog.Builder(this@ElectricityActivity)
                    .setTitle(label)
                    .setView(input)
                    .setPositiveButton("Áp dụng") { _, _ ->
                        input.text.toString().replace(',', '.').toFloatOrNull()?.let(onCommit)
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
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
                    tvTitle.text = "Định luật Ohm & Công suất"
                    lbl1.text = "U (V)"; et1.setText("12")
                    lbl2.text = "R (Ω)"; et2.setText("6")
                    lbl3.text = "t (s)"; et3.setText("60")
                }
                1 -> {
                    tvTitle.text = "Điện trở dây dẫn (R = ρl/S)"
                    lbl1.text = "ρ (×10⁻⁸ Ωm)"; et1.setText("1.7")
                    lbl2.text = "l (m)"; et2.setText("10")
                    lbl3.text = "S (mm²)"; et3.setText("0.5")
                }
                2 -> {
                    tvTitle.text = "Ghép nối tiếp & song song"
                    lbl1.text = "R₁ (Ω)"; et1.setText("10")
                    lbl2.text = "R₂ (Ω)"; et2.setText("15")
                }
                3 -> {
                    tvTitle.text = "Mạch kín toàn phần (E, r, Rₙ)"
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
                        Toast.makeText(this, "R phải > 0", Toast.LENGTH_SHORT).show()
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
                        "Điện năng tiêu thụ: %.4f Wh".format(a / 3600.0),
                        "#10B981"
                    )
                }
                1 -> {
                    if (v3 <= 0) {
                        Toast.makeText(this, "S phải > 0", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val rho = v1 * 1e-8
                    val sM2 = v3 * 1e-6
                    val r = rho * v2 / sM2
                    renderMetrics(
                        r1, r2, tvStatus,
                        listOf(
                            Triple("<i>R = ρl/S</i>", "%.3f Ω".format(r), "#8B5CF6"),
                            Triple("<i>ρ</i>", "%.2f×10⁻⁸".format(v1), "#06B6D4"),
                            Triple("<i>l / S</i>", "%.1f m/mm²".format(v2 / v3), "#F59E0B")
                        ),
                        "Dây dài %.1f m, tiết diện %.2f mm²".format(v2, v3),
                        "#06B6D4"
                    )
                }
                2 -> {
                    if (v1 <= 0 || v2 <= 0) {
                        Toast.makeText(this, "R₁, R₂ phải > 0", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val rNt = v1 + v2
                    val rSs = (v1 * v2) / (v1 + v2)
                    renderMetrics(
                        r1, r2, tvStatus,
                        listOf(
                            Triple("<i>R</i><sub><small>nt</small></sub>", "%.2f Ω".format(rNt), "#06B6D4"),
                            Triple("<i>R</i><sub><small>ss</small></sub>", "%.2f Ω".format(rSs), "#10B981")
                        ),
                        "Ghép nối tiếp tăng R • Ghép song song giảm R",
                        "#10B981"
                    )
                }
                3 -> {
                    val rTot = v2 + v3
                    if (rTot <= 0) {
                        Toast.makeText(this, "r + Rₙ phải > 0", Toast.LENGTH_SHORT).show()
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
                            Triple("<i>U</i><sub><small>N</small></sub>", "%.2f V".format(uN), "#8B5CF6"),
                            Triple("<i>P</i><sub><small>N</small></sub>", "%.2f W".format(pN), "#F59E0B"),
                            Triple("<i>H</i>", "%.1f%%".format(eff), "#10B981")
                        ),
                        "Định luật Ohm toàn mạch: I = E / (Rₙ + r)",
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

    // --- TAB 3: TỪ TRƯỜNG ---
    private fun setupMagnetTab() {
        val btnDipole = findViewById<MaterialButton>(R.id.btnMagDipole)
        val btnSolenoid = findViewById<MaterialButton>(R.id.btnMagSolenoid)
        val btnInduction = findViewById<MaterialButton>(R.id.btnMagInduction)
        val boxSolenoid = findViewById<LinearLayout>(R.id.boxSolenoidControls)
        val boxInduction = findViewById<LinearLayout>(R.id.boxInductionControls)

        val r1 = findViewById<LinearLayout>(R.id.magMetricsRow1)
        val r2 = findViewById<LinearLayout>(R.id.magMetricsRow2)
        val tvStatus = findViewById<TextView>(R.id.tvMagStatus)

        magnetView.onMetricsUpdated = { metrics, status, colorHex ->
            renderMetrics(
                r1, r2, tvStatus,
                metrics.map { Triple(it.labelHtml, it.value, it.accentHex) },
                status, colorHex
            )
        }

        fun setMagMode(idx: Int) {
            val secondaryBg = ContextCompat.getColor(this, R.color.btn_secondary)
            val primaryText = ContextCompat.getColor(this, R.color.text_primary)
            listOf(btnDipole, btnSolenoid, btnInduction).forEachIndexed { i, b ->
                val active = i == idx
                b.backgroundTintList = ColorStateList.valueOf(if (active) accentViolet else secondaryBg)
                b.setTextColor(if (active) Color.WHITE else primaryText)
            }
            boxSolenoid.visibility = if (idx == 1) View.VISIBLE else View.GONE
            boxInduction.visibility = if (idx == 2) View.VISIBLE else View.GONE
            magnetView.mode = when (idx) {
                1 -> MagnetFieldView.Mode.SOLENOID
                2 -> MagnetFieldView.Mode.INDUCTION
                else -> MagnetFieldView.Mode.MAGNET
            }
        }

        btnDipole.setOnClickListener { setMagMode(0) }
        btnSolenoid.setOnClickListener { setMagMode(1) }
        btnInduction.setOnClickListener { setMagMode(2) }

        val tvSolI = findViewById<TextView>(R.id.tvSolenoidI)
        findViewById<SeekBar>(R.id.seekSolenoidI).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val iVal = (p - 50) * 0.1f
                magnetView.solenoidCurrent = iVal
                tvSolI.text = "Cường độ dòng điện I: %.1f A".format(iVal)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val tvSolN = findViewById<TextView>(R.id.tvSolenoidN)
        findViewById<SeekBar>(R.id.seekSolenoidN).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val nVal = 100 + p * 100
                magnetView.solenoidTurns = nVal
                tvSolN.text = "Mật độ vòng dây n: $nVal vòng/m"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        findViewById<MaterialButton>(R.id.btnFlipIndMagnet).setOnClickListener {
            magnetView.flipInductionMagnet()
        }

        setMagMode(0)
    }
}
