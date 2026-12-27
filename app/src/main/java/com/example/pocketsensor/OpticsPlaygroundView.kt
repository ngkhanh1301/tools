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
        CONVEX_LENS, CONCAVE_LENS,
        FLAT_MIRROR, CONCAVE_MIRROR, CONVEX_MIRROR,
        PRISM, EYE, SOURCE_POINT, SOURCE_BEAM
    }
    enum class SourceKind { RAY, POINT, BEAM }
    enum class SolverType { CONVEX_LENS, CONCAVE_LENS, CONCAVE_MIRROR, CONVEX_MIRROR }

    data class OpticsElement(
        val id: Int,
        var type: ElemType,
        var x: Float,          // normalized [0..1] width
        var y: Float,          // normalized [0..1] height
        var angleDeg: Float = 0f,
        var length: Float = 0.36f,  // fraction of min(w,h)
        var focal: Float = 0.20f,   // normalized to width (positive magnitude)
        var prismAngleDeg: Float = 60f,
        var ior: Float = 1.50f
    )

    var mode: Mode = Mode.PLAYGROUND
        set(value) { field = value; invalidate() }

    // Playground options
    var showPrincipalAxis: Boolean = true
        set(value) { field = value; invalidate() }
    var showGround: Boolean = false
        set(value) { field = value; invalidate() }
    var snapEnabled: Boolean = true
    var showFieldOfView: Boolean = true
        set(value) { field = value; invalidate() }
    var disperseWhiteLight: Boolean = false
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
    var refSourceHeight: Float = 6.0f  // cm
    var refDepth: Float = 8.0f         // cm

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

    // Paints
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4f }
    private val elementPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val prismFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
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
        elements.add(OpticsElement(nextId++, ElemType.SOURCE_BEAM, 0.10f, 0.50f, angleDeg = 0f, length = 0.24f))
        elements.add(OpticsElement(nextId++, ElemType.CONVEX_LENS, 0.42f, 0.50f, angleDeg = 0f, length = 0.62f, focal = 0.18f))
        elements.add(OpticsElement(nextId++, ElemType.FLAT_MIRROR, 0.78f, 0.50f, angleDeg = -28f, length = 0.56f))
        selectedId = elements.last().id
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
        val defaultY = if (showPrincipalAxis) 0.50f else 0.48f
        val xPos = when (type) {
            ElemType.SOURCE_POINT, ElemType.SOURCE_BEAM -> 0.14f
            ElemType.EYE -> 0.24f
            else -> (0.35f + (elements.size % 4) * 0.13f).coerceIn(0.20f, 0.85f)
        }
        val elem = OpticsElement(
            id = nextId++,
            type = type,
            x = xPos,
            y = defaultY,
            angleDeg = if (type == ElemType.FLAT_MIRROR) -15f else 0f,
            length = if (type == ElemType.PRISM) 0.44f else 0.54f,
            focal = 0.18f
        )
        elements.add(elem)
        selectedId = elem.id
        onSelectionChanged?.invoke(elem)
        invalidate()
    }

    fun deleteSelected() {
        elements.removeAll { it.id == selectedId }
        selectedId = elements.lastOrNull()?.id ?: -1
        onSelectionChanged?.invoke(getSelected())
        invalidate()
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

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (mode == Mode.PLAYGROUND) {
                    val hit = elements.asReversed().minByOrNull { hypot(it.x * w - x, it.y * h - y) }
                    if (hit != null && hypot(hit.x * w - x, hit.y * h - y) < 88f) {
                        draggingId = hit.id
                        selectedId = hit.id
                        dragOffsetX = hit.x * w - x
                        dragOffsetY = hit.y * h - y
                        onSelectionChanged?.invoke(hit)
                        parent?.requestDisallowInterceptTouchEvent(true)
                        invalidate()
                        return true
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
                    var nx = ((x + dragOffsetX) / w).coerceIn(0.05f, 0.95f)
                    var ny = ((y + dragOffsetY) / h).coerceIn(0.08f, 0.92f)
                    if (snapEnabled) {
                        if (showPrincipalAxis && abs(ny - 0.50f) < 0.045f) ny = 0.50f
                        if (showGround && abs(ny - 0.84f) < 0.045f) ny = 0.84f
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
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateSolverDrag(touchX: Float, w: Float) {
        val cx = w * 0.50f
        val pxPerCm = (w * 0.42f) / 30f
        val dist = ((cx - touchX) / pxPerCm).coerceIn(2f, 38f)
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

        // Background + subtle grid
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

    private fun drawPlayground(canvas: Canvas, w: Float, h: Float) {
        val minDim = min(w, h)
        if (showPrincipalAxis) {
            val ay = h * 0.50f
            canvas.drawLine(0f, ay, w, ay, axisPaint)
            canvas.drawText(if (LangManager.isEnglish) "Axis" else "Trục chính", 14f, ay - 10f, smallTextPaint)
        }
        if (showGround) {
            val gy = h * 0.84f
            canvas.drawLine(0f, gy, w, gy, groundPaint)
            canvas.drawText(if (LangManager.isEnglish) "Ground" else "Mặt đất", 14f, gy - 10f, smallTextPaint)
        }

        // Field of view cone from EYE to first FLAT_MIRROR
        if (showFieldOfView) {
            val eye = elements.firstOrNull { it.type == ElemType.EYE }
            val mirror = elements.firstOrNull { it.type == ElemType.FLAT_MIRROR }
            if (eye != null && mirror != null) {
                drawMirrorFieldOfView(canvas, w, h, eye, mirror)
            }
        }

        // Trace rays from all sources
        val wavelengths = if (disperseWhiteLight) {
            listOf(
                Color.parseColor("#EF4444") to -0.04f,
                Color.parseColor("#F59E0B") to -0.015f,
                Color.parseColor("#10B981") to 0.0f,
                Color.parseColor("#3B82F6") to 0.02f,
                Color.parseColor("#8B5CF6") to 0.045f
            )
        } else {
            listOf(Color.parseColor("#F59E0B") to 0f)
        }

        var rayCount = 0
        for (src in elements) {
            when (src.type) {
                ElemType.SOURCE_POINT -> {
                    val sx = src.x * w
                    val sy = src.y * h
                    val baseRad = Math.toRadians(src.angleDeg.toDouble())
                    for (k in -3..3) {
                        val ang = baseRad + Math.toRadians(k * 9.0)
                        for ((color, dn) in wavelengths) {
                            traceRay(canvas, w, h, sx, sy, cos(ang).toFloat(), sin(ang).toFloat(), color, dn, 0)
                            rayCount++
                        }
                    }
                }
                ElemType.SOURCE_BEAM -> {
                    val sx = src.x * w
                    val sy = src.y * h
                    val rad = Math.toRadians(src.angleDeg.toDouble())
                    val dx = cos(rad).toFloat()
                    val dy = sin(rad).toFloat()
                    val nx = -dy
                    val ny = dx
                    val halfSpan = src.length * minDim * 0.5f
                    for (k in -2..2) {
                        val off = (k / 2f) * halfSpan
                        for ((color, dn) in wavelengths) {
                            traceRay(canvas, w, h, sx + nx * off, sy + ny * off, dx, dy, color, dn, 0)
                            rayCount++
                        }
                    }
                }
                else -> Unit
            }
        }

        // Draw all optical elements on top
        for (el in elements) {
            drawElement(canvas, w, h, el, el.id == selectedId)
        }

        val info = if (LangManager.isEnglish) {
            "Objects: ${elements.size} • Rays: $rayCount • Drag to move"
        } else {
            "Vật thể: ${elements.size} • Tia: $rayCount • Kéo để di chuyển"
        }
        onReadoutUpdated?.invoke(info)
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

        // Normal to mirror
        var nx = -ty; var ny = tx
        if ((ex - mx) * nx + (ey - my) * ny < 0f) { nx = -nx; ny = -ny }
        // Mirror image of eye
        val dist = (ex - mx) * nx + (ey - my) * ny
        val imgX = ex - 2f * dist * nx
        val imgY = ey - 2f * dist * ny

        fun extend(ax: Float, ay: Float, bx: Float, by: Float): Pair<Float, Float> {
            val d = hypot(bx - ax, by - ay).coerceAtLeast(1f)
            val ux = (bx - ax) / d; val uy = (by - ay) / d
            return (bx + ux * w * 1.2f) to (by + uy * w * 1.2f)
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
        rayDashedPaint.color = Color.parseColor("#8B5CF6")
        canvas.drawLine(imgX, imgY, p1x, p1y, rayDashedPaint)
        canvas.drawLine(imgX, imgY, p2x, p2y, rayDashedPaint)
        canvas.drawLine(p1x, p1y, e1x, e1y, rayDashedPaint)
        canvas.drawLine(p2x, p2y, e2x, e2y, rayDashedPaint)
        canvas.drawCircle(imgX, imgY, 7f, fillPaint.apply { color = Color.parseColor("#8B5CF6") })
    }

    private fun traceRay(
        canvas: Canvas, w: Float, h: Float,
        ox: Float, oy: Float, dx0: Float, dy0: Float,
        color: Int, deltaN: Float, depth: Int
    ) {
        if (depth > 8) return
        val len = hypot(dx0, dy0).coerceAtLeast(1e-5f)
        val dx = dx0 / len; val dy = dy0 / len
        val minDim = min(w, h)

        var bestT = Float.MAX_VALUE
        var hitEl: OpticsElement? = null
        var hitX = 0f; var hitY = 0f
        var hitNx = 0f; var hitNy = 0f
        var hitSegPos = 0f // signed distance from element center

        for (el in elements) {
            if (el.type == ElemType.SOURCE_POINT || el.type == ElemType.SOURCE_BEAM || el.type == ElemType.EYE) continue
            val cx = el.x * w; val cy = el.y * h
            val half = el.length * minDim * 0.5f

            if (el.type == ElemType.PRISM) {
                val verts = prismVertices(cx, cy, el.length * minDim, el.prismAngleDeg, el.angleDeg)
                for (i in 0 until 3) {
                    val a = verts[i]; val b = verts[(i + 1) % 3]
                    val hit = intersectSegment(ox, oy, dx, dy, a.x, a.y, b.x, b.y) ?: continue
                    if (hit.first in 2f..bestT) {
                        bestT = hit.first
                        hitEl = el
                        hitX = ox + dx * bestT; hitY = oy + dy * bestT
                        val ex = b.x - a.x; val ey = b.y - a.y
                        val elen = hypot(ex, ey).coerceAtLeast(1f)
                        hitNx = -ey / elen; hitNy = ex / elen
                    }
                }
            } else {
                val rad = Math.toRadians((el.angleDeg + 90f).toDouble())
                val tx = cos(rad).toFloat(); val ty = sin(rad).toFloat()
                val p1x = cx - tx * half; val p1y = cy - ty * half
                val p2x = cx + tx * half; val p2y = cy + ty * half
                val hit = intersectSegment(ox, oy, dx, dy, p1x, p1y, p2x, p2y) ?: continue
                if (hit.first in 2f..bestT) {
                    bestT = hit.first
                    hitEl = el
                    hitX = ox + dx * bestT; hitY = oy + dy * bestT
                    hitNx = -ty; hitNy = tx
                    hitSegPos = (hitX - cx) * tx + (hitY - cy) * ty
                }
            }
        }

        rayPaint.color = color
        if (hitEl == null) {
            canvas.drawLine(ox, oy, ox + dx * w * 1.5f, oy + dy * w * 1.5f, rayPaint)
            return
        }

        canvas.drawLine(ox, oy, hitX, hitY, rayPaint)

        // Ensure normal opposes incoming ray
        var nx = hitNx; var ny = hitNy
        if (dx * nx + dy * ny > 0f) { nx = -nx; ny = -ny }
        val dot = dx * nx + dy * ny

        when (hitEl.type) {
            ElemType.FLAT_MIRROR -> {
                val rx = dx - 2f * dot * nx
                val ry = dy - 2f * dot * ny
                traceRay(canvas, w, h, hitX + rx * 2f, hitY + ry * 2f, rx, ry, color, deltaN, depth + 1)
            }
            ElemType.CONCAVE_MIRROR, ElemType.CONVEX_MIRROR -> {
                val fPx = hitEl.focal * w
                val sign = if (hitEl.type == ElemType.CONCAVE_MIRROR) -1f else 1f
                val tx = -ny; val ty = nx
                val slopeAngle = atan(sign * hitSegPos / (2f * fPx).coerceAtLeast(10f))
                val cA = cos(slopeAngle); val sA = sin(slopeAngle)
                val cnx = nx * cA - ny * sA
                val cny = nx * sA + ny * cA
                val ndot = dx * cnx + dy * cny
                val rx = dx - 2f * ndot * cnx
                val ry = dy - 2f * ndot * cny
                traceRay(canvas, w, h, hitX + rx * 2f, hitY + ry * 2f, rx, ry, color, deltaN, depth + 1)
            }
            ElemType.CONVEX_LENS, ElemType.CONCAVE_LENS -> {
                val fPx = hitEl.focal * w * (1f + deltaN * 1.6f)
                val sign = if (hitEl.type == ElemType.CONVEX_LENS) -1f else 1f
                val lensAngle = atan(sign * hitSegPos / fPx.coerceAtLeast(12f))
                val cA = cos(lensAngle); val sA = sin(lensAngle)
                val outX = dx * cA - dy * sA
                val outY = dx * sA + dy * cA
                traceRay(canvas, w, h, hitX + outX * 2f, hitY + outY * 2f, outX, outY, color, deltaN, depth + 1)
            }
            ElemType.PRISM -> {
                val nGlass = (hitEl.ior + deltaN).coerceIn(1.1f, 2.5f)
                val entering = depth % 2 == 0
                val ratio = if (entering) 1f / nGlass else nGlass
                val cosI = (-dot).coerceIn(0f, 1f)
                val sin2T = ratio * ratio * (1f - cosI * cosI)
                if (sin2T > 1f) {
                    // Total internal reflection
                    val rx = dx - 2f * dot * nx
                    val ry = dy - 2f * dot * ny
                    traceRay(canvas, w, h, hitX + rx * 2f, hitY + ry * 2f, rx, ry, color, deltaN, depth + 1)
                } else {
                    val cosT = sqrt(1f - sin2T)
                    val tx = ratio * dx + (ratio * cosI - cosT) * nx
                    val ty = ratio * dy + (ratio * cosI - cosT) * ny
                    traceRay(canvas, w, h, hitX + tx * 2f, hitY + ty * 2f, tx, ty, color, deltaN, depth + 1)
                }
            }
            else -> Unit
        }
    }

    private fun intersectSegment(
        ox: Float, oy: Float, dx: Float, dy: Float,
        x1: Float, y1: Float, x2: Float, y2: Float
    ): Pair<Float, Float>? {
        val sx = x2 - x1; val sy = y2 - y1
        val denom = dx * sy - dy * sx
        if (abs(denom) < 1e-5f) return null
        val t = ((x1 - ox) * sy - (y1 - oy) * sx) / denom
        val u = ((x1 - ox) * dy - (y1 - oy) * dx) / denom
        if (t > 0f && u in 0f..1f) return t to u
        return null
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

    private fun drawElement(canvas: Canvas, w: Float, h: Float, el: OpticsElement, selected: Boolean) {
        val cx = el.x * w; val cy = el.y * h
        val half = el.length * min(w, h) * 0.5f

        if (selected) {
            fillPaint.color = Color.argb(40, 139, 92, 246)
            canvas.drawCircle(cx, cy, 42f, fillPaint)
        }

        when (el.type) {
            ElemType.SOURCE_POINT -> {
                fillPaint.color = Color.parseColor("#F59E0B")
                canvas.drawCircle(cx, cy, 14f, fillPaint)
                canvas.drawText("S", cx - 8f, cy - 22f, textPaint)
            }
            ElemType.SOURCE_BEAM -> {
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(el.angleDeg)
                fillPaint.color = Color.parseColor("#F59E0B")
                canvas.drawRoundRect(-14f, -half, 6f, half, 8f, 8f, fillPaint)
                canvas.restore()
            }
            ElemType.EYE -> {
                elementPaint.color = Color.parseColor("#8B5CF6")
                canvas.drawOval(cx - 22f, cy - 13f, cx + 22f, cy + 13f, elementPaint)
                fillPaint.color = Color.parseColor("#8B5CF6")
                canvas.drawCircle(cx, cy, 6f, fillPaint)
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
                        // Outward arrowheads
                        canvas.drawLine(-10f, -half + 14f, 0f, -half, elementPaint)
                        canvas.drawLine(10f, -half + 14f, 0f, -half, elementPaint)
                        canvas.drawLine(-10f, half - 14f, 0f, half, elementPaint)
                        canvas.drawLine(10f, half - 14f, 0f, half, elementPaint)
                    }
                    ElemType.CONCAVE_LENS -> {
                        elementPaint.color = Color.parseColor("#3B82F6")
                        canvas.drawLine(0f, -half, 0f, half, elementPaint)
                        // Inward arrowheads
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
                        val rect = RectF(-36f, -half, 18f, half)
                        canvas.drawArc(rect, -75f, 150f, false, elementPaint)
                    }
                    ElemType.CONVEX_MIRROR -> {
                        elementPaint.color = Color.parseColor("#10B981")
                        val rect = RectF(-18f, -half, 36f, half)
                        canvas.drawArc(rect, 105f, 150f, false, elementPaint)
                    }
                    else -> Unit
                }
                canvas.restore()
            }
        }
    }

    private fun drawRefraction(canvas: Canvas, w: Float, h: Float) {
        val midY = h * 0.48f
        val midX = w * 0.50f
        // Lower medium tint
        fillPaint.color = Color.argb(42, 6, 182, 212)
        canvas.drawRect(0f, midY, w, h, fillPaint)
        // Interface & normal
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

        // Incoming ray
        rayPaint.color = Color.parseColor("#F59E0B")
        if (refSourceKind == SourceKind.BEAM) {
            for (off in listOf(-26f, 0f, 26f)) {
                canvas.drawLine(srcX + off, srcY, midX + off, midY, rayPaint)
            }
        } else {
            canvas.drawLine(srcX, srcY, midX, midY, rayPaint)
        }
        if (refSourceKind == SourceKind.POINT) {
            fillPaint.color = Color.parseColor("#F59E0B")
            canvas.drawCircle(srcX, srcY, 10f, fillPaint)
        }

        // Reflected ray
        val reflX = midX + (midX - srcX)
        val reflY = srcY
        rayDashedPaint.color = Color.parseColor("#EF4444")
        canvas.drawLine(midX, midY, reflX, reflY, rayDashedPaint)

        val lenInc = hypot(refSourceHeight, (refSourceHeight * tan(iRad)).toFloat())
        if (isTIR) {
            val crit = Math.toDegrees(asin((refN2 / refN1).coerceIn(0f, 1f).toDouble()))
            val msg = if (LangManager.isEnglish) {
                "Total Internal Reflection! (i_c = %.1f°) • L₁ = %.2f cm".format(crit, lenInc)
            } else {
                "Phản xạ toàn phần! (i_gh = %.1f°) • L₁ = %.2f cm".format(crit, lenInc)
            }
            onReadoutUpdated?.invoke(msg)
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
            } else {
                canvas.drawLine(midX, midY, endX, bottomY, rayPaint)
            }
            // Highlight bottom shadow segment
            canvas.drawLine(midX, bottomY, endX, bottomY, Paint().apply {
                color = Color.parseColor("#8B5CF6")
                strokeWidth = 8f
            })
            val msg = if (LangManager.isEnglish) {
                "i = %.1f° • r = %.1f° • Shadow = %.2f cm • L₁ = %.2f • L₂ = %.2f cm • d' = %.2f cm"
                    .format(refIncidenceDeg, rDeg, shadowX, lenInc, lenRef, apparentDepth)
            } else {
                "i = %.1f° • r = %.1f° • Bóng = %.2f cm • L₁ = %.2f • L₂ = %.2f cm • d' = %.2f cm"
                    .format(refIncidenceDeg, rDeg, shadowX, lenInc, lenRef, apparentDepth)
            }
            onReadoutUpdated?.invoke(msg)
        }
    }

    private fun drawPrismMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.50f; val cy = h * 0.54f
        val size = min(w, h) * 0.68f
        val verts = prismVertices(cx, cy, size, prismApexDeg, 0f)
        val path = Path().apply {
            moveTo(verts[0].x, verts[0].y)
            lineTo(verts[1].x, verts[1].y)
            lineTo(verts[2].x, verts[2].y)
            close()
        }
        canvas.drawPath(path, prismFillPaint)
        elementPaint.color = Color.parseColor("#06B6D4")
        canvas.drawPath(path, elementPaint)

        // Compute entry point on left face midpoint
        val pInX = (verts[0].x + verts[1].x) * 0.5f
        val pInY = (verts[0].y + verts[1].y) * 0.5f
        val faceRad = atan2(verts[1].y - verts[0].y, verts[1].x - verts[0].x)
        val n1Rad = faceRad + Math.PI / 2.0 // outward left normal is +pi/2? verify: verts[0] top -> verts[1] bottom-left
        val nx1 = -cos(n1Rad).toFloat(); val ny1 = -sin(n1Rad).toFloat()
        val i1Rad = Math.toRadians(prismIncidenceDeg.toDouble())

        val inAng = atan2(ny1.toDouble(), nx1.toDouble()) + i1Rad
        val srcX = pInX - (cos(inAng) * w * 0.35f).toFloat()
        val srcY = pInY - (sin(inAng) * w * 0.35f).toFloat()
        rayPaint.color = Color.parseColor("#F8FAFC")
        canvas.drawLine(srcX, srcY, pInX, pInY, rayPaint)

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
            // Trace ray inside prism to right face
            val insideAng = atan2(ny1.toDouble(), nx1.toDouble()) + Math.PI + r1
            val idx = cos(insideAng).toFloat(); val idy = sin(insideAng).toFloat()
            val hit = intersectSegment(pInX, pInY, idx, idy, verts[0].x, verts[0].y, verts[2].x, verts[2].y)
            val pOutX = if (hit != null) pInX + idx * hit.first else pInX + idx * size * 0.5f
            val pOutY = if (hit != null) pInY + idy * hit.first else pInY + idy * size * 0.5f

            rayPaint.color = col
            canvas.drawLine(pInX, pInY, pOutX, pOutY, rayPaint)

            if (abs(sinI2) <= 1.0) {
                val i2 = asin(sinI2)
                val D = Math.toDegrees(i1Rad + i2) - prismApexDeg
                val outAng = atan2(verts[2].y - verts[0].y, verts[2].x - verts[0].x) - Math.PI / 2.0 + i2
                val ex = pOutX + (cos(outAng) * w * 0.45f).toFloat()
                val ey = pOutY + (sin(outAng) * w * 0.45f).toFloat()
                canvas.drawLine(pOutX, pOutY, ex, ey, rayPaint)
                if (dn == 0f) {
                    summary = "r₁=%.1f° • r₂=%.1f° • i₂=%.1f° • D=%.1f°"
                        .format(Math.toDegrees(r1), Math.toDegrees(r2), Math.toDegrees(i2), D)
                }
            } else if (dn == 0f) {
                summary = if (LangManager.isEnglish) "TIR inside prism!" else "Phản xạ toàn phần trong lăng kính!"
            }
        }
        onReadoutUpdated?.invoke(summary)
    }

    private fun drawSolverMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.50f; val cy = h * 0.55f
        val pxPerCm = (w * 0.42f) / 30f
        canvas.drawLine(0f, cy, w, cy, axisPaint)

        val isLens = solverType == SolverType.CONVEX_LENS || solverType == SolverType.CONCAVE_LENS
        val isConverging = solverType == SolverType.CONVEX_LENS || solverType == SolverType.CONCAVE_MIRROR
        val f = if (isConverging) solverFocalCm else -solverFocalCm
        val d = solverObjDistCm.coerceAtLeast(1f)
        val halfLen = h * 0.36f

        // Draw lens or mirror at center
        elementPaint.color = if (isLens) Color.parseColor("#06B6D4") else Color.parseColor("#10B981")
        canvas.drawLine(cx, cy - halfLen, cx, cy + halfLen, elementPaint)

        // Mark focal points
        val fPx = abs(f) * pxPerCm
        fillPaint.color = Color.parseColor("#EF4444")
        canvas.drawCircle(cx - fPx, cy, 7f, fillPaint)
        canvas.drawCircle(cx + fPx, cy, 7f, fillPaint)
        canvas.drawText("F", cx - fPx - 8f, cy + 32f, smallTextPaint)
        canvas.drawText("F'", cx + fPx - 8f, cy + 32f, smallTextPaint)

        // Draw object AB
        val objX = cx - d * pxPerCm
        val objH = solverObjHeightCm * pxPerCm * 1.8f
        val objTopY = (cy - objH).coerceIn(24f, cy - 20f)
        val objPaint = Paint().apply {
            color = Color.parseColor("#F59E0B")
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(objX, cy, objX, objTopY, objPaint)
        canvas.drawText("A", objX - 10f, cy + 30f, textPaint)
        canvas.drawText("B", objX - 10f, objTopY - 12f, textPaint)

        // Compute image distance d'
        val denom = (1f / f) - (1f / d)
        if (abs(denom) < 0.002f) {
            onReadoutUpdated?.invoke(if (LangManager.isEnglish) "Image at ∞ (d = f)" else "Ảnh ở vô cực (d = f)")
            return
        }
        val dPrime = 1f / denom
        val k = -dPrime / d
        val imgH = solverObjHeightCm * k
        val imgX = if (isLens) cx + dPrime * pxPerCm else cx - dPrime * pxPerCm
        val imgTopY = (cy - imgH * pxPerCm * 1.8f).coerceIn(20f, h - 20f)
        val isReal = dPrime > 0f

        // 2 principal rays
        rayPaint.color = Color.parseColor("#F59E0B")
        canvas.drawLine(objX, objTopY, cx, objTopY, rayPaint)
        canvas.drawLine(cx, objTopY, imgX, imgTopY, if (isReal) rayPaint else rayDashedPaint.apply { color = Color.parseColor("#F59E0B") })

        rayPaint.color = Color.parseColor("#06B6D4")
        canvas.drawLine(objX, objTopY, cx, cy, rayPaint)
        canvas.drawLine(cx, cy, imgX, imgTopY, if (isReal) rayPaint else rayDashedPaint.apply { color = Color.parseColor("#06B6D4") })

        // Draw image A'B'
        val imgPaint = Paint().apply {
            color = Color.parseColor("#8B5CF6")
            strokeWidth = 6f
            if (!isReal) pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        canvas.drawLine(imgX, cy, imgX, imgTopY, imgPaint)
        canvas.drawText("A'", imgX - 12f, cy + 30f, smallTextPaint)
        canvas.drawText("B'", imgX - 12f, imgTopY - 10f, smallTextPaint)

        val nature = if (LangManager.isEnglish) {
            "${if (isReal) "Real" else "Virtual"} • ${if (k < 0) "Inverted" else "Upright"}"
        } else {
            "${if (isReal) "Ảnh thật" else "Ảnh ảo"} • ${if (k < 0) "Ngược chiều" else "Cùng chiều"}"
        }
        onReadoutUpdated?.invoke("d' = %.1f cm • k = %.2f • h' = %.1f cm • %s".format(dPrime, k, imgH, nature))
    }
}
