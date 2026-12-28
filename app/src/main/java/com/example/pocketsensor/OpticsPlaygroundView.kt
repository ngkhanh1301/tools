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
        var y: Float,              // normalized [0..1] (for OBJECT_ARROW, this is base A)
        var angleDeg: Float = 0f,
        var length: Float = 0.72f, // fraction of min(w,h) for lens/mirror/prism
        var heightCm: Float = 3.5f, // object AB height in cm
        var focalCm: Float = 12.0f, // positive focal length magnitude in cm
        var prismAngleDeg: Float = 60f,
        var ior: Float = 1.52f
    )

    private data class Ray2D(
        var ox: Float,
        var oy: Float,
        var dx: Float, // normalized direction vector
        var dy: Float,
        val color: Int,
        var lastElemId: Int = -1,
        var insidePrismId: Int = -1,
        var bounces: Int = 0
    )

    private data class HitInfo(
        val t: Float,
        val hx: Float,
        val hy: Float,
        val elem: OpticsElement,
        // For prism faces: outward edge normal
        val nx: Float = 0f,
        val ny: Float = 0f,
        // Signed local coordinate along element segment (for lens/mirror)
        val localY: Float = 0f
    )

    private data class ImageStage(
        val index: Int,
        val elemType: ElemType,
        val objDistCm: Float,
        val imgDistCm: Float,
        val focalCm: Float,
        val x: Float,
        val baseY: Float,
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
        strokeWidth = 4.8f
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val prismFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.9f
        strokeCap = Paint.Cap.ROUND
    }
    private val rayDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.3f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 26f
        isFakeBoldText = true
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 21f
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
                x = 0.16f,
                y = axisYNorm,
                heightCm = 3.5f
            )
        )
        elements.add(
            OpticsElement(
                id = nextId++,
                type = ElemType.CONVEX_LENS,
                x = 0.44f,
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
            ElemType.OBJECT_ARROW -> 0.16f
            ElemType.EYE -> 0.14f
            else -> (0.44f + (elements.size % 4) * 0.14f).coerceIn(0.28f, 0.88f)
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
        groundPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        textPaint.color = ContextCompat.getColor(context, R.color.canvas_text)
        smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        prismFillPaint.color = Color.argb(48, 6, 182, 212)
        fovPaint.color = Color.argb(38, 139, 92, 246)
    }

    private fun pxPerCm(w: Float): Float = (w * 0.40f) / 30f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (mode == Mode.PLAYGROUND) {
                    val ppc = pxPerCm(w)
                    val hit = elements.asReversed().minByOrNull { el ->
                        val cy = if (el.type == ElemType.OBJECT_ARROW) {
                            el.y * h - el.heightCm * ppc * 0.85f
                        } else {
                            el.y * h
                        }
                        hypot(el.x * w - x, cy - y)
                    }
                    if (hit != null) {
                        val hitCy = if (hit.type == ElemType.OBJECT_ARROW) {
                            hit.y * h - hit.heightCm * ppc * 0.85f
                        } else {
                            hit.y * h
                        }
                        if (hypot(hit.x * w - x, hitCy - y) < 100f) {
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
                    val nx = ((x + dragOffsetX) / w).coerceIn(0.05f, 0.95f)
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

    private fun drawSharpArrow(
        canvas: Canvas,
        x: Float,
        yBase: Float,
        yTip: Float,
        color: Int,
        dashed: Boolean,
        labelBase: String,
        labelTip: String,
        alpha: Int = 255
    ) {
        if (abs(yTip - yBase) < 4f) return
        val dir = if (yTip < yBase) -1f else 1f
        val shaftPaint = if (dashed) arrowDashedPaint else arrowSolidPaint
        val oldAlpha = shaftPaint.alpha
        shaftPaint.color = color
        shaftPaint.alpha = alpha
        canvas.drawLine(x, yBase, x, yTip, shaftPaint)
        shaftPaint.alpha = oldAlpha

        val headH = 20f
        val headW = 10f
        val headPath = Path().apply {
            moveTo(x, yTip)
            lineTo(x - headW, yTip - dir * headH)
            lineTo(x + headW, yTip - dir * headH)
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
        val baseOffset = if (dir < 0) 24f else -8f
        val tipOffset = if (dir < 0) -10f else 26f
        canvas.drawText(labelBase, x - 14f, yBase + baseOffset, lPaint)
        canvas.drawText(labelTip, x - 14f, yTip + tipOffset, lPaint)
        lPaint.isFakeBoldText = false
        lPaint.alpha = 255
    }

    private fun drawRaySegment(
        canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
        color: Int, dashed: Boolean, alpha: Int = 255
    ) {
        val p = if (dashed) rayDashedPaint else rayPaint
        p.color = color
        p.alpha = alpha
        canvas.drawLine(x1, y1, x2, y2, p)
        p.alpha = 255
    }

    /** Compute the local unit normal & tangent for a lens or mirror at element.angleDeg */
    private fun elementAxes(el: OpticsElement): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        val rad = Math.toRadians(el.angleDeg.toDouble())
        // Tangent along the optical element (0° = vertical)
        val tx = -sin(rad).toFloat()
        val ty = cos(rad).toFloat()
        // Optical axis normal (0° = pointing right)
        val nx = cos(rad).toFloat()
        val ny = sin(rad).toFloat()
        return (tx to ty) to (nx to ny)
    }

    /** Exact 2D ray intersection against all lenses, mirrors, and prisms */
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
                    val p1 = verts[i]
                    val p2 = verts[(i + 1) % 3]
                    val res = intersectSegment(ray.ox, ray.oy, ray.dx, ray.dy, p1.x, p1.y, p2.x, p2.y)
                    if (res != null && res.first > 2.5f) {
                        val t = res.first
                        if (best == null || t < best.t) {
                            val ex = p2.x - p1.x
                            val ey = p2.y - p1.y
                            val len = hypot(ex, ey).coerceAtLeast(1f)
                            var enx = -ey / len
                            var eny = ex / len
                            // Ensure normal points outward from centroid
                            val midX = (p1.x + p2.x) * 0.5f
                            val midY = (p1.y + p2.y) * 0.5f
                            if ((midX - cx) * enx + (midY - cy) * eny < 0f) {
                                enx = -enx; eny = -eny
                            }
                            best = HitInfo(t, ray.ox + ray.dx * t, ray.oy + ray.dy * t, el, enx, eny, 0f)
                        }
                    }
                }
            } else {
                // Prevent immediate self-intersection on the element just traversed
                if (el.id == ray.lastElemId) continue
                val half = el.length * minDim * 0.5f
                val (tang, norm) = elementAxes(el)
                val p1x = cx - tang.first * half; val p1y = cy - tang.second * half
                val p2x = cx + tang.first * half; val p2y = cy + tang.second * half
                val res = intersectSegment(ray.ox, ray.oy, ray.dx, ray.dy, p1x, p1y, p2x, p2y)
                if (res != null && res.first > 2.5f) {
                    val t = res.first
                    if (best == null || t < best.t) {
                        val hx = ray.ox + ray.dx * t
                        val hy = ray.oy + ray.dy * t
                        val localY = (hx - cx) * tang.first + (hy - cy) * tang.second
                        best = HitInfo(t, hx, hy, el, norm.first, norm.second, localY)
                    }
                }
            }
        }
        return best
    }

    /** Trace a ray sequentially across ALL optical elements in the scene */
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
                // Propagate cleanly to canvas border
                val endX = ray.ox + ray.dx * maxLen
                val endY = ray.oy + ray.dy * maxLen
                drawRaySegment(canvas, ray.ox, ray.oy, endX, endY, ray.color, dashed = false)
                outgoingHistory.add(ray.copy() to false)
                break
            }

            // Draw real segment to hit point
            drawRaySegment(canvas, ray.ox, ray.oy, hit.hx, hit.hy, ray.color, dashed = false)

            val el = hit.elem
            when (el.type) {
                ElemType.CONVEX_LENS, ElemType.CONCAVE_LENS -> {
                    val (tang, norm) = elementAxes(el)
                    val isConverging = el.type == ElemType.CONVEX_LENS
                    val fPx = (if (isConverging) el.focalCm else -el.focalCm) * ppc

                    // Express incoming direction in element local frame (n, t)
                    var dn = ray.dx * norm.first + ray.dy * norm.second
                    var dt = ray.dx * tang.first + ray.dy * tang.second
                    val signN = if (dn >= 0f) 1f else -1f
                    dn = abs(dn).coerceAtLeast(0.12f)

                    // Exact thin-lens paraxial deflection: Δ(tan α) = -y_local / f
                    val slopeIn = dt / dn
                    val slopeOut = slopeIn - (hit.localY / fPx)
                    val mag = hypot(1f, slopeOut).coerceAtLeast(1e-4f)
                    val newDn = (1f / mag) * signN
                    val newDt = slopeOut / mag

                    ray.ox = hit.hx
                    ray.oy = hit.hy
                    ray.dx = newDn * norm.first + newDt * tang.first
                    ray.dy = newDn * norm.second + newDt * tang.second
                    ray.lastElemId = el.id
                    ray.bounces++

                    // Record backward virtual extension ray from this refraction point
                    outgoingHistory.add(ray.copy() to true)
                }

                ElemType.FLAT_MIRROR -> {
                    // Exact 2D specular reflection: r = d - 2(d·n)n
                    val dot = ray.dx * hit.nx + ray.dy * hit.ny
                    val rx = ray.dx - 2f * dot * hit.nx
                    val ry = ray.dy - 2f * dot * hit.ny
                    val mag = hypot(rx, ry).coerceAtLeast(1e-4f)
                    ray.ox = hit.hx
                    ray.oy = hit.hy
                    ray.dx = rx / mag
                    ray.dy = ry / mag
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
                    // Reflected ray leaves on the opposite normal side (facing the incoming ray)
                    val outSignN = if (dnRaw >= 0f) -1f else 1f
                    val dnAbs = abs(dnRaw).coerceAtLeast(0.12f)

                    // Mirror reflection + paraxial curvature deflection
                    val slopeIn = dtRaw / dnAbs
                    val slopeOut = slopeIn - (hit.localY / fPx)
                    val mag = hypot(1f, slopeOut).coerceAtLeast(1e-4f)
                    val newDn = (1f / mag) * outSignN
                    val newDt = slopeOut / mag

                    ray.ox = hit.hx
                    ray.oy = hit.hy
                    ray.dx = newDn * norm.first + newDt * tang.first
                    ray.dy = newDn * norm.second + newDt * tang.second
                    ray.lastElemId = el.id
                    ray.bounces++
                    outgoingHistory.add(ray.copy() to true)
                }

                ElemType.PRISM -> {
                    // Exact Snell's law at prism boundary (including TIR!)
                    val entering = (ray.dx * hit.nx + ray.dy * hit.ny) < 0f
                    val n1 = if (entering) 1.0f else el.ior
                    val n2 = if (entering) el.ior else 1.0f
                    var nx = if (entering) hit.nx else -hit.nx
                    var ny = if (entering) hit.ny else -hit.ny

                    val cosI = -(ray.dx * nx + ray.dy * ny).coerceIn(-1f, 1f)
                    val eta = n1 / n2
                    val k = 1f - eta * eta * (1f - cosI * cosI)

                    if (k < 0f) {
                        // Total internal reflection inside prism
                        val dot = ray.dx * nx + ray.dy * ny
                        ray.dx = ray.dx - 2f * dot * nx
                        ray.dy = ray.dy - 2f * dot * ny
                    } else {
                        val cosT = sqrt(k)
                        ray.dx = eta * ray.dx + (eta * cosI - cosT) * nx
                        ray.dy = eta * ray.dy + (eta * cosI - cosT) * ny
                        ray.insidePrismId = if (entering) el.id else -1
                    }
                    val mag = hypot(ray.dx, ray.dy).coerceAtLeast(1e-4f)
                    ray.dx /= mag
                    ray.dy /= mag
                    ray.ox = hit.hx + ray.dx * 1.5f
                    ray.oy = hit.hy + ray.dy * 1.5f
                    ray.lastElemId = -1 // allow hitting exit face of same prism
                    ray.bounces++
                }

                else -> break
            }
        }
        return outgoingHistory
    }

    /** Compute exact paraxial image cascade across lenses & mirrors along the optical path */
    private fun computeImageCascade(
        obj: OpticsElement,
        w: Float,
        h: Float,
        ppc: Float
    ): List<ImageStage> {
        val stages = mutableListOf<ImageStage>()
        var curX = obj.x * w
        var curBaseY = obj.y * h
        var curTipY = (curBaseY - obj.heightCm * ppc * 1.75f).coerceIn(24f, h - 24f)
        var curHeightCm = obj.heightCm
        var lightDir = 1f // +1 = traveling right, -1 = traveling left
        val visited = mutableSetOf<Int>()

        val opticalElements = elements.filter {
            it.type == ElemType.CONVEX_LENS ||
                it.type == ElemType.CONCAVE_LENS ||
                it.type == ElemType.FLAT_MIRROR ||
                it.type == ElemType.CONCAVE_MIRROR ||
                it.type == ElemType.CONVEX_MIRROR
        }

        for (step in 1..6) {
            // Find next unvisited element along current light travel direction
            val candidates = opticalElements.filter { it.id !in visited }
            val nextEl = if (lightDir > 0f) {
                candidates.filter { it.x * w > curX - 20f }.minByOrNull { it.x }
            } else {
                candidates.filter { it.x * w < curX + 20f }.maxByOrNull { it.x }
            } ?: break

            visited.add(nextEl.id)
            val ex = nextEl.x * w
            val ey = nextEl.y * h
            // Signed object distance: positive if object is on the incoming side
            val dPx = lightDir * (ex - curX)
            val dCm = dPx / ppc
            if (abs(dCm) < 0.4f) continue

            if (nextEl.type == ElemType.FLAT_MIRROR) {
                // Plane mirror reflection: image symmetric across mirror plane
                val imgX = ex + (ex - curX)
                val isReal = dCm < 0f
                val k = 1f
                stages.add(
                    ImageStage(
                        index = step,
                        elemType = nextEl.type,
                        objDistCm = dCm,
                        imgDistCm = -dCm,
                        focalCm = Float.POSITIVE_INFINITY,
                        x = imgX,
                        baseY = curBaseY,
                        tipY = curTipY,
                        heightCm = curHeightCm,
                        k = k,
                        isReal = isReal,
                        isFlatMirror = true
                    )
                )
                curX = imgX
                lightDir = -lightDir
            } else {
                val isLens = nextEl.type == ElemType.CONVEX_LENS || nextEl.type == ElemType.CONCAVE_LENS
                val isConverging = nextEl.type == ElemType.CONVEX_LENS || nextEl.type == ElemType.CONCAVE_MIRROR
                val fCm = if (isConverging) nextEl.focalCm else -nextEl.focalCm

                val denom = (1f / fCm) - (1f / dCm)
                if (abs(denom) < 0.004f) break // image at infinity

                val dPrimeCm = 1f / denom
                val k = -dPrimeCm / dCm
                val imgHcm = curHeightCm * k

                // Lenses continue along lightDir; mirrors reflect back against lightDir
                val imgX = if (isLens) ex + lightDir * dPrimeCm * ppc else ex - lightDir * dPrimeCm * ppc
                val imgBaseY = ey + k * (curBaseY - ey)
                val imgTipY = ey + k * (curTipY - ey)
                val isReal = dPrimeCm > 0f

                stages.add(
                    ImageStage(
                        index = step,
                        elemType = nextEl.type,
                        objDistCm = dCm,
                        imgDistCm = dPrimeCm,
                        focalCm = nextEl.focalCm,
                        x = imgX,
                        baseY = imgBaseY,
                        tipY = imgTipY,
                        heightCm = imgHcm,
                        k = k,
                        isReal = isReal
                    )
                )

                curX = imgX
                curBaseY = imgBaseY
                curTipY = imgTipY
                curHeightCm = imgHcm
                if (!isLens) lightDir = -lightDir
            }
        }
        return stages
    }

    private fun drawPlayground(canvas: Canvas, w: Float, h: Float) {
        val axisY = h * axisYNorm
        val groundY = h * groundYNorm
        val ppc = pxPerCm(w)

        if (showPrincipalAxis) {
            axisPaint.color = if (snappedAxis) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_tick)
            canvas.drawLine(0f, axisY, w, axisY, axisPaint)
            smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
            canvas.drawText(if (LangManager.isEnglish) "Axis" else "Trục chính", 14f, axisY - 10f, smallTextPaint)
        }
        if (showGround) {
            groundPaint.color = if (snappedGround) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_stroke)
            canvas.drawLine(0f, groundY, w, groundY, groundPaint)
            smallTextPaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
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

        val obj = elements.firstOrNull { it.type == ElemType.OBJECT_ARROW }
        val nonObjElements = elements.filter { it.type != ElemType.OBJECT_ARROW && it.type != ElemType.EYE }

        var readout = if (LangManager.isEnglish) {
            "Tap \"+ Add Element\" or drag objects"
        } else {
            "Bấm \"+ Thêm quang cụ\" hoặc kéo vật thể"
        }

        // Draw focal points F, F' for every lens & curved mirror
        for (el in nonObjElements) {
            if (el.type == ElemType.CONVEX_LENS ||
                el.type == ElemType.CONCAVE_LENS ||
                el.type == ElemType.CONCAVE_MIRROR ||
                el.type == ElemType.CONVEX_MIRROR
            ) {
                val ex = el.x * w
                val ey = el.y * h
                val fPx = el.focalCm * ppc
                val (_, norm) = elementAxes(el)
                fillPaint.color = Color.parseColor("#EF4444")
                val f1x = ex - norm.first * fPx; val f1y = ey - norm.second * fPx
                val f2x = ex + norm.first * fPx; val f2y = ey + norm.second * fPx
                canvas.drawCircle(f1x, f1y, 5.5f, fillPaint)
                canvas.drawCircle(f2x, f2y, 5.5f, fillPaint)
                smallTextPaint.color = Color.parseColor("#EF4444")
                canvas.drawText("F", f1x - 7f, f1y + 24f, smallTextPaint)
                canvas.drawText("F'", f2x - 9f, f2y + 24f, smallTextPaint)
            }
        }

        if (obj != null && nonObjElements.isNotEmpty()) {
            val objX = obj.x * w
            val objBaseY = obj.y * h
            val objTipY = (objBaseY - obj.heightCm * ppc * 1.75f).coerceIn(24f, h - 24f)

            // 1. Trace 2 crisp principal rays sequentially through ALL optical elements (lenses, mirrors, prisms)
            val firstTarget = nonObjElements.filter { it.x > obj.x }.minByOrNull { it.x } ?: nonObjElements.first()
            val tX = firstTarget.x * w
            val tY = firstTarget.y * h

            val ray1Dir = normalize(if (tX >= objX) 1f else -1f, 0f)
            val ray2Dir = normalize(tX - objX, tY - objTipY)

            val hist1 = traceRayThroughSystem(canvas, Ray2D(objX, objTipY, ray1Dir.first, ray1Dir.second, Color.parseColor("#F59E0B")), w, h, ppc)
            val hist2 = traceRayThroughSystem(canvas, Ray2D(objX, objTipY, ray2Dir.first, ray2Dir.second, Color.parseColor("#06B6D4")), w, h, ppc)

            // 2. Compute exact paraxial image cascade for lenses & mirrors
            val stages = computeImageCascade(obj, w, h, ppc)

            // 3. Draw dashed backward extension rays to any virtual image tip!
            for (st in stages) {
                if (!st.isReal && st.x in -w * 0.6f..w * 1.6f) {
                    val tipYClamped = st.tipY.coerceIn(18f, h - 18f)
                    val last1 = hist1.getOrNull((st.index - 1).coerceAtLeast(0))?.first
                    val last2 = hist2.getOrNull((st.index - 1).coerceAtLeast(0))?.first
                    if (last1 != null) {
                        drawRaySegment(canvas, last1.ox, last1.oy, st.x, tipYClamped, Color.parseColor("#F59E0B"), dashed = true, alpha = 190)
                    }
                    if (last2 != null) {
                        drawRaySegment(canvas, last2.ox, last2.oy, st.x, tipYClamped, Color.parseColor("#06B6D4"), dashed = true, alpha = 190)
                    }
                }
            }

            // 4. Draw intermediate images (semi-transparent) and final image (bold violet)
            stages.forEachIndexed { idx, st ->
                val isFinal = idx == stages.lastIndex
                val col = if (isFinal) Color.parseColor("#8B5CF6") else Color.parseColor("#A78BFA")
                val alpha = if (isFinal) 255 else 165
                val sub = if (stages.size == 1) "" else "${idx + 1}"
                val tipYClamped = st.tipY.coerceIn(18f, h - 18f)
                val baseYClamped = st.baseY.coerceIn(18f, h - 18f)
                if (st.x in -80f..(w + 80f)) {
                    drawSharpArrow(
                        canvas, st.x, baseYClamped, tipYClamped,
                        color = col,
                        dashed = !st.isReal,
                        labelBase = "A$sub'",
                        labelTip = "B$sub'",
                        alpha = alpha
                    )
                }
            }

            // 5. Build clear readout
            val finalSt = stages.lastOrNull()
            readout = if (finalSt != null) {
                val nature = if (LangManager.isEnglish) {
                    "${if (finalSt.isReal) "Real" else "Virtual"} • ${if (finalSt.k < 0) "Inverted" else "Upright"}"
                } else {
                    "${if (finalSt.isReal) "Ảnh thật" else "Ảnh ảo"} • ${if (finalSt.k < 0) "Ngược chiều" else "Cùng chiều"}"
                }
                if (stages.size > 1) {
                    val prefix = if (LangManager.isEnglish) "System (${stages.size})" else "Hệ ${stages.size} quang cụ"
                    "$prefix • d'=%.1f • k=%.2f • h'=%.1f cm • %s"
                        .format(finalSt.imgDistCm, finalSt.k, finalSt.heightCm, nature)
                } else if (finalSt.isFlatMirror) {
                    if (LangManager.isEnglish) {
                        "Flat Mirror • d=%.1f • d'=%.1f • h=%.1f cm • %s"
                            .format(finalSt.objDistCm, finalSt.imgDistCm, finalSt.heightCm, nature)
                    } else {
                        "Gương phẳng • d=%.1f • d'=%.1f • h=%.1f cm • %s"
                            .format(finalSt.objDistCm, finalSt.imgDistCm, finalSt.heightCm, nature)
                    }
                } else {
                    "d=%.1f • d'=%.1f • f=%.1f • k=%.2f • h'=%.1f cm • %s"
                        .format(finalSt.objDistCm, finalSt.imgDistCm, finalSt.focalCm, finalSt.k, finalSt.heightCm, nature)
                }
            } else {
                val hasPrism = nonObjElements.any { it.type == ElemType.PRISM }
                if (hasPrism) {
                    if (LangManager.isEnglish) "Rays refracted through prism" else "Tia sáng đang khúc xạ qua lăng kính"
                } else {
                    if (LangManager.isEnglish) "Image at ∞" else "Ảnh ở vô cực (∞)"
                }
            }
        } else if (obj != null) {
            readout = if (LangManager.isEnglish) {
                "Object AB • h = %.1f cm • Add a lens, mirror or prism".format(obj.heightCm)
            } else {
                "Vật AB • h = %.1f cm • Thêm thấu kính, gương hoặc lăng kính".format(obj.heightCm)
            }
        }

        // Draw all optical elements on top
        for (el in elements) {
            drawElement(canvas, w, h, el, el.id == selectedId, ppc)
        }

        onReadoutUpdated?.invoke(readout)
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

        val isSnapped = (showPrincipalAxis && abs(el.y - axisYNorm) < 0.005f) ||
            (showGround && abs(el.y - groundYNorm) < 0.005f)

        if (selected) {
            fillPaint.color = Color.argb(38, 139, 92, 246)
            val selY = if (el.type == ElemType.OBJECT_ARROW) cy - el.heightCm * ppc * 0.85f else cy
            canvas.drawCircle(cx, selY, 36f, fillPaint)
        }

        when (el.type) {
            ElemType.OBJECT_ARROW -> {
                val tipY = (cy - el.heightCm * ppc * 1.75f).coerceIn(24f, h - 24f)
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
                if (isSnapped) {
                    fillPaint.color = Color.parseColor("#10B981")
                    canvas.drawCircle(cx, cy, 6f, fillPaint)
                }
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
        val objTopY = (cy - solverObjHeightCm * ppc * 1.75f).coerceIn(24f, cy - 20f)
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
        val imgTopY = (cy - imgH * ppc * 1.75f).coerceIn(22f, h - 22f)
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
