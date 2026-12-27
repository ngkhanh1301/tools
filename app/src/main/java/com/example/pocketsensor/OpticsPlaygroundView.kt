package com.example.pocketsensor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.*

class OpticsPlaygroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { PLAYGROUND, REFRACTION, PRISM, SOLVER }
    enum class ElemType {
        OBJECT_ARROW,
        CONVEX_LENS, CONCAVE_LENS,
        FLAT_MIRROR, CONCAVE_MIRROR, CONVEX_MIRROR,
        PRISM, EYE
    }
    enum class SourceKind { RAY, POINT, BEAM }
    enum class SolverType { CONVEX_LENS, CONCAVE_LENS, CONCAVE_MIRROR, CONVEX_MIRROR }

    data class OpticsElement(
        val id: Int,
        var type: ElemType,
        var x: Float,              // normalized [0..1]
        var y: Float,              // normalized [0..1] (for OBJECT_ARROW, this is base A!)
        var angleDeg: Float = 0f,
        var length: Float = 0.56f, // fraction of min(w,h) for lens/mirror/prism
        var heightCm: Float = 4.0f, // object AB height in cm
        var focalCm: Float = 12.0f, // positive magnitude in cm
        var prismAngleDeg: Float = 60f,
        var ior: Float = 1.52f
    )

    var mode: Mode = Mode.PLAYGROUND
        set(value) { field = value; invalidate() }

    var showPrincipalAxis: Boolean = true
        set(value) { field = value; invalidate() }
    var showGround: Boolean = false
        set(value) { field = value; invalidate() }
    var snapEnabled: Boolean = true
    var showFieldOfView: Boolean = true
        set(value) { field = value; invalidate() }
    var disperseWhiteLight: Boolean = true
        set(value) { field = value; invalidate() }

    val elements = mutableListOf<OpticsElement>()
    var selectedId: Int = -1
        set(value) { field = value; invalidate() }
    private var nextId = 1

    // Refraction mode parameters
    var refN1: Float = 1.00f
    var refN2: Float = 1.33f
    var refIncidenceDeg: Float = 40f
    var refSourceKind: SourceKind = SourceKind.RAY
    var refSourceHeight: Float = 6.0f
    var refDepth: Float = 8.0f

    // Prism mode parameters
    var prismApexDeg: Float = 60f
    var prismIor: Float = 1.52f
    var prismIncidenceDeg: Float = 48f
    var prismDisperse: Boolean = true

    // Solver mode parameters (cm)
    var solverType: SolverType = SolverType.CONVEX_LENS
    var solverFocalCm: Float = 10f
    var solverObjDistCm: Float = 20f
    var solverObjHeightCm: Float = 4f

    var onSelectionChanged: ((OpticsElement?) -> Unit)? = null
    var onReadoutUpdated: ((String) -> Unit)? = null
    var onSolverDragged: ((Float) -> Unit)? = null

    private var draggingId = -1
    private var draggingSolverObj = false
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var snappedAxis = false
    private var snappedGround = false

    private val axisYNorm = 0.52f
    private val groundYNorm = 0.84f

    // Paints
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.2f
        pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
    }
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4.5f }
    private val elementPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowSolidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val prismFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.0f
        strokeCap = Paint.Cap.ROUND
    }
    private val rayDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 26f
        isFakeBoldText = true
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 22f
    }

    init {
        loadDefaultPlayground()
    }

    fun loadDefaultPlayground() {
        elements.clear()
        nextId = 1
        elements.add(
            OpticsElement(
                id = nextId++,
                type = ElemType.OBJECT_ARROW,
                x = 0.22f,
                y = axisYNorm,
                heightCm = 4.0f
            )
        )
        elements.add(
            OpticsElement(
                id = nextId++,
                type = ElemType.CONVEX_LENS,
                x = 0.52f,
                y = axisYNorm,
                length = 0.68f,
                focalCm = 12.0f
            )
        )
        selectedId = elements.first().id
        onSelectionChanged?.invoke(getSelected())
        invalidate()
    }

    fun clearPlayground() {
        elements.clear()
        selectedId = -1
        onSelectionChanged?.invoke(null)
        invalidate()
    }

    fun addElement(type: ElemType) {
        val defaultY = if (showPrincipalAxis) axisYNorm else 0.52f
        val xPos = when (type) {
            ElemType.OBJECT_ARROW -> 0.20f
            ElemType.EYE -> 0.16f
            else -> (0.48f + (elements.size % 3) * 0.14f).coerceIn(0.26f, 0.86f)
        }
        val elem = OpticsElement(
            id = nextId++,
            type = type,
            x = xPos,
            y = defaultY,
            length = if (type == ElemType.PRISM) 0.44f else 0.64f,
            heightCm = 4.0f,
            focalCm = 12.0f
        )
        elements.add(elem)
        selectedId = elem.id
        onSelectionChanged?.invoke(elem)
        invalidate()
    }

    fun deleteSelected(): Boolean {
        val removed = elements.removeAll { it.id == selectedId }
        selectedId = elements.lastOrNull()?.id ?: -1
        onSelectionChanged?.invoke(getSelected())
        invalidate()
        return removed
    }

    fun getSelected(): OpticsElement? = elements.firstOrNull { it.id == selectedId }

    private fun refreshThemeColors() {
        bgPaint.color = ContextCompat.getColor(context, R.color.canvas_bg)
        gridPaint.color = ContextCompat.getColor(context, R.color.canvas_grid)
        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_tick)
        groundPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        textPaint.color = ContextCompat.getColor(context, R.color.canvas_text)
        smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        prismFillPaint.color = Color.argb(45, 6, 182, 212)
        fovPaint.color = Color.argb(38, 139, 92, 246)
    }

    private fun pxPerCm(w: Float): Float = (w * 0.42f) / 30f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (mode == Mode.PLAYGROUND) {
                    val hit = elements.asReversed().minByOrNull { el ->
                        val cy = if (el.type == ElemType.OBJECT_ARROW) {
                            el.y * h - el.heightCm * pxPerCm(w) * 0.9f
                        } else {
                            el.y * h
                        }
                        hypot(el.x * w - x, cy - y)
                    }
                    if (hit != null) {
                        val hitCy = if (hit.type == ElemType.OBJECT_ARROW) {
                            hit.y * h - hit.heightCm * pxPerCm(w) * 0.9f
                        } else {
                            hit.y * h
                        }
                        if (hypot(hit.x * w - x, hitCy - y) < 98f) {
                            draggingId = hit.id
                            selectedId = hit.id
                            dragOffsetX = hit.x * w - x
                            dragOffsetY = hit.y * h - y
                            onSelectionChanged?.invoke(hit)
                            parent?.requestDisallowInterceptTouchEvent(true)
                            invalidate()
                            return true
                        }
                    }
                } else if (mode == Mode.SOLVER) {
                    draggingSolverObj = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateSolverDrag(x, w)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (mode == Mode.PLAYGROUND && draggingId != -1) {
                    val elem = elements.firstOrNull { it.id == draggingId } ?: return false
                    var nx = ((x + dragOffsetX) / w).coerceIn(0.06f, 0.94f)
                    var ny = ((y + dragOffsetY) / h).coerceIn(0.14f, 0.92f)
                    snappedAxis = false
                    snappedGround = false
                    if (snapEnabled) {
                        if (showPrincipalAxis && abs(ny - axisYNorm) < 0.065f) {
                            ny = axisYNorm
                            snappedAxis = true
                        } else if (showGround && abs(ny - groundYNorm) < 0.065f) {
                            ny = groundYNorm
                            snappedGround = true
                        }
                    }
                    elem.x = nx
                    elem.y = ny
                    invalidate()
                    return true
                } else if (mode == Mode.SOLVER && draggingSolverObj) {
                    updateSolverDrag(x, w)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                draggingId = -1
                draggingSolverObj = false
                snappedAxis = false
                snappedGround = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateSolverDrag(touchX: Float, w: Float) {
        val cx = w * 0.50f
        val ppc = pxPerCm(w)
        val dist = ((cx - touchX) / ppc).coerceIn(2f, 38f)
        solverObjDistCm = (round(dist * 2f) / 2f)
        onSolverDragged?.invoke(solverObjDistCm)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        refreshThemeColors()

        canvas.drawRect(0f, 0f, w, h, bgPaint)
        val step = (min(w, h) / 10f).coerceAtLeast(36f)
        var gx = step
        while (gx < w) { canvas.drawLine(gx, 0f, gx, h, gridPaint); gx += step }
        var gy = step
        while (gy < h) { canvas.drawLine(0f, gy, w, gy, gridPaint); gy += step }

        when (mode) {
            Mode.PLAYGROUND -> drawPlayground(canvas, w, h)
            Mode.REFRACTION -> drawRefraction(canvas, w, h)
            Mode.PRISM -> drawPrismMode(canvas, w, h)
            Mode.SOLVER -> drawSolverMode(canvas, w, h)
        }
    }

    /** Draw a sharp, clean arrow from (x, yBase) to (x, yTip) */
    private fun drawSharpArrow(
        canvas: Canvas,
        x: Float,
        yBase: Float,
        yTip: Float,
        color: Int,
        dashed: Boolean,
        labelBase: String,
        labelTip: String
    ) {
        val dir = if (yTip < yBase) -1f else 1f
        val shaftPaint = if (dashed) arrowDashedPaint else arrowSolidPaint
        shaftPaint.color = color
        canvas.drawLine(x, yBase, x, yTip, shaftPaint)

        // Crisp filled triangle arrowhead
        val headH = 22f
        val headW = 11f
        val headPath = Path().apply {
            moveTo(x, yTip)
            lineTo(x - headW, yTip - dir * headH)
            lineTo(x + headW, yTip - dir * headH)
            close()
        }
        fillPaint.color = color
        canvas.drawPath(headPath, fillPaint)

        val lPaint = smallTextPaint.apply { this.color = color; isFakeBoldText = true }
        val baseOffset = if (dir < 0) 26f else -10f
        val tipOffset = if (dir < 0) -12f else 28f
        canvas.drawText(labelBase, x - 12f, yBase + baseOffset, lPaint)
        canvas.drawText(labelTip, x - 12f, yTip + tipOffset, lPaint)
        lPaint.isFakeBoldText = false
    }

    private fun drawPlayground(canvas: Canvas, w: Float, h: Float) {
        val axisY = h * axisYNorm
        val groundY = h * groundYNorm
        val ppc = pxPerCm(w)

        if (showPrincipalAxis) {
            axisPaint.color = if (snappedAxis) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_tick)
            canvas.drawLine(0f, axisY, w, axisY, axisPaint)
            canvas.drawText(if (LangManager.isEnglish) "Axis" else "Trục chính", 14f, axisY - 10f, smallTextPaint)
        }
        if (showGround) {
            groundPaint.color = if (snappedGround) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_stroke)
            canvas.drawLine(0f, groundY, w, groundY, groundPaint)
            canvas.drawText(if (LangManager.isEnglish) "Ground" else "Mặt đất", 14f, groundY - 10f, smallTextPaint)
        }

        // Field of view cone from EYE to first FLAT_MIRROR
        if (showFieldOfView) {
            val eye = elements.firstOrNull { it.type == ElemType.EYE }
            val mirror = elements.firstOrNull { it.type == ElemType.FLAT_MIRROR }
            if (eye != null && mirror != null) {
                drawMirrorFieldOfView(canvas, w, h, eye, mirror)
            }
        }

        // Clean image formation for first OBJECT_ARROW and nearest optical element to its right
        val obj = elements.firstOrNull { it.type == ElemType.OBJECT_ARROW }
        val optics = elements.filter {
            it.type == ElemType.CONVEX_LENS ||
                it.type == ElemType.CONCAVE_LENS ||
                it.type == ElemType.FLAT_MIRROR ||
                it.type == ElemType.CONCAVE_MIRROR ||
                it.type == ElemType.CONVEX_MIRROR
        }.sortedBy { it.x }

        var readout = if (LangManager.isEnglish) {
            "Tap \"+ Add Element\" or drag objects"
        } else {
            "Bấm \"+ Thêm quang cụ\" hoặc kéo vật thể"
        }

        if (obj != null && optics.isNotEmpty()) {
            val opt = optics.firstOrNull { it.x >= obj.x } ?: optics.first()
            val objX = obj.x * w
            val objBaseY = obj.y * h
            val objHpx = obj.heightCm * ppc * 1.85f
            val objTipY = (objBaseY - objHpx).coerceIn(24f, h - 24f)

            val optX = opt.x * w
            val optY = opt.y * h
            val dPx = abs(optX - objX).coerceAtLeast(8f)
            val dCm = dPx / ppc

            if (opt.type == ElemType.FLAT_MIRROR) {
                // Plane mirror: virtual upright image symmetric across mirror
                val imgX = optX + (optX - objX)
                drawRaySegment(canvas, objX, objTipY, optX, objTipY, Color.parseColor("#F59E0B"), dashed = false)
                drawRaySegment(canvas, optX, objTipY, imgX, objTipY, Color.parseColor("#8B5CF6"), dashed = true)
                drawRaySegment(canvas, objX, objTipY, optX, optY, Color.parseColor("#06B6D4"), dashed = false)
                drawRaySegment(canvas, optX, optY, imgX, objTipY, Color.parseColor("#06B6D4"), dashed = true)
                drawSharpArrow(canvas, imgX, objBaseY, objTipY, Color.parseColor("#8B5CF6"), dashed = true, "A'", "B'")
                readout = if (LangManager.isEnglish) {
                    "Flat Mirror • d = %.1f cm • d' = -%.1f cm • h = %.1f cm • Virtual"
                        .format(dCm, dCm, obj.heightCm)
                } else {
                    "Gương phẳng • d = %.1f cm • d' = -%.1f cm • h = %.1f cm • Ảnh ảo"
                        .format(dCm, dCm, obj.heightCm)
                }
            } else {
                val isLens = opt.type == ElemType.CONVEX_LENS || opt.type == ElemType.CONCAVE_LENS
                val isConverging = opt.type == ElemType.CONVEX_LENS || opt.type == ElemType.CONCAVE_MIRROR
                val fCm = if (isConverging) opt.focalCm else -opt.focalCm
                val fPx = abs(fCm) * ppc

                // Draw focal points F, F'
                fillPaint.color = Color.parseColor("#EF4444")
                canvas.drawCircle(optX - fPx, optY, 6f, fillPaint)
                canvas.drawCircle(optX + fPx, optY, 6f, fillPaint)
                smallTextPaint.color = Color.parseColor("#EF4444")
                canvas.drawText("F", optX - fPx - 7f, optY + 28f, smallTextPaint)
                canvas.drawText("F'", optX + fPx - 9f, optY + 28f, smallTextPaint)

                val denom = (1f / fCm) - (1f / dCm)
                if (abs(denom) < 0.005f) {
                    readout = if (LangManager.isEnglish) "Image at ∞ (d = f)" else "Ảnh ở vô cực (d = f)"
                } else {
                    val dPrimeCm = 1f / denom
                    val k = -dPrimeCm / dCm
                    val imgHcm = obj.heightCm * k
                    val imgX = if (isLens) optX + dPrimeCm * ppc else optX - dPrimeCm * ppc
                    val imgTipY = (optY - (objTipY - optY) * k).let { raw ->
                        if (optBaseDiff(objBaseY, optY) < 4f) optY - (objBaseY - objTipY) * k else raw
                    }.coerceIn(22f, h - 22f)
                    val isReal = dPrimeCm > 0f

                    // Ray 1 (amber): parallel to axis -> focal point -> image tip
                    drawRaySegment(canvas, objX, objTipY, optX, objTipY, Color.parseColor("#F59E0B"), dashed = false)
                    drawRaySegment(canvas, optX, objTipY, imgX, imgTipY, Color.parseColor("#F59E0B"), dashed = !isReal)

                    // Ray 2 (cyan): through optical center O -> image tip
                    drawRaySegment(canvas, objX, objTipY, optX, optY, Color.parseColor("#06B6D4"), dashed = false)
                    drawRaySegment(canvas, optX, optY, imgX, imgTipY, Color.parseColor("#06B6D4"), dashed = !isReal)

                    // Draw image arrow (dashed if virtual!)
                    val imgBaseY = if (abs(objBaseY - optY) < 4f) optY else objBaseY
                    drawSharpArrow(canvas, imgX, imgBaseY, imgTipY, Color.parseColor("#8B5CF6"), dashed = !isReal, "A'", "B'")

                    val nature = if (LangManager.isEnglish) {
                        "${if (isReal) "Real" else "Virtual"} • ${if (k < 0) "Inverted" else "Upright"}"
                    } else {
                        "${if (isReal) "Ảnh thật" else "Ảnh ảo"} • ${if (k < 0) "Ngược chiều" else "Cùng chiều"}"
                    }
                    readout = "d=%.1f • d'=%.1f • f=%.1f • k=%.2f • h'=%.1f cm • %s"
                        .format(dCm, dPrimeCm, opt.focalCm, k, imgHcm, nature)
                }
            }
        } else if (obj != null) {
            readout = if (LangManager.isEnglish) {
                "Object AB • h = %.1f cm • Add a lens or mirror".format(obj.heightCm)
            } else {
                "Vật AB • h = %.1f cm • Thêm thấu kính hoặc gương".format(obj.heightCm)
            }
        }

        // Draw all elements on top
        for (el in elements) {
            drawElement(canvas, w, h, el, el.id == selectedId, ppc)
        }

        onReadoutUpdated?.invoke(readout)
    }

    private fun optBaseDiff(a: Float, b: Float): Float = abs(a - b)

    private fun drawRaySegment(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        color: Int, dashed: Boolean
    ) {
        val p = if (dashed) rayDashedPaint else rayPaint
        p.color = color
        canvas.drawLine(x1, y1, x2, y2, p)
    }

    private fun drawMirrorFieldOfView(
        canvas: Canvas, w: Float, h: Float,
        eye: OpticsElement, mirror: OpticsElement
    ) {
        val ex = eye.x * w; val ey = eye.y * h
        val mx = mirror.x * w; val my = mirror.y * h
        val half = mirror.length * min(w, h) * 0.5f
        val rad = Math.toRadians((mirror.angleDeg + 90f).toDouble())
        val tx = cos(rad).toFloat(); val ty = sin(rad).toFloat()
        val p1x = mx - tx * half; val p1y = my - ty * half
        val p2x = mx + tx * half; val p2y = my + ty * half

        var nx = -ty; var ny = tx
        if ((ex - mx) * nx + (ey - my) * ny < 0f) { nx = -nx; ny = -ny }
        val dist = (ex - mx) * nx + (ey - my) * ny
        val imgX = ex - 2f * dist * nx
        val imgY = ey - 2f * dist * ny

        fun extend(ax: Float, ay: Float, bx: Float, by: Float): Pair<Float, Float> {
            val d = hypot(bx - ax, by - ay).coerceAtLeast(1f)
            val ux = (bx - ax) / d; val uy = (by - ay) / d
            return (bx + ux * w * 1.1f) to (by + uy * w * 1.1f)
        }
        val (e1x, e1y) = extend(imgX, imgY, p1x, p1y)
        val (e2x, e2y) = extend(imgX, imgY, p2x, p2y)

        val cone = Path().apply {
            moveTo(p1x, p1y)
            lineTo(e1x, e1y)
            lineTo(e2x, e2y)
            lineTo(p2x, p2y)
            close()
        }
        canvas.drawPath(cone, fovPaint)
        drawRaySegment(canvas, imgX, imgY, p1x, p1y, Color.parseColor("#8B5CF6"), true)
        drawRaySegment(canvas, imgX, imgY, p2x, p2y, Color.parseColor("#8B5CF6"), true)
        drawRaySegment(canvas, p1x, p1y, e1x, e1y, Color.parseColor("#8B5CF6"), true)
        drawRaySegment(canvas, p2x, p2y, e2x, e2y, Color.parseColor("#8B5CF6"), true)
        fillPaint.color = Color.parseColor("#8B5CF6")
        canvas.drawCircle(imgX, imgY, 7f, fillPaint)
    }

    private fun prismVertices(cx: Float, cy: Float, size: Float, apexDeg: Float, rotDeg: Float): Array<PointF> {
        val h = size * 0.62f
        val halfBase = h * tan(Math.toRadians((apexDeg / 2f).toDouble())).toFloat()
        val raw = arrayOf(
            PointF(0f, -h * 0.6f),
            PointF(-halfBase, h * 0.4f),
            PointF(halfBase, h * 0.4f)
        )
        val r = Math.toRadians(rotDeg.toDouble())
        val cr = cos(r).toFloat(); val sr = sin(r).toFloat()
        return Array(3) { i ->
            val p = raw[i]
            PointF(cx + p.x * cr - p.y * sr, cy + p.x * sr + p.y * cr)
        }
    }

    private fun drawElement(canvas: Canvas, w: Float, h: Float, el: OpticsElement, selected: Boolean, ppc: Float) {
        val cx = el.x * w; val cy = el.y * h
        val half = el.length * min(w, h) * 0.5f

        val isSnapped = showPrincipalAxis && abs(el.y - axisYNorm) < 0.005f ||
            showGround && abs(el.y - groundYNorm) < 0.005f

        if (selected) {
            fillPaint.color = Color.argb(38, 139, 92, 246)
            val selY = if (el.type == ElemType.OBJECT_ARROW) cy - el.heightCm * ppc * 0.9f else cy
            canvas.drawCircle(cx, selY, 36f, fillPaint)
        }

        when (el.type) {
            ElemType.OBJECT_ARROW -> {
                val tipY = (cy - el.heightCm * ppc * 1.85f).coerceIn(24f, h - 24f)
                drawSharpArrow(canvas, cx, cy, tipY, Color.parseColor("#F59E0B"), dashed = false, "A", "B")
                if (isSnapped) {
                    fillPaint.color = Color.parseColor("#10B981")
                    canvas.drawCircle(cx, cy, 6f, fillPaint)
                }
            }
            ElemType.EYE -> {
                elementPaint.color = Color.parseColor("#8B5CF6")
                canvas.drawOval(cx - 22f, cy - 13f, cx + 22f, cy + 13f, elementPaint)
                fillPaint.color = Color.parseColor("#8B5CF6")
                canvas.drawCircle(cx, cy, 6f, fillPaint)
                smallTextPaint.color = Color.parseColor("#8B5CF6")
                canvas.drawText(if (LangManager.isEnglish) "Eye" else "Mắt", cx - 18f, cy - 20f, smallTextPaint)
            }
            ElemType.PRISM -> {
                val verts = prismVertices(cx, cy, el.length * min(w, h), el.prismAngleDeg, el.angleDeg)
                val path = Path().apply {
                    moveTo(verts[0].x, verts[0].y)
                    lineTo(verts[1].x, verts[1].y)
                    lineTo(verts[2].x, verts[2].y)
                    close()
                }
                canvas.drawPath(path, prismFillPaint)
                elementPaint.color = Color.parseColor("#06B6D4")
                canvas.drawPath(path, elementPaint)
            }
            else -> {
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(el.angleDeg)
                when (el.type) {
                    ElemType.CONVEX_LENS -> {
                        elementPaint.color = Color.parseColor("#06B6D4")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        canvas.drawLine(-10f, -half + 14f, 0f, -half, elementPaint)
                        canvas.drawLine(10f, -half + 14f, 0f, -half, elementPaint)
                        canvas.drawLine(-10f, half - 14f, 0f, half, elementPaint)
                        canvas.drawLine(10f, half - 14f, 0f, half, elementPaint)
                    }
                    ElemType.CONCAVE_LENS -> {
                        elementPaint.color = Color.parseColor("#3B82F6")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        canvas.drawLine(-10f, -half - 10f, 0f, -half, elementPaint)
                        canvas.drawLine(10f, -half - 10f, 0f, -half, elementPaint)
                        canvas.drawLine(-10f, half + 10f, 0f, half, elementPaint)
                        canvas.drawLine(10f, half + 10f, 0f, half, elementPaint)
                    }
                    ElemType.FLAT_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        val hatch = Paint(elementPaint).apply { strokeWidth = 2.5f }
                        var hy = -half + 10f
                        while (hy < half) {
                            canvas.drawLine(0f, hy, 12f, hy + 10f, hatch)
                            hy += 18f
                        }
                    }
                    ElemType.CONCAVE_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        canvas.drawArc(RectF(-34f, -half, 18f, half), -75f, 150f, false, elementPaint)
                    }
                    ElemType.CONVEX_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        canvas.drawArc(RectF(-18f, -half, 34f, half), 105f, 150f, false, elementPaint)
                    }
                    else -> Unit
                }
                canvas.restore()
                if (isSnapped) {
                    fillPaint.color = Color.parseColor("#10B981")
                    canvas.drawCircle(cx, cy, 6f, fillPaint)
                }
                smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
                canvas.drawText("O", cx + 10f, cy + 24f, smallTextPaint)
            }
        }
    }

    private fun drawRefraction(canvas: Canvas, w: Float, h: Float) {
        val midY = h * 0.48f
        val midX = w * 0.50f
        fillPaint.color = Color.argb(42, 6, 182, 212)
        canvas.drawRect(0f, midY, w, h, fillPaint)
        groundPaint.color = Color.parseColor("#06B6D4")
        canvas.drawLine(0f, midY, w, midY, groundPaint)
        canvas.drawLine(midX, 20f, midX, h - 20f, axisPaint)

        canvas.drawText("n₁ = %.2f".format(refN1), 16f, midY - 14f, textPaint)
        canvas.drawText("n₂ = %.2f".format(refN2), 16f, midY + 34f, textPaint)

        val iRad = Math.toRadians(refIncidenceDeg.toDouble())
        val sinR = (refN1 / refN2) * sin(iRad)
        val isTIR = sinR > 1.0
        val rRad = if (isTIR) 0.0 else asin(sinR)
        val rDeg = Math.toDegrees(rRad)

        val scale = (min(w, h) * 0.40f) / max(refSourceHeight, refDepth).coerceAtLeast(1f)
        val srcX = midX - (tan(iRad) * refSourceHeight * scale).toFloat().coerceIn(-w * 0.45f, w * 0.45f)
        val srcY = (midY - refSourceHeight * scale).coerceAtLeast(24f)

        rayPaint.color = Color.parseColor("#F59E0B")
        if (refSourceKind == SourceKind.BEAM) {
            for (off in listOf(-26f, 0f, 26f)) canvas.drawLine(srcX + off, srcY, midX + off, midY, rayPaint)
        } else canvas.drawLine(srcX, srcY, midX, midY, rayPaint)
        if (refSourceKind == SourceKind.POINT) {
            fillPaint.color = Color.parseColor("#F59E0B")
            canvas.drawCircle(srcX, srcY, 10f, fillPaint)
        }

        drawRaySegment(canvas, midX, midY, midX + (midX - srcX), srcY, Color.parseColor("#EF4444"), true)
        val lenInc = hypot(refSourceHeight, (refSourceHeight * tan(iRad)).toFloat())
        if (isTIR) {
            val crit = Math.toDegrees(asin((refN2 / refN1).coerceIn(0f, 1f).toDouble()))
            onReadoutUpdated?.invoke(
                if (LangManager.isEnglish) "TIR! (i_c=%.1f°) • L₁=%.2f cm".format(crit, lenInc)
                else "Phản xạ toàn phần! (i_gh=%.1f°) • L₁=%.2f cm".format(crit, lenInc)
            )
        } else {
            val bottomY = (midY + refDepth * scale).coerceAtMost(h - 18f)
            val shadowX = (tan(rRad) * refDepth).toFloat()
            val endX = (midX + shadowX * scale).coerceAtMost(w - 18f)
            val lenRef = hypot(refDepth, shadowX)
            val apparentDepth = refDepth * (refN1 / refN2)
            rayPaint.color = Color.parseColor("#10B981")
            if (refSourceKind == SourceKind.BEAM) {
                for (off in listOf(-26f, 0f, 26f)) {
                    canvas.drawLine(midX + off, midY, (endX + off).coerceAtMost(w - 10f), bottomY, rayPaint)
                }
            } else canvas.drawLine(midX, midY, endX, bottomY, rayPaint)
            canvas.drawLine(midX, bottomY, endX, bottomY, Paint().apply {
                color = Color.parseColor("#8B5CF6"); strokeWidth = 8f
            })
            onReadoutUpdated?.invoke(
                if (LangManager.isEnglish) "i=%.1f° • r=%.1f° • Shadow=%.2f cm • L₁=%.2f • L₂=%.2f • d'=%.2f cm".format(refIncidenceDeg, rDeg, shadowX, lenInc, lenRef, apparentDepth)
                else "i=%.1f° • r=%.1f° • Bóng=%.2f cm • L₁=%.2f • L₂=%.2f • d'=%.2f cm".format(refIncidenceDeg, rDeg, shadowX, lenInc, lenRef, apparentDepth)
            )
        }
    }

    private fun drawPrismMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.50f; val cy = h * 0.54f
        val size = min(w, h) * 0.68f
        val verts = prismVertices(cx, cy, size, prismApexDeg, 0f)
        val path = Path().apply {
            moveTo(verts[0].x, verts[0].y); lineTo(verts[1].x, verts[1].y); lineTo(verts[2].x, verts[2].y); close()
        }
        canvas.drawPath(path, prismFillPaint)
        elementPaint.color = Color.parseColor("#06B6D4")
        canvas.drawPath(path, elementPaint)

        val pInX = (verts[0].x + verts[1].x) * 0.5f
        val pInY = (verts[0].y + verts[1].y) * 0.5f
        val faceRad = atan2(verts[1].y - verts[0].y, verts[1].x - verts[0].x)
        val n1Rad = faceRad + Math.PI / 2.0
        val nx1 = -cos(n1Rad).toFloat(); val ny1 = -sin(n1Rad).toFloat()
        val i1Rad = Math.toRadians(prismIncidenceDeg.toDouble())
        val inAng = atan2(ny1.toDouble(), nx1.toDouble()) + i1Rad
        drawRaySegment(canvas, pInX - (cos(inAng) * w * 0.35f).toFloat(), pInY - (sin(inAng) * w * 0.35f).toFloat(), pInX, pInY, Color.parseColor("#94A3B8"), false)

        val bands = if (prismDisperse) {
            listOf(
                Color.parseColor("#EF4444") to -0.028f,
                Color.parseColor("#F59E0B") to -0.012f,
                Color.parseColor("#10B981") to 0.0f,
                Color.parseColor("#3B82F6") to 0.016f,
                Color.parseColor("#8B5CF6") to 0.032f
            )
        } else listOf(Color.parseColor("#F59E0B") to 0f)

        var summary = ""
        for ((col, dn) in bands) {
            val n = (prismIor + dn).coerceIn(1.1f, 2.5f)
            val r1 = asin((sin(i1Rad) / n).coerceIn(-1.0, 1.0))
            val r2 = Math.toRadians(prismApexDeg.toDouble()) - r1
            val sinI2 = n * sin(r2)
            val insideAng = atan2(ny1.toDouble(), nx1.toDouble()) + Math.PI + r1
            val idx = cos(insideAng).toFloat(); val idy = sin(insideAng).toFloat()
            val hit = intersectSegment(pInX, pInY, idx, idy, verts[0].x, verts[0].y, verts[2].x, verts[2].y)
            val pOutX = if (hit != null) pInX + idx * hit.first else pInX + idx * size * 0.5f
            val pOutY = if (hit != null) pInY + idy * hit.first else pInY + idy * size * 0.5f
            drawRaySegment(canvas, pInX, pInY, pOutX, pOutY, col, false)
            if (abs(sinI2) <= 1.0) {
                val i2 = asin(sinI2)
                val D = Math.toDegrees(i1Rad + i2) - prismApexDeg
                val outAng = atan2(verts[2].y - verts[0].y, verts[2].x - verts[0].x) - Math.PI / 2.0 + i2
                drawRaySegment(canvas, pOutX, pOutY, pOutX + (cos(outAng) * w * 0.45f).toFloat(), pOutY + (sin(outAng) * w * 0.45f).toFloat(), col, false)
                if (dn == 0f) summary = "r₁=%.1f° • r₂=%.1f° • i₂=%.1f° • D=%.1f°".format(Math.toDegrees(r1), Math.toDegrees(r2), Math.toDegrees(i2), D)
            } else if (dn == 0f) summary = if (LangManager.isEnglish) "TIR inside prism!" else "Phản xạ toàn phần!"
        }
        onReadoutUpdated?.invoke(summary)
    }

    private fun intersectSegment(ox: Float, oy: Float, dx: Float, dy: Float, x1: Float, y1: Float, x2: Float, y2: Float): Pair<Float, Float>? {
        val sx = x2 - x1; val sy = y2 - y1
        val denom = dx * sy - dy * sx
        if (abs(denom) < 1e-5f) return null
        val t = ((x1 - ox) * sy - (y1 - oy) * sx) / denom
        val u = ((x1 - ox) * dy - (y1 - oy) * dx) / denom
        if (t > 0f && u in 0f..1f) return t to u
        return null
    }

    private fun drawSolverMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.50f; val cy = h * 0.55f
        val ppc = pxPerCm(w)
        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_tick)
        canvas.drawLine(0f, cy, w, cy, axisPaint)

        val isLens = solverType == SolverType.CONVEX_LENS || solverType == SolverType.CONCAVE_LENS
        val isConverging = solverType == SolverType.CONVEX_LENS || solverType == SolverType.CONCAVE_MIRROR
        val f = if (isConverging) solverFocalCm else -solverFocalCm
        val d = solverObjDistCm.coerceAtLeast(1f)
        val halfLen = h * 0.36f

        elementPaint.color = if (isLens) Color.parseColor("#06B6D4") else Color.parseColor("#10B981")
        canvas.drawLine(cx, cy - halfLen, cx, cy + halfLen, elementPaint)

        val fPx = abs(f) * ppc
        fillPaint.color = Color.parseColor("#EF4444")
        canvas.drawCircle(cx - fPx, cy, 6f, fillPaint)
        canvas.drawCircle(cx + fPx, cy, 6f, fillPaint)
        smallTextPaint.color = Color.parseColor("#EF4444")
        canvas.drawText("F", cx - fPx - 8f, cy + 28f, smallTextPaint)
        canvas.drawText("F'", cx + fPx - 8f, cy + 28f, smallTextPaint)

        val objX = cx - d * ppc
        val objTopY = (cy - solverObjHeightCm * ppc * 1.85f).coerceIn(24f, cy - 20f)
        drawSharpArrow(canvas, objX, cy, objTopY, Color.parseColor("#F59E0B"), dashed = false, "A", "B")

        val denom = (1f / f) - (1f / d)
        if (abs(denom) < 0.002f) {
            onReadoutUpdated?.invoke(if (LangManager.isEnglish) "Image at ∞ (d = f)" else "Ảnh ở vô cực (d = f)")
            return
        }
        val dPrime = 1f / denom
        val k = -dPrime / d
        val imgH = solverObjHeightCm * k
        val imgX = if (isLens) cx + dPrime * ppc else cx - dPrime * ppc
        val imgTopY = (cy - imgH * ppc * 1.85f).coerceIn(22f, h - 22f)
        val isReal = dPrime > 0f

        drawRaySegment(canvas, objX, objTopY, cx, objTopY, Color.parseColor("#F59E0B"), false)
        drawRaySegment(canvas, cx, objTopY, imgX, imgTopY, Color.parseColor("#F59E0B"), !isReal)
        drawRaySegment(canvas, objX, objTopY, cx, cy, Color.parseColor("#06B6D4"), false)
        drawRaySegment(canvas, cx, cy, imgX, imgTopY, Color.parseColor("#06B6D4"), !isReal)

        drawSharpArrow(canvas, imgX, cy, imgTopY, Color.parseColor("#8B5CF6"), dashed = !isReal, "A'", "B'")

        val nature = if (LangManager.isEnglish) {
            "${if (isReal) "Real" else "Virtual"} • ${if (k < 0) "Inverted" else "Upright"}"
        } else {
            "${if (isReal) "Ảnh thật" else "Ảnh ảo"} • ${if (k < 0) "Ngược chiều" else "Cùng chiều"}"
        }
        onReadoutUpdated?.invoke("d'=%.1f cm • k=%.2f • h'=%.1f cm • %s".format(dPrime, k, imgH, nature))
    }
}
