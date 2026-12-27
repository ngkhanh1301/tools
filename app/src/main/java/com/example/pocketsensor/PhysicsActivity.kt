package com.example.pocketsensor

import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

class PhysicsActivity : AppCompatActivity() {

    private lateinit var opticsView: OpticsPlaygroundView
    private lateinit var tvReadout: TextView
    private lateinit var btnRotate: MaterialButton

    private lateinit var tabButtons: List<MaterialButton>
    private lateinit var panels: List<LinearLayout>

    private lateinit var btnToggleAxis: MaterialButton
    private lateinit var btnToggleGround: MaterialButton
    private lateinit var btnToggleFov: MaterialButton
    private lateinit var btnToggleDisperse: MaterialButton

    private lateinit var tvAngleLabel: TextView
    private lateinit var seekAngle: SeekBar
    private lateinit var tvFocalLabel: TextView
    private lateinit var seekFocal: SeekBar

    private lateinit var etSolF: EditText
    private lateinit var etSolD: EditText
    private lateinit var etSolH: EditText

    private var isLandscape = false
    private var suppressSeek = false

    private val accentViolet = Color.parseColor("#8B5CF6")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)
        setContentView(R.layout.activity_physics)
        LangManager.applyToView(findViewById(android.R.id.content))

        opticsView = findViewById(R.id.opticsView)
        tvReadout = findViewById(R.id.tvOpticsReadout)
        btnRotate = findViewById(R.id.btnPhysRotate)

        findViewById<MaterialButton>(R.id.btnPhysBack).setOnClickListener { finish() }
        btnRotate.setOnClickListener {
            isLandscape = !isLandscape
            requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            btnRotate.text = LangManager.tr(if (isLandscape) "Xoay dọc" else "Xoay ngang")
        }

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

        tabButtons.forEachIndexed { idx, btn ->
            btn.setOnClickListener { selectTab(idx) }
        }

        opticsView.onReadoutUpdated = { msg -> tvReadout.text = msg }
        opticsView.onSelectionChanged = { elem -> syncSelectedSliders(elem) }
        opticsView.onSolverDragged = { d ->
            etSolD.setText("%.1f".format(d))
        }

        setupPlaygroundControls()
        setupRefractionControls()
        setupPrismControls()
        setupSolverControls()

        selectTab(0)
        syncSelectedSliders(opticsView.getSelected())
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
        tabButtons.forEachIndexed { i, btn -> stylePill(btn, i == idx) }
        panels.forEachIndexed { i, p -> p.visibility = if (i == idx) View.VISIBLE else View.GONE }
        opticsView.mode = when (idx) {
            0 -> OpticsPlaygroundView.Mode.PLAYGROUND
            1 -> OpticsPlaygroundView.Mode.REFRACTION
            2 -> OpticsPlaygroundView.Mode.PRISM
            else -> OpticsPlaygroundView.Mode.SOLVER
        }
    }

    private fun setupPlaygroundControls() {
        findViewById<MaterialButton>(R.id.btnAddConvexLens).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.CONVEX_LENS) }
        findViewById<MaterialButton>(R.id.btnAddConcaveLens).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.CONCAVE_LENS) }
        findViewById<MaterialButton>(R.id.btnAddFlatMirror).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.FLAT_MIRROR) }
        findViewById<MaterialButton>(R.id.btnAddConcaveMirror).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.CONCAVE_MIRROR) }
        findViewById<MaterialButton>(R.id.btnAddConvexMirror).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.CONVEX_MIRROR) }
        findViewById<MaterialButton>(R.id.btnAddPrism).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.PRISM) }
        findViewById<MaterialButton>(R.id.btnAddEye).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.EYE) }
        findViewById<MaterialButton>(R.id.btnAddSourcePt).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.SOURCE_POINT) }
        findViewById<MaterialButton>(R.id.btnAddSourceBeam).setOnClickListener { opticsView.addElement(OpticsPlaygroundView.ElemType.SOURCE_BEAM) }

        btnToggleAxis = findViewById(R.id.btnToggleAxis)
        btnToggleGround = findViewById(R.id.btnToggleGround)
        btnToggleFov = findViewById(R.id.btnToggleFov)
        btnToggleDisperse = findViewById(R.id.btnToggleDisperse)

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
        btnToggleDisperse.setOnClickListener {
            opticsView.disperseWhiteLight = !opticsView.disperseWhiteLight
            stylePill(btnToggleDisperse, opticsView.disperseWhiteLight)
        }

        tvAngleLabel = findViewById(R.id.tvOptAngleLabel)
        seekAngle = findViewById(R.id.seekOptAngle)
        tvFocalLabel = findViewById(R.id.tvOptFocalLabel)
        seekFocal = findViewById(R.id.seekOptFocal)

        seekAngle.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (suppressSeek) return
                val deg = (p - 90).toFloat()
                opticsView.getSelected()?.let {
                    it.angleDeg = deg
                    tvAngleLabel.text = if (LangManager.isEnglish) "Angle: ${deg.toInt()}°" else "Góc xoay: ${deg.toInt()}°"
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
                    el.ior = 1.15f + (p / 100f) * 1.15f
                    tvFocalLabel.text = (if (LangManager.isEnglish) "Index n: %.2f" else "Chiết suất n: %.2f").format(el.ior)
                } else {
                    el.focal = 0.08f + (p / 100f) * 0.30f
                    tvFocalLabel.text = (if (LangManager.isEnglish) "Focal f: %.0f%%" else "Tiêu cự f: %.0f%%").format(el.focal * 100f)
                }
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        findViewById<MaterialButton>(R.id.btnOptDelete).setOnClickListener { opticsView.deleteSelected() }
        findViewById<MaterialButton>(R.id.btnOptClear).setOnClickListener { opticsView.clearPlayground() }
        findViewById<MaterialButton>(R.id.btnOptDefault).setOnClickListener { opticsView.loadDefaultPlayground() }
    }

    private fun syncSelectedSliders(el: OpticsPlaygroundView.OpticsElement?) {
        if (!::seekAngle.isInitialized) return
        suppressSeek = true
        if (el != null) {
            seekAngle.progress = (el.angleDeg.toInt() + 90).coerceIn(0, 180)
            tvAngleLabel.text = if (LangManager.isEnglish) "Angle: ${el.angleDeg.toInt()}°" else "Góc xoay: ${el.angleDeg.toInt()}°"
            if (el.type == OpticsPlaygroundView.ElemType.PRISM) {
                seekFocal.progress = (((el.ior - 1.15f) / 1.15f) * 100f).toInt().coerceIn(0, 100)
                tvFocalLabel.text = (if (LangManager.isEnglish) "Index n: %.2f" else "Chiết suất n: %.2f").format(el.ior)
            } else {
                seekFocal.progress = (((el.focal - 0.08f) / 0.30f) * 100f).toInt().coerceIn(0, 100)
                tvFocalLabel.text = (if (LangManager.isEnglish) "Focal f: %.0f%%" else "Tiêu cự f: %.0f%%").format(el.focal * 100f)
            }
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

        val tvAng = findViewById<TextView>(R.id.tvRefAngleLabel)
        findViewById<SeekBar>(R.id.seekRefAngle).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refIncidenceDeg = p.toFloat()
                tvAng.text = if (LangManager.isEnglish) "Incidence i: $p°" else "Góc tới i: $p°"
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvN1 = findViewById<TextView>(R.id.tvRefN1Label)
        findViewById<SeekBar>(R.id.seekRefN1).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refN1 = 1.00f + p / 100f
                tvN1.text = (if (LangManager.isEnglish) "Medium 1 (n₁): %.2f" else "Môi trường 1 (n₁): %.2f").format(opticsView.refN1)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvN2 = findViewById<TextView>(R.id.tvRefN2Label)
        findViewById<SeekBar>(R.id.seekRefN2).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refN2 = 1.00f + p / 100f
                tvN2.text = (if (LangManager.isEnglish) "Medium 2 (n₂): %.2f" else "Môi trường 2 (n₂): %.2f").format(opticsView.refN2)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvDepth = findViewById<TextView>(R.id.tvRefDepthLabel)
        findViewById<SeekBar>(R.id.seekRefDepth).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.refDepth = 2f + p
                tvDepth.text = (if (LangManager.isEnglish) "Depth (h₂): %.1f cm" else "Độ sâu đáy (h₂): %.1f cm").format(opticsView.refDepth)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })
    }

    private fun setupPrismControls() {
        val tvApex = findViewById<TextView>(R.id.tvPrismApexLabel)
        findViewById<SeekBar>(R.id.seekPrismApex).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.prismApexDeg = 20f + p
                tvApex.text = (if (LangManager.isEnglish) "Apex angle A: %.0f°" else "Góc chiết quang A: %.0f°").format(opticsView.prismApexDeg)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvIor = findViewById<TextView>(R.id.tvPrismIorLabel)
        findViewById<SeekBar>(R.id.seekPrismIor).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.prismIor = 1.20f + p / 100f
                tvIor.text = (if (LangManager.isEnglish) "Index n: %.2f" else "Chiết suất n: %.2f").format(opticsView.prismIor)
                opticsView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val tvInc = findViewById<TextView>(R.id.tvPrismIncLabel)
        findViewById<SeekBar>(R.id.seekPrismInc).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                opticsView.prismIncidenceDeg = 10f + p
                tvInc.text = (if (LangManager.isEnglish) "Incidence i₁: %.0f°" else "Góc tới i₁: %.0f°").format(opticsView.prismIncidenceDeg)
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
            val f = etSolF.text.toString().toFloatOrNull()
            val d = etSolD.text.toString().toFloatOrNull()
            val h = etSolH.text.toString().toFloatOrNull()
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
    }
}
