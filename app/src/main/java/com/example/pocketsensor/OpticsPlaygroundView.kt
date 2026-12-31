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
        var x: Float,
        var y: Float,
        var angleDeg: Float = 0f,
        var length: Float = 0.72f,
        var heightCm: Float = 3.5f,
        var focalCm: Float = 12.0f,
        var prismAngleDeg: Float = 60f,
        var ior: Float = 1.52f
    )

    private data class Ray2D(
        var ox: Float,
        var oy: Float,
        var dx: Float,
        var dy: Float,
        val color: Int,
        var lastElemId: Int = -1,
        var bounces: Int = 0
    )

    private data class HitInfo(
        val t: Float,
        val hx: Float,
        val hy: Float,
        val elem: OpticsElement,
        val nx: Float = 0f,
        val ny: Float = 0f,
        val localY: Float = 0f
    )

    private data class ImageStage(
        val index: Int,
        val sideLabel: String,
        val elemType: ElemType,
        val objDistCm: Float,
        val imgDistCm: Float,
        val focalCm: Float,
        val x: Float,
        val baseY: Float,
        val tipX: Float,
        val tipY: Float,
        val heightCm: Float,
        val k: Float,
        val isReal: Boolean,
        val isFlatMirror: Boolean = false
    )

    var mode: Mode = Mode.PLAYGROUND
        set(value) { field = value; invalidate() }

    var showPrincipalAxis: Boolean = true
        set(value) { field = value; invalidate() }
    var showGround: Boolean = false
        set(value) { field = value; invalidate() }
    var snapEnabled: Boolean = true
    var showFieldOfView: Boolean = false
        set(value) { field = value; invalidate() }
    var viewScale: Float = 1.0f
    var viewPanX: Float = 0f
    var viewPanY: Float = 0f
    var onViewScaleChanged: ((Float) -> Unit)? = null
    private val scaleDetector by lazy {
        android.view.ScaleGestureDetector(context, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                viewScale = (viewScale * detector.scaleFactor).coerceIn(0.35f, 3.5f)
                onViewScaleChanged?.invoke(viewScale)
                invalidate()
                return true
            }
        })
    }

    fun getD1Cm(): Float? {
        val obj = elements.firstOrNull { it.type == ElemType.OBJECT_ARROW } ?: return null
        val opt = elements.filter { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE && it.type != ElemType.PRISM }
            .minByOrNull { abs(it.x - obj.x) } ?: return null
        val w = width.toFloat().coerceAtLeast(360f)
        val ppc = pxPerCm(w)
        return abs(opt.x - obj.x) * w / ppc
    }

    fun setD1Cm(d1: Float) {
        val obj = elements.firstOrNull { it.type == ElemType.OBJECT_ARROW } ?: return
        val opt = elements.filter { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE && it.type != ElemType.PRISM }
            .minByOrNull { abs(it.x - obj.x) } ?: return
        val w = width.toFloat().coerceAtLeast(360f)
        val ppc = pxPerCm(w)
        val sign = if (opt.x >= obj.x) 1f else -1f
        opt.x = (obj.x + sign * d1 * ppc / w).coerceIn(-4.0f, 5.0f)
        invalidate()
    }

    fun getLCm(): Float? {
        val opts = elements.filter { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE && it.type != ElemType.PRISM }
            .sortedBy { it.x }
        if (opts.size < 2) return null
        val w = width.toFloat().coerceAtLeast(360f)
        val ppc = pxPerCm(w)
        return abs(opts[1].x - opts[0].x) * w / ppc
    }

    fun setLCm(lCm: Float) {
        val opts = elements.filter { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE && it.type != ElemType.PRISM }
            .sortedBy { it.x }
        if (opts.size < 2) return
        val w = width.toFloat().coerceAtLeast(360f)
        val ppc = pxPerCm(w)
        opts[1].x = (opts[0].x + lCm * ppc / w).coerceIn(-4.0f, 5.0f)
        invalidate()
    }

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

    data class ReadoutMetric(
        val labelHtml: String,
        val value: String,
        val accentHex: String = ""
    )

    var onSelectionChanged: ((OpticsElement?) -> Unit)? = null
    var onReadoutUpdated: ((String) -> Unit)? = null
    var onMetricsUpdated: ((List<ReadoutMetric>, String, String) -> Unit)? = null
    var onSolverDragged: ((Float) -> Unit)? = null

    private var draggingId = -1
    private var draggingSolverObj = false
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var panningBoard = false
    private var lastPanX = 0f
    private var lastPanY = 0f
    private var snappedAxis = false
    private var snappedGround = false

    private val axisYNorm = 0.52f
    private val groundYNorm = 0.84f

    // Paints
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.0f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.8f
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
    }
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4.5f }
    private val elementPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val selectBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        color = Color.parseColor("#10B981")
        pathEffect = DashPathEffect(floatArrayOf(9f, 7f), 0f)
    }
    private val arrowSolidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.2f
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.6f
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val prismFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f
        strokeCap = Paint.Cap.ROUND
    }
    private val rayDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        pathEffect = DashPathEffect(floatArrayOf(9f, 7f), 0f)
    }
    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val chipBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
    }
    private val rayGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val sectorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 24f
        isFakeBoldText = true
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
    }

    init {
        loadDefaultPlayground()
    }

    fun loadDefaultPlayground() {
        viewScale = 1.0f; viewPanX = 0f; viewPanY = 0f; onViewScaleChanged?.invoke(viewScale)
        elements.clear()
        nextId = 1
        elements.add(
            OpticsElement(
                id = nextId++,
                type = ElemType.OBJECT_ARROW,
                x = 0.20f,
                y = axisYNorm,
                heightCm = 3.5f
            )
        )
        elements.add(
            OpticsElement(
                id = nextId++,
                type = ElemType.CONVEX_LENS,
                x = 0.50f,
                y = axisYNorm,
                length = 0.72f,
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
            ElemType.OBJECT_ARROW -> 0.50f
            ElemType.EYE -> 0.14f
            else -> {
                val obj = elements.firstOrNull { it.type == ElemType.OBJECT_ARROW }
                val hasRight = obj != null && elements.any { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE && it.x > obj.x }
                if (hasRight && obj != null && elements.none { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE && it.x < obj.x }) {
                    (obj.x - 0.24f).coerceIn(0.12f, 0.35f)
                } else {
                    (0.46f + (elements.size % 4) * 0.14f).coerceIn(0.24f, 0.88f)
                }
            }
        }
        val elem = OpticsElement(
            id = nextId++,
            type = type,
            x = xPos,
            y = defaultY,
            length = if (type == ElemType.PRISM) 0.48f else 0.72f,
            heightCm = 3.5f,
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
        normalPaint.color = ContextCompat.getColor(context, R.color.canvas_tick)
        groundPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        textPaint.color = ContextCompat.getColor(context, R.color.canvas_text)
        smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        prismFillPaint.color = Color.argb(46, 6, 182, 212)
        fovPaint.color = Color.argb(38, 139, 92, 246)
        val bg = ContextCompat.getColor(context, R.color.canvas_bg)
        val isDark = Color.red(bg) < 80
        chipBgPaint.color = if (isDark) Color.argb(215, 22, 27, 38) else Color.argb(232, 255, 255, 255)
        chipBorderPaint.color = if (isDark) Color.argb(120, 148, 163, 184) else Color.argb(110, 100, 116, 139)
    }

    private fun pxPerCm(w: Float): Float = (w * 0.38f) / 30f

    private fun drawClampedText(canvas: Canvas, text: String, x: Float, y: Float, w: Float, h: Float, paint: Paint) {
        val tw = paint.measureText(text)
        val cx = x.coerceIn(10f, (w - tw - 10f).coerceAtLeast(10f))
        val cy = y.coerceIn(22f, (h - 10f).coerceAtLeast(22f))
        canvas.drawText(text, cx, cy, paint)
    }

    /** Aesthetic translucent rounded pill chip for clean, readable on-canvas measurements */
    private fun drawMetricChip(
        canvas: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        accentColor: Int
    ) {
        val oldSize = smallTextPaint.textSize
        val oldBold = smallTextPaint.isFakeBoldText
        smallTextPaint.textSize = 19f
        smallTextPaint.isFakeBoldText = true
        val tw = smallTextPaint.measureText(text)
        val padH = 11f
        val bh = 28f
        val bw = tw + padH * 2f
        val left = (cx - bw * 0.5f).coerceIn(6f, (w - bw - 6f).coerceAtLeast(6f))
        val top = (cy - bh * 0.5f).coerceIn(6f, (h - bh - 6f).coerceAtLeast(6f))
        val rect = RectF(left, top, left + bw, top + bh)
        canvas.drawRoundRect(rect, 11f, 11f, chipBgPaint)
        chipBorderPaint.color = Color.argb(135, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        canvas.drawRoundRect(rect, 11f, 11f, chipBorderPaint)
        smallTextPaint.color = accentColor
        canvas.drawText(text, left + padH, top + 20f, smallTextPaint)
        smallTextPaint.textSize = oldSize
        smallTextPaint.isFakeBoldText = oldBold
    }

    /** Compute base A and rotated tip B coordinates for an OBJECT_ARROW */
    private fun objectEndpoints(obj: OpticsElement, w: Float, h: Float, ppc: Float): FloatArray {
        val bx = obj.x * w
        val by = obj.y * h
        val lenPx = obj.heightCm * ppc * 1.70f
        val rad = Math.toRadians(obj.angleDeg.toDouble())
        val tx = bx + sin(rad).toFloat() * lenPx
        val ty = by - cos(rad).toFloat() * lenPx
        return floatArrayOf(bx, by, tx, ty)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        return super.dispatchTouchEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        scaleDetector.onTouchEvent(event)
        val x = (event.x - w * 0.5f - viewPanX) / viewScale + w * 0.5f
        val y = (event.y - h * 0.5f - viewPanY) / viewScale + h * 0.5f
        if (scaleDetector.isInProgress || event.pointerCount > 1) return true

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (mode == Mode.PLAYGROUND) {
                    val ppc = pxPerCm(w)
                    val hit = elements.asReversed().minByOrNull { el ->
                        if (el.type == ElemType.OBJECT_ARROW) {
                            val ep = objectEndpoints(el, w, h, ppc)
                            val mx = (ep[0] + ep[2]) * 0.5f
                            val my = (ep[1] + ep[3]) * 0.5f
                            hypot(mx - x, my - y)
                        } else {
                            hypot(el.x * w - x, el.y * h - y)
                        }
                    }
                    if (hit != null) {
                        val dist = if (hit.type == ElemType.OBJECT_ARROW) {
                            val ep = objectEndpoints(hit, w, h, ppc)
                            hypot((ep[0] + ep[2]) * 0.5f - x, (ep[1] + ep[3]) * 0.5f - y)
                        } else {
                            hypot(hit.x * w - x, hit.y * h - y)
                        }
                        if (dist < 102f / viewScale.coerceAtLeast(0.5f)) {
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
                    // Empty space: pan infinite whiteboard!
                    panningBoard = true
                    lastPanX = event.x
                    lastPanY = event.y
                    return true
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
                    val nx = ((x + dragOffsetX) / w).coerceIn(-4.0f, 5.0f)
                    var ny = ((y + dragOffsetY) / h).coerceIn(-3.0f, 4.0f)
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
                } else if (mode == Mode.PLAYGROUND && panningBoard) {
                    viewPanX += event.x - lastPanX
                    viewPanY += event.y - lastPanY
                    lastPanX = event.x
                    lastPanY = event.y
                    invalidate()
                    return true
                } else if (mode == Mode.SOLVER && draggingSolverObj) {
                    updateSolverDrag(x, w)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                draggingId = -1
                panningBoard = false
                draggingSolverObj = false
                snappedAxis = false
                snappedGround = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
            }
        }
        return true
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
        canvas.save()
        if (mode == Mode.PLAYGROUND && (viewScale != 1f || viewPanX != 0f || viewPanY != 0f)) {
            canvas.translate(w * 0.5f + viewPanX, h * 0.5f + viewPanY)
            canvas.scale(viewScale, viewScale)
            canvas.translate(-w * 0.5f, -h * 0.5f)
        }
        val step = (min(w, h) / 10f).coerceAtLeast(36f)
        val worldL = if (mode == Mode.PLAYGROUND) (-w * 0.5f - viewPanX) / viewScale + w * 0.5f else 0f
        val worldR = if (mode == Mode.PLAYGROUND) (w * 0.5f - viewPanX) / viewScale + w * 0.5f else w
        val worldT = if (mode == Mode.PLAYGROUND) (-h * 0.5f - viewPanY) / viewScale + h * 0.5f else 0f
        val worldB = if (mode == Mode.PLAYGROUND) (h * 0.5f - viewPanY) / viewScale + h * 0.5f else h
        var gx = kotlin.math.floor(worldL / step) * step
        while (gx <= worldR) { canvas.drawLine(gx, worldT, gx, worldB, gridPaint); gx += step }
        var gy = kotlin.math.floor(worldT / step) * step
        while (gy <= worldB) { canvas.drawLine(worldL, gy, worldR, gy, gridPaint); gy += step }
        when (mode) {
            Mode.PLAYGROUND -> drawPlayground(canvas, w, h)
            Mode.REFRACTION -> drawRefraction(canvas, w, h)
            Mode.PRISM -> drawPrismMode(canvas, w, h)
            Mode.SOLVER -> drawSolverMode(canvas, w, h)
        }
        canvas.restore()
    }

    /** Generalized 2D sharp arrow from (x1, y1) to (x2, y2) — supports rotated objects & images! */
    private fun drawSharpArrow2D(
        canvas: Canvas,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        w: Float, h: Float,
        color: Int,
        dashed: Boolean,
        labelBase: String,
        labelTip: String,
        alpha: Int = 255
    ) {
        val len = hypot(x2 - x1, y2 - y1)
        if (len < 4f) return
        val ux = (x2 - x1) / len
        val uy = (y2 - y1) / len
        val px = -uy; val py = ux

        val shaftPaint = if (dashed) arrowDashedPaint else arrowSolidPaint
        val oldAlpha = shaftPaint.alpha
        shaftPaint.color = color
        shaftPaint.alpha = alpha
        canvas.drawLine(x1, y1, x2, y2, shaftPaint)
        shaftPaint.alpha = oldAlpha

        val headH = min(19f, len * 0.45f)
        val headW = 9f
        val headPath = Path().apply {
            moveTo(x2, y2)
            lineTo(x2 - ux * headH + px * headW, y2 - uy * headH + py * headW)
            lineTo(x2 - ux * headH - px * headW, y2 - uy * headH - py * headW)
            close()
        }
        fillPaint.color = color
        fillPaint.alpha = alpha
        canvas.drawPath(headPath, fillPaint)
        fillPaint.alpha = 255

        val lPaint = smallTextPaint.apply {
            this.color = color
            this.alpha = alpha
            isFakeBoldText = true
        }
        drawClampedText(canvas, labelBase, x1 - ux * 16f - 8f, y1 - uy * 18f + 6f, w, h, lPaint)
        drawClampedText(canvas, labelTip, x2 + ux * 16f - 8f, y2 + uy * 18f + 6f, w, h, lPaint)
        lPaint.isFakeBoldText = false
        lPaint.alpha = 255
    }

    private fun drawRaySegment(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        color: Int, dashed: Boolean, alpha: Int = 255, showArrow: Boolean = !dashed
    ) {
        if (!dashed && alpha >= 200) {
            rayGlowPaint.color = Color.argb(48, Color.red(color), Color.green(color), Color.blue(color))
            canvas.drawLine(x1, y1, x2, y2, rayGlowPaint)
        }
        val p = if (dashed) rayDashedPaint else rayPaint
        p.color = color
        p.alpha = alpha
        canvas.drawLine(x1, y1, x2, y2, p)
        p.alpha = 255

        if (showArrow && !dashed) {
            val dx = x2 - x1; val dy = y2 - y1
            val len = hypot(dx, dy)
            if (len > 48f) {
                val ux = dx / len; val uy = dy / len
                val px = -uy; val py = ux
                val mx = x1 + dx * 0.50f
                val my = y1 + dy * 0.50f
                val ah = 10.5f; val aw = 5.6f
                val arrow = Path().apply {
                    moveTo(mx + ux * ah * 0.5f, my + uy * ah * 0.5f)
                    lineTo(mx - ux * ah * 0.5f + px * aw, my - uy * ah * 0.5f + py * aw)
                    lineTo(mx - ux * ah * 0.5f - px * aw, my - uy * ah * 0.5f - py * aw)
                    close()
                }
                fillPaint.color = color
                fillPaint.alpha = alpha
                canvas.drawPath(arrow, fillPaint)
                fillPaint.alpha = 255
            }
        }
    }

    private fun elementAxes(el: OpticsElement): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        val rad = Math.toRadians(el.angleDeg.toDouble())
        val tx = -sin(rad).toFloat()
        val ty = cos(rad).toFloat()
        val nx = cos(rad).toFloat()
        val ny = sin(rad).toFloat()
        return (tx to ty) to (nx to ny)
    }

    private fun findNearestHit(ray: Ray2D, w: Float, h: Float): HitInfo? {
        var best: HitInfo? = null
        val minDim = min(w, h)

        for (el in elements) {
            if (el.type == ElemType.OBJECT_ARROW || el.type == ElemType.EYE) continue
            val cx = el.x * w
            val cy = el.y * h

            if (el.type == ElemType.PRISM) {
                val verts = prismVertices(cx, cy, el.length * minDim, el.prismAngleDeg, el.angleDeg)
                for (i in 0..2) {
                    val p1 = verts[i]; val p2 = verts[(i + 1) % 3]
                    val res = intersectSegment(ray.ox, ray.oy, ray.dx, ray.dy, p1.x, p1.y, p2.x, p2.y)
                    if (res != null && res.first > 2.5f) {
                        val t = res.first
                        if (best == null || t < best.t) {
                            val ex = p2.x - p1.x; val ey = p2.y - p1.y
                            val len = hypot(ex, ey).coerceAtLeast(1f)
                            var enx = -ey / len; var eny = ex / len
                            val midX = (p1.x + p2.x) * 0.5f; val midY = (p1.y + p2.y) * 0.5f
                            if ((midX - cx) * enx + (midY - cy) * eny < 0f) { enx = -enx; eny = -eny }
                            best = HitInfo(t, ray.ox + ray.dx * t, ray.oy + ray.dy * t, el, enx, eny, 0f)
                        }
                    }
                }
            } else {
                if (el.id == ray.lastElemId) continue
                val half = el.length * minDim * 0.5f
                val (tang, norm) = elementAxes(el)
                val p1x = cx - tang.first * half; val p1y = cy - tang.second * half
                val p2x = cx + tang.first * half; val p2y = cy + tang.second * half
                val res = intersectSegment(ray.ox, ray.oy, ray.dx, ray.dy, p1x, p1y, p2x, p2y)
                if (res != null && res.first > 2.5f) {
                    val t = res.first
                    if (best == null || t < best.t) {
                        val hx = ray.ox + ray.dx * t; val hy = ray.oy + ray.dy * t
                        val localY = (hx - cx) * tang.first + (hy - cy) * tang.second
                        best = HitInfo(t, hx, hy, el, norm.first, norm.second, localY)
                    }
                }
            }
        }
        return best
    }

    private fun traceRayThroughSystem(
        canvas: Canvas,
        startRay: Ray2D,
        w: Float,
        h: Float,
        ppc: Float
    ): List<Pair<Ray2D, Boolean>> {
        val ray = startRay.copy()
        val maxLen = hypot(w, h) * 1.15f
        val maxBounces = 8
        val outgoingHistory = mutableListOf<Pair<Ray2D, Boolean>>()

        for (step in 0 until maxBounces) {
            val hit = findNearestHit(ray, w, h)
            if (hit == null) {
                drawRaySegment(canvas, ray.ox, ray.oy, ray.ox + ray.dx * maxLen, ray.oy + ray.dy * maxLen, ray.color, dashed = false)
                outgoingHistory.add(ray.copy() to false)
                break
            }

            drawRaySegment(canvas, ray.ox, ray.oy, hit.hx, hit.hy, ray.color, dashed = false)
            val el = hit.elem

            when (el.type) {
                ElemType.CONVEX_LENS, ElemType.CONCAVE_LENS -> {
                    val (tang, norm) = elementAxes(el)
                    val isConverging = el.type == ElemType.CONVEX_LENS
                    val fPx = (if (isConverging) el.focalCm else -el.focalCm) * ppc

                    var dn = ray.dx * norm.first + ray.dy * norm.second
                    val dt = ray.dx * tang.first + ray.dy * tang.second
                    val signN = if (dn >= 0f) 1f else -1f
                    dn = abs(dn).coerceAtLeast(0.12f)

                    val slopeIn = dt / dn
                    val slopeOut = slopeIn - (hit.localY / fPx)
                    val mag = hypot(1f, slopeOut).coerceAtLeast(1e-4f)
                    val newDn = (1f / mag) * signN
                    val newDt = slopeOut / mag

                    ray.ox = hit.hx; ray.oy = hit.hy
                    ray.dx = newDn * norm.first + newDt * tang.first
                    ray.dy = newDn * norm.second + newDt * tang.second
                    ray.lastElemId = el.id
                    ray.bounces++
                    outgoingHistory.add(ray.copy() to true)
                }

                ElemType.FLAT_MIRROR -> {
                    val dot = ray.dx * hit.nx + ray.dy * hit.ny
                    val rx = ray.dx - 2f * dot * hit.nx
                    val ry = ray.dy - 2f * dot * hit.ny
                    val mag = hypot(rx, ry).coerceAtLeast(1e-4f)
                    ray.ox = hit.hx; ray.oy = hit.hy
                    ray.dx = rx / mag; ray.dy = ry / mag
                    ray.lastElemId = el.id
                    ray.bounces++
                    outgoingHistory.add(ray.copy() to true)
                }

                ElemType.CONCAVE_MIRROR, ElemType.CONVEX_MIRROR -> {
                    val (tang, norm) = elementAxes(el)
                    val isConcave = el.type == ElemType.CONCAVE_MIRROR
                    val fPx = (if (isConcave) el.focalCm else -el.focalCm) * ppc

                    val dnRaw = ray.dx * norm.first + ray.dy * norm.second
                    val dtRaw = ray.dx * tang.first + ray.dy * tang.second
                    val outSignN = if (dnRaw >= 0f) -1f else 1f
                    val dnAbs = abs(dnRaw).coerceAtLeast(0.12f)

                    val slopeIn = dtRaw / dnAbs
                    val slopeOut = slopeIn - (hit.localY / fPx)
                    val mag = hypot(1f, slopeOut).coerceAtLeast(1e-4f)
                    val newDn = (1f / mag) * outSignN
                    val newDt = slopeOut / mag

                    ray.ox = hit.hx; ray.oy = hit.hy
                    ray.dx = newDn * norm.first + newDt * tang.first
                    ray.dy = newDn * norm.second + newDt * tang.second
                    ray.lastElemId = el.id
                    ray.bounces++
                    outgoingHistory.add(ray.copy() to true)
                }

                ElemType.PRISM -> {
                    val entering = (ray.dx * hit.nx + ray.dy * hit.ny) < 0f
                    val n1 = if (entering) 1.0f else el.ior
                    val n2 = if (entering) el.ior else 1.0f
                    val nx = if (entering) hit.nx else -hit.nx
                    val ny = if (entering) hit.ny else -hit.ny

                    val cosI = -(ray.dx * nx + ray.dy * ny).coerceIn(-1f, 1f)
                    val eta = n1 / n2
                    val k = 1f - eta * eta * (1f - cosI * cosI)

                    if (k < 0f) {
                        val dot = ray.dx * nx + ray.dy * ny
                        ray.dx -= 2f * dot * nx
                        ray.dy -= 2f * dot * ny
                    } else {
                        val cosT = sqrt(k)
                        ray.dx = eta * ray.dx + (eta * cosI - cosT) * nx
                        ray.dy = eta * ray.dy + (eta * cosI - cosT) * ny
                    }
                    val mag = hypot(ray.dx, ray.dy).coerceAtLeast(1e-4f)
                    ray.dx /= mag; ray.dy /= mag
                    ray.ox = hit.hx + ray.dx * 1.5f
                    ray.oy = hit.hy + ray.dy * 1.5f
                    ray.lastElemId = -1
                    ray.bounces++
                }
                else -> break
            }
        }
        return outgoingHistory
    }

    /** Exact paraxial cascade tracking `lastOptX` so virtual objects (d < 0) work through multiple lenses! */
    private fun computeImageCascadeDir(
        obj: OpticsElement,
        initDir: Float,
        sideLabel: String,
        w: Float,
        h: Float,
        ppc: Float
    ): List<ImageStage> {
        val stages = mutableListOf<ImageStage>()
        val ep = objectEndpoints(obj, w, h, ppc)
        var curBaseX = ep[0]
        var curBaseY = ep[1]
        var curTipX = ep[2]
        var curTipY = ep[3]
        var curHeightCm = obj.heightCm
        var lastOptX = curBaseX
        var lightDir = initDir
        val visited = mutableSetOf<Int>()

        val opticalElements = elements.filter {
            it.type == ElemType.CONVEX_LENS ||
                it.type == ElemType.CONCAVE_LENS ||
                it.type == ElemType.FLAT_MIRROR ||
                it.type == ElemType.CONCAVE_MIRROR ||
                it.type == ElemType.CONVEX_MIRROR
        }

        for (step in 1..6) {
            val candidates = opticalElements.filter { it.id !in visited }
            // Search relative to lastOptX (the previous lens/mirror plane), NOT curX!
            // That properly handles virtual objects formed behind the next lens.
            val nextEl = if (lightDir > 0f) {
                candidates.filter { it.x * w > lastOptX + 8f }.minByOrNull { it.x }
            } else {
                candidates.filter { it.x * w < lastOptX - 8f }.maxByOrNull { it.x }
            } ?: break

            visited.add(nextEl.id)
            val ex = nextEl.x * w
            val ey = nextEl.y * h
            val dPx = lightDir * (ex - curTipX)
            val dCm = dPx / ppc
            lastOptX = ex
            if (abs(dCm) < 0.35f) continue

            if (nextEl.type == ElemType.FLAT_MIRROR) {
                val imgBaseX = ex + (ex - curBaseX)
                val imgTipX = ex + (ex - curTipX)
                stages.add(
                    ImageStage(
                        index = step,
                        sideLabel = sideLabel,
                        elemType = nextEl.type,
                        objDistCm = dCm,
                        imgDistCm = -dCm,
                        focalCm = Float.POSITIVE_INFINITY,
                        x = imgBaseX,
                        baseY = curBaseY,
                        tipX = imgTipX,
                        tipY = curTipY,
                        heightCm = curHeightCm,
                        k = 1f,
                        isReal = dCm < 0f,
                        isFlatMirror = true
                    )
                )
                curBaseX = imgBaseX
                curTipX = imgTipX
                lightDir = -lightDir
            } else {
                val isLens = nextEl.type == ElemType.CONVEX_LENS || nextEl.type == ElemType.CONCAVE_LENS
                val isConverging = nextEl.type == ElemType.CONVEX_LENS || nextEl.type == ElemType.CONCAVE_MIRROR
                val fCm = if (isConverging) nextEl.focalCm else -nextEl.focalCm

                val denom = (1f / fCm) - (1f / dCm)
                if (abs(denom) < 0.006f) break // Image at infinity -> stop cascade!

                val dPrimeCm = 1f / denom
                if (abs(dPrimeCm) > 220f) break // Too far / essentially infinity -> don't draw bogus arrow!

                val k = -dPrimeCm / dCm
                val imgHcm = curHeightCm * k

                val imgBaseX = if (isLens) ex + lightDir * dPrimeCm * ppc else ex - lightDir * dPrimeCm * ppc
                val imgTipX = imgBaseX + (curTipX - curBaseX) * k
                val imgBaseY = ey + k * (curBaseY - ey)
                val imgTipY = ey + k * (curTipY - ey)
                val isReal = dPrimeCm > 0f

                stages.add(
                    ImageStage(
                        index = step,
                        sideLabel = sideLabel,
                        elemType = nextEl.type,
                        objDistCm = dCm,
                        imgDistCm = dPrimeCm,
                        focalCm = nextEl.focalCm,
                        x = imgBaseX,
                        baseY = imgBaseY,
                        tipX = imgTipX,
                        tipY = imgTipY,
                        heightCm = imgHcm,
                        k = k,
                        isReal = isReal
                    )
                )
                curBaseX = imgBaseX
                curTipX = imgTipX
                curBaseY = imgBaseY
                curTipY = imgTipY
                curHeightCm = imgHcm
                if (!isLens) lightDir = -lightDir
            }
        }
        return stages
    }

    private fun drawBranch(
        canvas: Canvas,
        obj: OpticsElement,
        target: OpticsElement,
        initDir: Float,
        sideLabel: String,
        w: Float,
        h: Float,
        ppc: Float,
        ray1Col: Int,
        ray2Col: Int
    ): List<ImageStage> {
        val ep = objectEndpoints(obj, w, h, ppc)
        val objTipX = ep[2]; val objTipY = ep[3]
        val tX = target.x * w; val tY = target.y * h

        val r1d = normalize(initDir, 0f)
        val r2d = normalize(tX - objTipX, tY - objTipY)

        val hist1 = traceRayThroughSystem(canvas, Ray2D(objTipX, objTipY, r1d.first, r1d.second, ray1Col), w, h, ppc)
        val hist2 = traceRayThroughSystem(canvas, Ray2D(objTipX, objTipY, r2d.first, r2d.second, ray2Col), w, h, ppc)

        val stages = computeImageCascadeDir(obj, initDir, sideLabel, w, h, ppc)

        for (st in stages) {
            if (!st.isReal && st.tipX in -w * 4f..w * 4f) {
                hist1.getOrNull((st.index - 1).coerceAtLeast(0))?.first?.let {
                    drawRaySegment(canvas, it.ox, it.oy, st.tipX, st.tipY, ray1Col, dashed = true, alpha = 185)
                }
                hist2.getOrNull((st.index - 1).coerceAtLeast(0))?.first?.let {
                    drawRaySegment(canvas, it.ox, it.oy, st.tipX, st.tipY, ray2Col, dashed = true, alpha = 185)
                }
            }
        }

        stages.forEachIndexed { idx, st ->
            val isFinal = idx == stages.lastIndex
            val col = if (isFinal) Color.parseColor("#10B981") else Color.parseColor("#34D399")
            val alpha = if (isFinal) 255 else 155
            val tag = if (stages.size == 1 && sideLabel.isEmpty()) "" else if (stages.size == 1) sideLabel else "$sideLabel${idx + 1}"
            if (st.x in -w * 4f..w * 4f && st.tipX in -w * 4f..w * 4f) {
                drawSharpArrow2D(
                    canvas,
                    st.x, st.baseY,
                    st.tipX, st.tipY,
                    w, h,
                    color = col,
                    dashed = !st.isReal,
                    labelBase = "A$tag'",
                    labelTip = "B$tag'",
                    alpha = alpha
                )
            }
        }
        return stages
    }

    private fun drawPlayground(canvas: Canvas, w: Float, h: Float) {
        val axisY = h * axisYNorm
        val groundY = h * groundYNorm
        val ppc = pxPerCm(w)

        val axisLeft = (-w * 0.5f - viewPanX) / viewScale + w * 0.5f - 200f
        val axisRight = (w * 0.5f - viewPanX) / viewScale + w * 0.5f + 200f
        val labelX = (-w * 0.5f - viewPanX) / viewScale + w * 0.5f + 12f
        if (showPrincipalAxis) {
            axisPaint.color = if (snappedAxis) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_tick)
            canvas.drawLine(axisLeft, axisY, axisRight, axisY, axisPaint)
            smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
            canvas.drawText(if (LangManager.isEnglish) "Axis" else "Trục chính", labelX, axisY - 10f, smallTextPaint)
        }
        if (showGround) {
            groundPaint.color = if (snappedGround) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_stroke)
            canvas.drawLine(axisLeft, groundY, axisRight, groundY, groundPaint)
            smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
            canvas.drawText(if (LangManager.isEnglish) "Ground" else "Mặt đất", labelX, groundY - 10f, smallTextPaint)
        }

        if (showFieldOfView) {
            val eye = elements.firstOrNull { it.type == ElemType.EYE }
            val mirror = elements.firstOrNull { it.type == ElemType.FLAT_MIRROR }
            if (eye != null && mirror != null) drawMirrorFieldOfView(canvas, w, h, eye, mirror)
        }

        val obj = elements.firstOrNull { it.type == ElemType.OBJECT_ARROW }
        val nonObjElements = elements.filter { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE }

        var readout = if (LangManager.isEnglish) "Tap \"+ Add\" or drag elements" else "Bấm \"+ Thêm\" hoặc kéo quang cụ"

        // Focal points F / F'
        for (el in nonObjElements) {
            if (el.type == ElemType.CONVEX_LENS ||
                el.type == ElemType.CONCAVE_LENS ||
                el.type == ElemType.CONCAVE_MIRROR ||
                el.type == ElemType.CONVEX_MIRROR
            ) {
                val ex = el.x * w; val ey = el.y * h
                val fPx = el.focalCm * ppc
                val (_, norm) = elementAxes(el)
                fillPaint.color = Color.parseColor("#EF4444")
                val f1x = ex - norm.first * fPx; val f1y = ey - norm.second * fPx
                val f2x = ex + norm.first * fPx; val f2y = ey + norm.second * fPx
                canvas.drawCircle(f1x, f1y, 5f, fillPaint)
                canvas.drawCircle(f2x, f2y, 5f, fillPaint)
                smallTextPaint.color = Color.parseColor("#EF4444")
                drawClampedText(canvas, "F", f1x - 6f, f1y + 24f, w, h, smallTextPaint)
                drawClampedText(canvas, "F'", f2x - 8f, f2y + 24f, w, h, smallTextPaint)
            }
        }

        if (obj != null && nonObjElements.isNotEmpty()) {
            val leftTarget = nonObjElements.filter { it.x < obj.x - 0.01f }.maxByOrNull { it.x }
            val rightTarget = nonObjElements.filter { it.x > obj.x + 0.01f }.minByOrNull { it.x }
            val bothSides = leftTarget != null && rightTarget != null

            val rightStages = if (rightTarget != null) {
                drawBranch(canvas, obj, rightTarget, +1f, if (bothSides) "P" else "", w, h, ppc, Color.parseColor("#F59E0B"), Color.parseColor("#06B6D4"))
            } else emptyList()

            val leftStages = if (leftTarget != null) {
                drawBranch(canvas, obj, leftTarget, -1f, if (bothSides) "T" else "", w, h, ppc, Color.parseColor("#EC4899"), Color.parseColor("#10B981"))
            } else emptyList()

            if (bothSides) {
                val ls = leftStages.lastOrNull()
                val rs = rightStages.lastOrNull()
                val lCm = if (leftTarget != null && rightTarget != null) {
                    abs(rightTarget.x - leftTarget.x) * w / ppc
                } else 0f
                val m = listOf(
                    ReadoutMetric("<i>O₁O₂ = L</i>", "%.1f cm".format(lCm), "#10B981"),
                    ReadoutMetric("<i>d</i><sub><small>1</small></sub>", ls?.let { "%.1f cm".format(it.objDistCm) } ?: "—", "#EC4899"),
                    ReadoutMetric("<i>d'</i><sub><small>1</small></sub>", ls?.let { "%.1f cm".format(it.imgDistCm) } ?: "∞", "#EC4899"),
                    ReadoutMetric("<i>d</i><sub><small>2</small></sub>", rs?.let { "%.1f cm".format(it.objDistCm) } ?: "—", "#06B6D4"),
                    ReadoutMetric("<i>d'</i><sub><small>2</small></sub>", rs?.let { "%.1f cm".format(it.imgDistCm) } ?: "∞", "#06B6D4")
                )
                val badge = if (LangManager.isEnglish) "Dual-side optics • L = %.1f cm".format(lCm) else "Hệ quang cụ hai phía • L = %.1f cm".format(lCm)
                onMetricsUpdated?.invoke(m, badge, "#10B981")
            } else {
                val stages = if (rightStages.isNotEmpty()) rightStages else leftStages
                val finalSt = stages.lastOrNull()
                if (finalSt != null) {
                    val nature = if (LangManager.isEnglish) {
                        "${if (finalSt.isReal) "Real image" else "Virtual image"} • ${if (finalSt.k < 0) "Inverted" else "Upright"}"
                    } else {
                        if (LangManager.isEnglish) "${if (finalSt.isReal) "Real image" else "Virtual image"} • ${if (finalSt.k < 0) "Inverted" else "Upright"}" else "${if (finalSt.isReal) "Ảnh thật" else "Ảnh ảo"} • ${if (finalSt.k < 0) "Ngược chiều" else "Cùng chiều"}"
                    }
                    val badgeColor = if (finalSt.isReal) "#10B981" else "#34D399"
                    val m = if (stages.size >= 2) {
                        val st1 = stages[0]
                        val st2 = stages[1]
                        val dirSign = if (rightStages.isNotEmpty()) 1f else -1f
                        val sortedOpt = nonObjElements
                            .filter { it.type != ElemType.EYE && it.type != ElemType.PRISM }
                            .filter { if (dirSign > 0f) it.x > obj.x + 0.005f else it.x < obj.x - 0.005f }
                            .sortedBy { abs(it.x - obj.x) }
                        val lCm = if (sortedOpt.size >= 2) abs(sortedOpt[1].x - sortedOpt[0].x) * w / ppc else 0f
                        listOf(
                            ReadoutMetric("<i>O₁O₂ = L</i>", "%.1f cm".format(lCm), "#10B981"),
                            ReadoutMetric("<i>d</i><sub><small>1</small></sub>", "%.1f cm".format(st1.objDistCm), "#F59E0B"),
                            ReadoutMetric("<i>d'</i><sub><small>1</small></sub>", "%.1f cm".format(st1.imgDistCm), "#EC4899"),
                            ReadoutMetric("<i>d</i><sub><small>2</small></sub>", "%.1f cm".format(st2.objDistCm), "#06B6D4"),
                            ReadoutMetric("<i>d'</i><sub><small>2</small></sub>", "%.1f cm".format(st2.imgDistCm), "#34D399"),
                            ReadoutMetric("<i>k</i>", "%.2f".format(finalSt.k), "#10B981")
                        )
                    } else if (finalSt.isFlatMirror) {
                        listOf(
                            ReadoutMetric("<i>d</i>", "%.1f cm".format(finalSt.objDistCm), "#F59E0B"),
                            ReadoutMetric("<i>d'</i>", "%.1f cm".format(finalSt.imgDistCm), "#34D399"),
                            ReadoutMetric("<i>h</i>", "%.1f cm".format(finalSt.heightCm), "#06B6D4"),
                            ReadoutMetric("<i>k</i>", "1.00", "#10B981")
                        )
                    } else {
                        listOf(
                            ReadoutMetric("<i>d</i>", "%.1f cm".format(finalSt.objDistCm), "#F59E0B"),
                            ReadoutMetric("<i>d'</i>", "%.1f cm".format(finalSt.imgDistCm), "#34D399"),
                            ReadoutMetric("<i>f</i>", "%.1f cm".format(finalSt.focalCm), "#EF4444"),
                            ReadoutMetric("<i>k</i>", "%.2f".format(finalSt.k), "#06B6D4")
                        )
                    }
                    val prefix = if (stages.size > 1) (if (LangManager.isEnglish) "System (${stages.size}) • " else "Hệ ${stages.size} quang cụ • ") else ""
                    onMetricsUpdated?.invoke(m, prefix + nature, badgeColor)
                } else {
                    val msg = if (nonObjElements.any { it.type == ElemType.PRISM }) {
                        if (LangManager.isEnglish) "Rays refracted through prism" else "Tia sáng khúc xạ qua lăng kính"
                    } else {
                        if (LangManager.isEnglish) "No image / at ∞" else "Không tạo ảnh / ảnh ở ∞"
                    }
                    onMetricsUpdated?.invoke(emptyList(), msg, "#94A3B8")
                }
            }
        } else if (obj != null) {
            onMetricsUpdated?.invoke(
                listOf(ReadoutMetric("<i>h</i>", "%.1f cm".format(obj.heightCm), "#F59E0B")),
                if (LangManager.isEnglish) "Add a lens, mirror or prism" else "Thêm thấu kính, gương hoặc lăng kính",
                "#94A3B8"
            )
        } else {
            onMetricsUpdated?.invoke(emptyList(), readout, "#94A3B8")
        }

        for (el in elements) {
            drawElement(canvas, w, h, el, el.id == selectedId, ppc)
        }
    }

    private fun normalize(x: Float, y: Float): Pair<Float, Float> {
        val m = hypot(x, y).coerceAtLeast(1e-5f)
        return (x / m) to (y / m)
    }

    private fun drawMirrorFieldOfView(
        canvas: Canvas, w: Float, h: Float,
        eye: OpticsElement, mirror: OpticsElement
    ) {
        val ex = eye.x * w; val ey = eye.y * h
        val mx = mirror.x * w; val my = mirror.y * h
        val half = mirror.length * min(w, h) * 0.5f
        val (tang, norm) = elementAxes(mirror)
        val p1x = mx - tang.first * half; val p1y = my - tang.second * half
        val p2x = mx + tang.first * half; val p2y = my + tang.second * half

        var nx = norm.first; var ny = norm.second
        if ((ex - mx) * nx + (ey - my) * ny < 0f) { nx = -nx; ny = -ny }
        val dist = (ex - mx) * nx + (ey - my) * ny
        val imgX = ex - 2f * dist * nx
        val imgY = ey - 2f * dist * ny

        fun extend(ax: Float, ay: Float, bx: Float, by: Float): Pair<Float, Float> {
            val d = hypot(bx - ax, by - ay).coerceAtLeast(1f)
            return (bx + ((bx - ax) / d) * w * 1.1f) to (by + ((by - ay) / d) * w * 1.1f)
        }
        val (e1x, e1y) = extend(imgX, imgY, p1x, p1y)
        val (e2x, e2y) = extend(imgX, imgY, p2x, p2y)

        val cone = Path().apply {
            moveTo(p1x, p1y); lineTo(e1x, e1y); lineTo(e2x, e2y); lineTo(p2x, p2y); close()
        }
        canvas.drawPath(cone, fovPaint)
        drawRaySegment(canvas, imgX, imgY, p1x, p1y, Color.parseColor("#10B981"), true)
        drawRaySegment(canvas, imgX, imgY, p2x, p2y, Color.parseColor("#10B981"), true)
        drawRaySegment(canvas, p1x, p1y, e1x, e1y, Color.parseColor("#10B981"), true)
        drawRaySegment(canvas, p2x, p2y, e2x, e2y, Color.parseColor("#10B981"), true)
        fillPaint.color = Color.parseColor("#10B981")
        canvas.drawCircle(imgX, imgY, 6f, fillPaint)
    }

    private fun prismVertices(cx: Float, cy: Float, size: Float, apexDeg: Float, rotDeg: Float): Array<PointF> {
        val hTri = size * 0.68f
        val halfBase = hTri * tan(Math.toRadians((apexDeg / 2f).coerceIn(10f, 50f).toDouble())).toFloat()
        val raw = arrayOf(
            PointF(0f, -hTri * 0.56f),
            PointF(-halfBase, hTri * 0.44f),
            PointF(halfBase, hTri * 0.44f)
        )
        val r = Math.toRadians(rotDeg.toDouble())
        val cr = cos(r).toFloat(); val sr = sin(r).toFloat()
        return Array(3) { i ->
            val p = raw[i]
            PointF(cx + p.x * cr - p.y * sr, cy + p.x * sr + p.y * cr)
        }
    }

    private fun drawBadge(canvas: Canvas, text: String, cx: Float, cy: Float, w: Float, h: Float, bgColor: Int) {
        smallTextPaint.isFakeBoldText = true
        smallTextPaint.color = Color.WHITE
        val tw = smallTextPaint.measureText(text)
        val bw = tw + 14f
        val bh = 25f
        val left = (cx - bw * 0.5f).coerceIn(6f, (w - bw - 6f).coerceAtLeast(6f))
        val top = (cy - bh * 0.5f).coerceIn(6f, (h - bh - 6f).coerceAtLeast(6f))
        fillPaint.color = bgColor
        canvas.drawRoundRect(RectF(left, top, left + bw, top + bh), 8f, 8f, fillPaint)
        canvas.drawText(text, left + 7f, top + 18f, smallTextPaint)
        smallTextPaint.isFakeBoldText = false
    }

    private fun drawElement(canvas: Canvas, w: Float, h: Float, el: OpticsElement, selected: Boolean, ppc: Float) {
        val cx = el.x * w; val cy = el.y * h
        val half = el.length * min(w, h) * 0.5f
        val isSnapped = (showPrincipalAxis && abs(el.y - axisYNorm) < 0.005f) ||
            (showGround && abs(el.y - groundYNorm) < 0.005f)

        when (el.type) {
            ElemType.OBJECT_ARROW -> {
                val ep = objectEndpoints(el, w, h, ppc)
                if (selected) {
                    val left = min(ep[0], ep[2]) - 18f
                    val right = max(ep[0], ep[2]) + 18f
                    val top = min(ep[1], ep[3]) - 14f
                    val bot = max(ep[1], ep[3]) + 14f
                    canvas.drawRoundRect(RectF(left, top, right, bot), 10f, 10f, selectBoxPaint)
                }
                drawSharpArrow2D(canvas, ep[0], ep[1], ep[2], ep[3], w, h, Color.parseColor("#F59E0B"), dashed = false, "A", "B")
                if (isSnapped) {
                    fillPaint.color = Color.parseColor("#10B981")
                    canvas.drawCircle(ep[0], ep[1], 6f, fillPaint)
                }
            }
            ElemType.EYE -> {
                if (selected) canvas.drawCircle(cx, cy, 34f, selectBoxPaint)
                elementPaint.color = Color.parseColor("#10B981")
                canvas.drawOval(cx - 22f, cy - 13f, cx + 22f, cy + 13f, elementPaint)
                fillPaint.color = Color.parseColor("#10B981")
                canvas.drawCircle(cx, cy, 6f, fillPaint)
                smallTextPaint.color = Color.parseColor("#10B981")
                drawClampedText(canvas, if (LangManager.isEnglish) "Eye" else "Mắt", cx - 16f, cy - 20f, w, h, smallTextPaint)
            }
            ElemType.PRISM -> {
                val verts = prismVertices(cx, cy, el.length * min(w, h), el.prismAngleDeg, el.angleDeg)
                val path = Path().apply {
                    moveTo(verts[0].x, verts[0].y); lineTo(verts[1].x, verts[1].y); lineTo(verts[2].x, verts[2].y); close()
                }
                canvas.drawPath(path, prismFillPaint)
                elementPaint.color = if (selected) Color.parseColor("#10B981") else Color.parseColor("#06B6D4")
                canvas.drawPath(path, elementPaint)
                if (selected) drawBadge(canvas, if (LangManager.isEnglish) "Prism" else "LK", cx, verts[0].y - 18f, w, h, Color.parseColor("#10B981"))
                if (isSnapped) {
                    fillPaint.color = Color.parseColor("#10B981")
                    canvas.drawCircle(cx, cy, 6f, fillPaint)
                }
            }
            else -> {
                if (selected) {
                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(el.angleDeg)
                    canvas.drawRoundRect(RectF(-28f, -half - 18f, 28f, half + 18f), 12f, 12f, selectBoxPaint)
                    canvas.restore()
                }
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(el.angleDeg)
                when (el.type) {
                    ElemType.CONVEX_LENS -> {
                        elementPaint.color = Color.parseColor("#06B6D4")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        canvas.drawLine(-11f, -half + 16f, 0f, -half, elementPaint)
                        canvas.drawLine(11f, -half + 16f, 0f, -half, elementPaint)
                        canvas.drawLine(-11f, half - 16f, 0f, half, elementPaint)
                        canvas.drawLine(11f, half - 16f, 0f, half, elementPaint)
                    }
                    ElemType.CONCAVE_LENS -> {
                        elementPaint.color = Color.parseColor("#3B82F6")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        canvas.drawLine(-11f, -half - 12f, 0f, -half + 2f, elementPaint)
                        canvas.drawLine(11f, -half - 12f, 0f, -half + 2f, elementPaint)
                        canvas.drawLine(-11f, half + 12f, 0f, half - 2f, elementPaint)
                        canvas.drawLine(11f, half + 12f, 0f, half - 2f, elementPaint)
                    }
                    ElemType.FLAT_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        val hatch = Paint(elementPaint).apply { strokeWidth = 2.4f }
                        var hy = -half + 10f
                        while (hy < half) {
                            canvas.drawLine(0f, hy, 12f, hy + 10f, hatch)
                            hy += 18f
                        }
                    }
                    ElemType.CONCAVE_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        canvas.drawArc(RectF(-34f, -half, 18f, half), -75f, 150f, false, elementPaint)
                        val hatch = Paint(elementPaint).apply { strokeWidth = 2.2f }
                        for (i in -3..3) {
                            val yOff = i * (half * 0.24f)
                            canvas.drawLine(10f, yOff, 20f, yOff + 8f, hatch)
                        }
                    }
                    ElemType.CONVEX_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        canvas.drawArc(RectF(-18f, -half, 34f, half), 105f, 150f, false, elementPaint)
                        val hatch = Paint(elementPaint).apply { strokeWidth = 2.2f }
                        for (i in -3..3) {
                            val yOff = i * (half * 0.24f)
                            canvas.drawLine(-10f, yOff, -20f, yOff + 8f, hatch)
                        }
                    }
                    else -> Unit
                }
                canvas.restore()

                if (selected) {
                    val sym = when (el.type) {
                        ElemType.CONVEX_LENS -> if (LangManager.isEnglish) "Cv ↑↓" else "TK HT ↑↓"
                        ElemType.CONCAVE_LENS -> if (LangManager.isEnglish) "Cc ∨∧" else "TK PK ∨∧"
                        ElemType.FLAT_MIRROR -> if (LangManager.isEnglish) "Flat" else "GP"
                        ElemType.CONCAVE_MIRROR -> if (LangManager.isEnglish) "Cc.M" else "G.lõm"
                        ElemType.CONVEX_MIRROR -> if (LangManager.isEnglish) "Cv.M" else "G.lồi"
                        else -> ""
                    }
                    drawBadge(canvas, sym, cx, cy - half - 22f, w, h, Color.parseColor("#10B981"))
                }
                if (isSnapped) {
                    fillPaint.color = Color.parseColor("#10B981")
                    canvas.drawCircle(cx, cy, 6f, fillPaint)
                }
                smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
                drawClampedText(canvas, "O", cx + 8f, cy + 24f, w, h, smallTextPaint)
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
        canvas.drawLine(midX, 18f, midX, h - 16f, normalPaint)

        // Normal label N
        smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        drawClampedText(canvas, "N", midX + 8f, 34f, w, h, smallTextPaint)
        drawClampedText(canvas, "N'", midX + 8f, h - 16f, w, h, smallTextPaint)

        // Subtle right-angle marker at normal intersection
        val sq = 12f
        val sqPaint = Paint(normalPaint).apply { pathEffect = null; strokeWidth = 1.6f }
        canvas.drawLine(midX + sq, midY, midX + sq, midY - sq, sqPaint)
        canvas.drawLine(midX, midY - sq, midX + sq, midY - sq, sqPaint)

        drawMetricChip(canvas, "n₁ = %.2f".format(refN1), 66f, midY - 24f, w, h, Color.parseColor("#06B6D4"))
        drawMetricChip(canvas, "n₂ = %.2f".format(refN2), 66f, midY + 26f, w, h, Color.parseColor("#38BDF8"))

        val iRad = Math.toRadians(refIncidenceDeg.toDouble())
        val sinR = (refN1 / refN2) * sin(iRad)
        val isTIR = sinR > 1.0
        val rRad = if (isTIR) 0.0 else asin(sinR)
        val rDeg = Math.toDegrees(rRad)

        val scale = (min(w, h) * 0.38f) / max(refSourceHeight, refDepth).coerceAtLeast(1f)
        val srcX = midX - (tan(iRad) * refSourceHeight * scale).toFloat().coerceIn(-w * 0.44f, w * 0.44f)
        val srcY = (midY - refSourceHeight * scale).coerceAtLeast(24f)

        if (refSourceKind == SourceKind.BEAM) {
            for (off in listOf(-24f, 0f, 24f)) drawRaySegment(canvas, srcX + off, srcY, midX + off, midY, Color.parseColor("#F59E0B"), false)
        } else drawRaySegment(canvas, srcX, srcY, midX, midY, Color.parseColor("#F59E0B"), false)
        if (refSourceKind == SourceKind.POINT) {
            fillPaint.color = Color.parseColor("#F59E0B")
            canvas.drawCircle(srcX, srcY, 9f, fillPaint)
        }

        // Reflected ray
        drawRaySegment(canvas, midX, midY, midX + (midX - srcX), srcY, Color.parseColor("#EF4444"), true)

        // Filled angle sector + crisp chip for i
        val radArcI = 48f
        sectorPaint.color = Color.argb(46, 245, 158, 11)
        val rectI = RectF(midX - radArcI, midY - radArcI, midX + radArcI, midY + radArcI)
        canvas.drawArc(rectI, 270f - refIncidenceDeg, refIncidenceDeg, true, sectorPaint)
        arcPaint.color = Color.parseColor("#F59E0B")
        canvas.drawArc(rectI, 270f - refIncidenceDeg, refIncidenceDeg, false, arcPaint)
        drawMetricChip(canvas, "i = %.0f°".format(refIncidenceDeg), midX - 66f, midY - 58f, w, h, Color.parseColor("#F59E0B"))

        // Filled angle sector + chip for reflected i'
        val radArcIp = 40f
        sectorPaint.color = Color.argb(36, 239, 68, 68)
        val rectIp = RectF(midX - radArcIp, midY - radArcIp, midX + radArcIp, midY + radArcIp)
        canvas.drawArc(rectIp, 270f, refIncidenceDeg, true, sectorPaint)
        arcPaint.color = Color.parseColor("#EF4444")
        canvas.drawArc(rectIp, 270f, refIncidenceDeg, false, arcPaint)
        drawMetricChip(canvas, "i' = %.0f°".format(refIncidenceDeg), midX + 66f, midY - 58f, w, h, Color.parseColor("#EF4444"))

        val lenInc = hypot(refSourceHeight, (refSourceHeight * tan(iRad)).toFloat())
        if (isTIR) {
            val crit = Math.toDegrees(asin((refN2 / refN1).coerceIn(0f, 1f).toDouble()))
            onMetricsUpdated?.invoke(
                listOf(
                    ReadoutMetric("<i>i</i>", "%.0f°".format(refIncidenceDeg), "#F59E0B"),
                    ReadoutMetric("<i>i</i><sub><small>gh</small></sub>", "%.1f°".format(crit), "#EF4444"),
                    ReadoutMetric("<i>L</i><sub>1</sub>", "%.2f cm".format(lenInc), "#06B6D4")
                ),
                if (LangManager.isEnglish) "Total Internal Reflection!" else "Phản xạ toàn phần!",
                "#EF4444"
            )
        } else {
            val bottomY = (midY + refDepth * scale).coerceAtMost(h - 24f)
            val shadowX = (tan(rRad) * refDepth).toFloat()
            val endX = (midX + shadowX * scale).coerceAtMost(w - 18f)
            val lenRef = hypot(refDepth, shadowX)
            val apparentDepth = refDepth * (refN1 / refN2)
            if (refSourceKind == SourceKind.BEAM) {
                for (off in listOf(-24f, 0f, 24f)) {
                    drawRaySegment(canvas, midX + off, midY, (endX + off).coerceAtMost(w - 10f), bottomY, Color.parseColor("#10B981"), false)
                }
            } else drawRaySegment(canvas, midX, midY, endX, bottomY, Color.parseColor("#10B981"), false)

            // Filled angle sector + crisp chip for r
            val radArcR = 50f
            sectorPaint.color = Color.argb(46, 16, 185, 129)
            val rectR = RectF(midX - radArcR, midY - radArcR, midX + radArcR, midY + radArcR)
            canvas.drawArc(rectR, 90f - rDeg.toFloat(), rDeg.toFloat(), true, sectorPaint)
            arcPaint.color = Color.parseColor("#10B981")
            canvas.drawArc(rectR, 90f - rDeg.toFloat(), rDeg.toFloat(), false, arcPaint)
            drawMetricChip(canvas, "r = %.1f°".format(rDeg), midX + 68f, midY + 62f, w, h, Color.parseColor("#10B981"))

            // Shadow bar & sleek chip
            canvas.drawLine(midX, bottomY, endX, bottomY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981"); strokeWidth = 8f; strokeCap = Paint.Cap.ROUND
            })
            drawMetricChip(
                canvas,
                (if (LangManager.isEnglish) "Shadow %.2f cm" else "Bóng %.2f cm").format(shadowX),
                (midX + endX) * 0.5f, (bottomY + 26f).coerceAtMost(h - 18f), w, h, Color.parseColor("#34D399")
            )

            onMetricsUpdated?.invoke(
                listOf(
                    ReadoutMetric("<i>i</i>", "%.0f°".format(refIncidenceDeg), "#F59E0B"),
                    ReadoutMetric("<i>r</i>", "%.1f°".format(rDeg), "#10B981"),
                    ReadoutMetric(if (LangManager.isEnglish) "<i>Shadow</i>" else "<i>Bóng</i>", "%.2f cm".format(shadowX), "#34D399"),
                    ReadoutMetric("<i>L</i><sub>1</sub>", "%.2f cm".format(lenInc), "#F59E0B"),
                    ReadoutMetric("<i>L</i><sub>2</sub>", "%.2f cm".format(lenRef), "#10B981"),
                    ReadoutMetric("<i>d'</i>", "%.2f cm".format(apparentDepth), "#06B6D4")
                ),
                if (LangManager.isEnglish) "Snell's law: n₁ sin i = n₂ sin r" else "Định luật Snell: n₁ sin i = n₂ sin r",
                "#06B6D4"
            )
        }
    }

    private fun drawPrismMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.50f
        val cy = h * 0.58f
        val size = min(w, h) * 0.62f
        val verts = prismVertices(cx, cy, size, prismApexDeg, 0f)
        val top = verts[0]; val leftV = verts[1]; val rightV = verts[2]

        val path = Path().apply {
            moveTo(top.x, top.y); lineTo(leftV.x, leftV.y); lineTo(rightV.x, rightV.y); close()
        }
        canvas.drawPath(path, prismFillPaint)
        elementPaint.color = Color.parseColor("#06B6D4")
        canvas.drawPath(path, elementPaint)

        drawMetricChip(canvas, "A = %.0f°".format(prismApexDeg), top.x, top.y - 24f, w, h, Color.parseColor("#06B6D4"))

        val ix = (top.x + leftV.x) * 0.5f
        val iy = (top.y + leftV.y) * 0.5f

        val ldx = leftV.x - top.x; val ldy = leftV.y - top.y
        val lLen = hypot(ldx, ldy).coerceAtLeast(1f)
        var n1x = -ldy / lLen; var n1y = ldx / lLen
        if ((ix - cx) * n1x + (iy - cy) * n1y < 0f) { n1x = -n1x; n1y = -n1y }

        val normLen = 58f
        canvas.drawLine(ix - n1x * normLen, iy - n1y * normLen, ix + n1x * normLen, iy + n1y * normLen, normalPaint)
        smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        drawClampedText(canvas, "N₁", ix + n1x * (normLen + 8f) - 10f, iy + n1y * (normLen + 8f) + 6f, w, h, smallTextPaint)

        val n1InAng = atan2(-n1y.toDouble(), -n1x.toDouble())
        val i1Rad = Math.toRadians(prismIncidenceDeg.toDouble())
        val rayInAng = n1InAng - i1Rad
        val inDx = cos(rayInAng).toFloat()
        val inDy = sin(rayInAng).toFloat()
        val inLen = w * 0.36f
        val srcX = (ix - inDx * inLen).coerceIn(10f, w - 10f)
        val srcY = (iy - inDy * inLen).coerceIn(16f, h - 16f)
        drawRaySegment(canvas, srcX, srcY, ix, iy, if (prismDisperse) ContextCompat.getColor(context, R.color.canvas_text) else Color.parseColor("#F59E0B"), false)
        drawMetricChip(canvas, "i₁ = %.0f°".format(prismIncidenceDeg), (srcX + ix) * 0.5f - 8f, (srcY + iy) * 0.5f - 28f, w, h, Color.parseColor("#F59E0B"))

        drawRaySegment(canvas, ix, iy, ix + inDx * w * 0.40f, iy + inDy * w * 0.40f, ContextCompat.getColor(context, R.color.canvas_tick), true, alpha = 150)

        val rdx = rightV.x - top.x; val rdy = rightV.y - top.y
        val rLen = hypot(rdx, rdy).coerceAtLeast(1f)
        var n2x = -rdy / rLen; var n2y = rdx / rLen
        val rMidX = (top.x + rightV.x) * 0.5f; val rMidY = (top.y + rightV.y) * 0.5f
        if ((rMidX - cx) * n2x + (rMidY - cy) * n2y < 0f) { n2x = -n2x; n2y = -n2y }

        val bands = if (prismDisperse) {
            listOf(
                Color.parseColor("#EF4444") to -0.040f,
                Color.parseColor("#F97316") to -0.022f,
                Color.parseColor("#EAB308") to -0.008f,
                Color.parseColor("#10B981") to 0.005f,
                Color.parseColor("#3B82F6") to 0.022f,
                Color.parseColor("#10B981") to 0.042f
            )
        } else {
            listOf(Color.parseColor("#F59E0B") to 0f)
        }

        var metricsList: List<ReadoutMetric> = emptyList()
        var badgeText = "A = %.0f° • n = %.2f".format(prismApexDeg, prismIor)
        var badgeCol = "#06B6D4"
        for ((idx, pair) in bands.withIndex()) {
            val (col, dn) = pair
            val n = (prismIor + dn).coerceIn(1.1f, 2.4f)
            val cosI1 = -(inDx * n1x + inDy * n1y).coerceIn(-1f, 1f)
            val eta1 = 1f / n
            val k1 = 1f - eta1 * eta1 * (1f - cosI1 * cosI1)
            val cosT1 = sqrt(k1.coerceAtLeast(0f))
            var gDx = eta1 * inDx + (eta1 * cosI1 - cosT1) * n1x
            var gDy = eta1 * inDy + (eta1 * cosI1 - cosT1) * n1y
            val gm = hypot(gDx, gDy).coerceAtLeast(1e-5f)
            gDx /= gm; gDy /= gm

            val r1Deg = Math.toDegrees(asin((sin(i1Rad) / n).coerceIn(-1.0, 1.0)))

            val hitRight = intersectSegment(ix, iy, gDx, gDy, top.x, top.y, rightV.x, rightV.y)
            val hitBase = intersectSegment(ix, iy, gDx, gDy, leftV.x, leftV.y, rightV.x, rightV.y)

            val useRight = hitRight != null && (hitBase == null || hitRight.first <= hitBase.first)
            val hit = if (useRight) hitRight else hitBase
            if (hit == null) continue

            val jx = ix + gDx * hit.first
            val jy = iy + gDy * hit.first
            drawRaySegment(canvas, ix, iy, jx, jy, col, false)

            if (idx == bands.size / 2) {
                val enX = if (useRight) n2x else 0f
                val enY = if (useRight) n2y else 1f
                canvas.drawLine(jx - enX * 48f, jy - enY * 48f, jx + enX * 48f, jy + enY * 48f, normalPaint)
                smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
                drawClampedText(canvas, "N₂", jx + enX * 56f - 10f, jy + enY * 56f + 6f, w, h, smallTextPaint)
            }

            val exNx = if (useRight) -n2x else 0f
            val exNy = if (useRight) -n2y else -1f
            val cosI2 = -(gDx * exNx + gDy * exNy).coerceIn(-1f, 1f)
            val eta2 = n
            val k2 = 1f - eta2 * eta2 * (1f - cosI2 * cosI2)
            val r2Deg = Math.toDegrees(acos(cosI2.coerceIn(0f, 1f).toDouble()))

            if (k2 < 0f) {
                val dot = gDx * exNx + gDy * exNy
                val rfX = gDx - 2f * dot * exNx
                val rfY = gDy - 2f * dot * exNy
                val baseY = leftV.y
                val hitBase = rfY > 1e-4f && (baseY - jy) > 0f
                val tBase = if (hitBase) (baseY - jy) / rfY else size * 0.65f
                val bx = jx + rfX * tBase
                val by = if (hitBase) baseY else jy + rfY * tBase

                if (hitBase && bx in (leftV.x - 2f)..(rightV.x + 2f)) {
                    // Internal ray hitting bottom base
                    drawRaySegment(canvas, jx, jy, bx, by, col, false)
                    // Vertical normal N3 at bottom face
                    canvas.drawLine(bx, by - 46f, bx, by + 46f, normalPaint)
                    if (idx == bands.size / 2) {
                        smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
                        drawClampedText(canvas, "N₃", bx + 8f, by + 40f, w, h, smallTextPaint)
                    }
                    // Snell's Law at bottom face (glass n -> air 1)
                    val cosI3 = abs(rfY).coerceIn(0f, 1f)
                    val i3Rad = acos(cosI3.toDouble())
                    val i3Deg = Math.toDegrees(i3Rad)
                    val sinR3 = n * sin(i3Rad)
                    if (sinR3 < 1.0) {
                        val r3Rad = asin(sinR3)
                        val r3Deg = Math.toDegrees(r3Rad)
                        val signX = if (rfX >= 0f) 1f else -1f
                        val outBx = signX * sin(r3Rad).toFloat()
                        val outBy = cos(r3Rad).toFloat()
                        val outLen = h * 0.36f
                        drawRaySegment(canvas, bx, by, bx + outBx * outLen, by + outBy * outLen, col, false)
                        if (idx == bands.size / 2) {
                            drawMetricChip(canvas, "r₃=%.1f°".format(i3Deg), bx - 36f, by - 14f, w, h, Color.parseColor("#8B5CF6"))
                            drawMetricChip(canvas, "i₃=%.1f°".format(r3Deg), bx + outBx * 44f + 26f, by + outBy * 44f + 6f, w, h, Color.parseColor("#10B981"))
                            metricsList = listOf(
                                ReadoutMetric("<i>i</i><sub>1</sub>", "%.0f°".format(prismIncidenceDeg), "#F59E0B"),
                                ReadoutMetric("<i>r</i><sub>1</sub>", "%.1f°".format(r1Deg), "#06B6D4"),
                                ReadoutMetric("<i>r</i><sub>2</sub>", "%.1f°".format(r2Deg), "#EF4444"),
                                ReadoutMetric("<i>r</i><sub>2</sub>'", "%.1f°".format(r2Deg), "#EC4899"),
                                ReadoutMetric("<i>r</i><sub>3</sub>", "%.1f°".format(i3Deg), "#8B5CF6"),
                                ReadoutMetric("<i>i</i><sub>3</sub>", "%.1f°".format(r3Deg), "#10B981")
                            )
                            badgeText = if (LangManager.isEnglish) "TIR on side → Refracts out at base" else "PXTP mặt bên → Khúc xạ ló ra đáy"
                            badgeCol = "#F59E0B"
                        }
                    } else {
                        // TIR again at bottom base -> reflects upward inside prism
                        val upLen = size * 0.45f
                        drawRaySegment(canvas, bx, by, bx + rfX * upLen, by - rfY * upLen, col, false)
                        if (idx == bands.size / 2) {
                            drawMetricChip(canvas, "r₃=%.1f°".format(i3Deg), bx - 36f, by - 14f, w, h, Color.parseColor("#8B5CF6"))
                            metricsList = listOf(
                                ReadoutMetric("<i>i</i><sub>1</sub>", "%.0f°".format(prismIncidenceDeg), "#F59E0B"),
                                ReadoutMetric("<i>r</i><sub>1</sub>", "%.1f°".format(r1Deg), "#06B6D4"),
                                ReadoutMetric("<i>r</i><sub>2</sub>", "%.1f°".format(r2Deg), "#EF4444"),
                                ReadoutMetric("<i>r</i><sub>2</sub>'", "%.1f°".format(r2Deg), "#EC4899"),
                                ReadoutMetric("<i>r</i><sub>3</sub>", "%.1f°".format(i3Deg), "#8B5CF6"),
                                ReadoutMetric("<i>i</i><sub>3</sub>", if (LangManager.isEnglish) "TIR" else "PXTP", "#EF4444")
                            )
                            badgeText = if (LangManager.isEnglish) "Double TIR (side & base)!" else "PXTP kép (mặt bên & mặt đáy)!"
                            badgeCol = "#EF4444"
                        }
                    }
                } else {
                    drawRaySegment(canvas, jx, jy, jx + rfX * size * 0.65f, jy + rfY * size * 0.65f, col, false)
                    if (idx == bands.size / 2) {
                        metricsList = listOf(
                            ReadoutMetric("<i>i</i><sub>1</sub>", "%.0f°".format(prismIncidenceDeg), "#F59E0B"),
                            ReadoutMetric("<i>r</i><sub>1</sub>", "%.1f°".format(r1Deg), "#06B6D4"),
                            ReadoutMetric("<i>r</i><sub>2</sub>", "%.1f°".format(r2Deg), "#EF4444"),
                            ReadoutMetric("<i>r</i><sub>2</sub>'", "%.1f°".format(r2Deg), "#EC4899")
                        )
                        badgeText = if (LangManager.isEnglish) "TIR on exit face!" else "Phản xạ toàn phần mặt bên!"
                        badgeCol = "#EF4444"
                    }
                }
            } else {
                val cosT2 = sqrt(k2)
                var outDx = eta2 * gDx + (eta2 * cosI2 - cosT2) * exNx
                var outDy = eta2 * gDy + (eta2 * cosI2 - cosT2) * exNy
                val om = hypot(outDx, outDy).coerceAtLeast(1e-5f)
                outDx /= om; outDy /= om
                val outLen = w * 0.42f
                val endX = jx + outDx * outLen
                val endY = jy + outDy * outLen
                drawRaySegment(canvas, jx, jy, endX, endY, col, false)

                if (idx == bands.size / 2) {
                    val i2Deg = Math.toDegrees(acos(cosT2.coerceIn(0f, 1f).toDouble()))
                    val dDeg = if (useRight) prismIncidenceDeg + i2Deg - prismApexDeg else {
                        Math.toDegrees(abs(atan2(outDy.toDouble(), outDx.toDouble()) - atan2(inDy.toDouble(), inDx.toDouble())))
                    }
                    drawMetricChip(canvas, "D = %.1f°".format(dDeg), jx + 42f, jy - 46f, w, h, Color.parseColor("#34D399"))
                    drawMetricChip(canvas, "i₂ = %.1f°".format(i2Deg), (jx + min(endX, w - 12f)) * 0.5f + 6f, (jy + min(endY, h - 12f)) * 0.5f + 56f, w, h, col)
                    metricsList = listOf(
                        ReadoutMetric("<i>r</i><sub>1</sub>", "%.1f°".format(r1Deg), "#06B6D4"),
                        ReadoutMetric("<i>r</i><sub>2</sub>", "%.1f°".format(r2Deg), "#10B981"),
                        ReadoutMetric("<i>i</i><sub>2</sub>", "%.1f°".format(i2Deg), "#F59E0B"),
                        ReadoutMetric("<i>D</i>", "%.1f°".format(dDeg), "#34D399")
                    )
                    badgeText = "A = %.0f° • i₁ = %.0f° • n = %.2f".format(prismApexDeg, prismIncidenceDeg, prismIor)
                    badgeCol = "#06B6D4"
                }
            }
        }
        onMetricsUpdated?.invoke(metricsList, badgeText, badgeCol)
    }

    private fun intersectSegment(ox: Float, oy: Float, dx: Float, dy: Float, x1: Float, y1: Float, x2: Float, y2: Float): Pair<Float, Float>? {
        val sx = x2 - x1; val sy = y2 - y1
        val denom = dx * sy - dy * sx
        if (abs(denom) < 1e-5f) return null
        val t = ((x1 - ox) * sy - (y1 - oy) * sx) / denom
        val u = ((x1 - ox) * dy - (y1 - oy) * dx) / denom
        if (t > 1.5f && u in 0f..1f) return t to u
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

        if (solverType == SolverType.CONVEX_LENS) {
            canvas.drawLine(cx - 10f, cy - halfLen + 15f, cx, cy - halfLen, elementPaint)
            canvas.drawLine(cx + 10f, cy - halfLen + 15f, cx, cy - halfLen, elementPaint)
            canvas.drawLine(cx - 10f, cy + halfLen - 15f, cx, cy + halfLen, elementPaint)
            canvas.drawLine(cx + 10f, cy + halfLen - 15f, cx, cy + halfLen, elementPaint)
        } else if (solverType == SolverType.CONCAVE_LENS) {
            canvas.drawLine(cx - 10f, cy - halfLen - 10f, cx, cy - halfLen + 2f, elementPaint)
            canvas.drawLine(cx + 10f, cy - halfLen - 10f, cx, cy - halfLen + 2f, elementPaint)
            canvas.drawLine(cx - 10f, cy + halfLen + 10f, cx, cy + halfLen - 2f, elementPaint)
            canvas.drawLine(cx + 10f, cy + halfLen + 10f, cx, cy + halfLen - 2f, elementPaint)
        }

        val fPx = abs(f) * ppc
        fillPaint.color = Color.parseColor("#EF4444")
        canvas.drawCircle(cx - fPx, cy, 5.5f, fillPaint)
        canvas.drawCircle(cx + fPx, cy, 5.5f, fillPaint)
        smallTextPaint.color = Color.parseColor("#EF4444")
        drawClampedText(canvas, "F", cx - fPx - 7f, cy + 26f, w, h, smallTextPaint)
        drawClampedText(canvas, "F'", cx + fPx - 8f, cy + 26f, w, h, smallTextPaint)

        val objX = cx - d * ppc
        val objTopY = (cy - solverObjHeightCm * ppc * 1.70f).coerceIn(24f, cy - 18f)
        drawSharpArrow2D(canvas, objX, cy, objX, objTopY, w, h, Color.parseColor("#F59E0B"), dashed = false, "A", "B")

        val denom = (1f / f) - (1f / d)
        if (abs(denom) < 0.006f) {
            onMetricsUpdated?.invoke(emptyList(), if (LangManager.isEnglish) "Image at ∞ (d = f)" else "Ảnh ở vô cực (d = f)", "#94A3B8")
            return
        }
        val dPrime = 1f / denom
        if (abs(dPrime) > 220f) {
            onMetricsUpdated?.invoke(emptyList(), if (LangManager.isEnglish) "Image at ∞" else "Ảnh ở vô cực (∞)", "#94A3B8")
            return
        }
        val k = -dPrime / d
        val imgH = solverObjHeightCm * k
        val imgX = if (isLens) cx + dPrime * ppc else cx - dPrime * ppc
        val imgTopY = cy - imgH * ppc * 1.70f
        val isReal = dPrime > 0f

        drawRaySegment(canvas, objX, objTopY, cx, objTopY, Color.parseColor("#F59E0B"), false)
        drawRaySegment(canvas, cx, objTopY, imgX, imgTopY, Color.parseColor("#F59E0B"), !isReal)
        drawRaySegment(canvas, objX, objTopY, cx, cy, Color.parseColor("#06B6D4"), false)
        drawRaySegment(canvas, cx, cy, imgX, imgTopY, Color.parseColor("#06B6D4"), !isReal)

        drawSharpArrow2D(canvas, imgX, cy, imgX, imgTopY, w, h, Color.parseColor("#10B981"), dashed = !isReal, "A'", "B'")

        val nature = if (LangManager.isEnglish) {
            "${if (isReal) "Real image" else "Virtual image"} • ${if (k < 0) "Inverted" else "Upright"}"
        } else {
            if (LangManager.isEnglish) "${if (isReal) "Real image" else "Virtual image"} • ${if (k < 0) "Inverted" else "Upright"}" else "${if (isReal) "Ảnh thật" else "Ảnh ảo"} • ${if (k < 0) "Ngược chiều" else "Cùng chiều"}"
        }
        onMetricsUpdated?.invoke(
            listOf(
                ReadoutMetric("<i>d</i>", "%.1f cm".format(d), "#F59E0B"),
                ReadoutMetric("<i>d'</i>", "%.1f cm".format(dPrime), "#34D399"),
                ReadoutMetric("<i>k</i>", "%.2f".format(k), "#06B6D4"),
                ReadoutMetric("<i>h'</i>", "%.1f cm".format(imgH), "#10B981")
            ),
            nature,
            if (isReal) "#10B981" else "#34D399"
        )
    }
}
