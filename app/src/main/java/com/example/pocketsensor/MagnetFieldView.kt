package com.example.pocketsensor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.*

class MagnetFieldView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class ElemType { BAR_MAGNET, COMPASS, SOLENOID, WIRE, COIL_G }

    data class MagElem(
        val id: Int,
        var type: ElemType,
        var x: Float,          // normalized 0..1
        var y: Float,          // normalized 0..1
        var angleDeg: Float = 0f,
        var strength: Float = 2.5f, // magnet strength or current I (A)
        var dir: Int = 1       // +1 or -1 (pole flip / current ↑↓ / ⊙⊗)
    )

    data class MagMetric(val labelHtml: String, val value: String, val accentHex: String)

    val elements = mutableListOf<MagElem>()
    var selectedId: Int = -1
        set(value) { field = value; invalidate() }
    private var nextId = 1

    var onSelectionChanged: ((MagElem?) -> Unit)? = null
    var onMetricsUpdated: ((List<MagMetric>, String, String) -> Unit)? = null

    private var lastFluxMap = mutableMapOf<Int, Float>()
    private var coilEmfMap = mutableMapOf<Int, Float>()
    private var lastCoilTimeMs = 0L
    private var dragId = -1
    private var dragOffX = 0f
    private var dragOffY = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        strokeCap = Paint.Cap.ROUND
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val selectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#10B981")
        pathEffect = DashPathEffect(floatArrayOf(9f, 6f), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val redN = Color.parseColor("#EF4444")
    private val blueS = Color.parseColor("#3B82F6")
    private val cyanB = Color.parseColor("#06B6D4")
    private val amberI = Color.parseColor("#F59E0B")
    private val violet = Color.parseColor("#10B981")

    init {
        loadDefault()
    }

    fun loadDefault() {
        elements.clear()
        nextId = 1
        elements.add(MagElem(nextId++, ElemType.BAR_MAGNET, 0.36f, 0.52f, angleDeg = 0f, strength = 2.5f, dir = 1))
        elements.add(MagElem(nextId++, ElemType.COMPASS, 0.68f, 0.34f))
        selectedId = elements.first().id
        onSelectionChanged?.invoke(getSelected())
        notifyMetrics()
        invalidate()
    }

    fun addElement(type: ElemType) {
        val offset = ((elements.size % 4) - 1.5f) * 0.08f
        val elem = when (type) {
            ElemType.BAR_MAGNET -> MagElem(nextId++, type, 0.5f + offset, 0.5f, 0f, 2.5f, 1)
            ElemType.COMPASS -> MagElem(nextId++, type, 0.5f + offset, 0.3f, 0f, 1f, 1)
            ElemType.SOLENOID -> MagElem(nextId++, type, 0.5f + offset, 0.62f, 0f, 2.5f, 1)
            ElemType.WIRE -> MagElem(nextId++, type, 0.5f + offset, 0.42f, 0f, 3.0f, 1)
            ElemType.COIL_G -> MagElem(nextId++, type, 0.66f + offset * 0.5f, 0.56f, 0f, 1.0f, 1)
        }
        elements.add(elem)
        selectedId = elem.id
        onSelectionChanged?.invoke(elem)
        notifyMetrics()
        invalidate()
    }

    fun deleteSelected(): Boolean {
        val idx = elements.indexOfFirst { it.id == selectedId }
        if (idx < 0) return false
        elements.removeAt(idx)
        selectedId = elements.lastOrNull()?.id ?: -1
        onSelectionChanged?.invoke(getSelected())
        notifyMetrics()
        invalidate()
        return true
    }

    fun getSelected(): MagElem? = elements.firstOrNull { it.id == selectedId }

    fun getTag(el: MagElem): String {
        val base = when (el.type) {
            ElemType.BAR_MAGNET -> "NC"
            ElemType.COMPASS -> "LB"
            ElemType.SOLENOID -> "ÔD"
            ElemType.WIRE -> "I"
            ElemType.COIL_G -> "G"
        }
        val same = elements.filter { it.type == el.type }
        if (same.size <= 1) return base
        return "$base${same.indexOfFirst { it.id == el.id } + 1}"
    }

    // Superposition magnetic field B(px, py) from all magnets, solenoids & straight wires
    private fun totalField(px: Float, py: Float, w: Float, h: Float): Pair<Float, Float> {
        var bx = 0f
        var by = 0f
        val unit = min(w, h)
        for (el in elements) {
            if (el.type == ElemType.COMPASS || el.type == ElemType.COIL_G) continue
            val ex = el.x * w
            val ey = el.y * h
            when (el.type) {
                ElemType.BAR_MAGNET, ElemType.SOLENOID -> {
                    val rad = Math.toRadians(el.angleDeg.toDouble())
                    val halfSpan = if (el.type == ElemType.BAR_MAGNET) unit * 0.13f else unit * 0.16f
                    val sgn = el.dir.toFloat()
                    val nx = ex + (cos(rad) * halfSpan * sgn).toFloat()
                    val ny = ey + (sin(rad) * halfSpan * sgn).toFloat()
                    val sx = ex - (cos(rad) * halfSpan * sgn).toFloat()
                    val sy = ey - (sin(rad) * halfSpan * sgn).toFloat()
                    val q = el.strength * 18000f

                    val dxN = px - nx; val dyN = py - ny
                    val rN2 = (dxN * dxN + dyN * dyN).coerceAtLeast(220f)
                    val rN3 = rN2 * sqrt(rN2)

                    val dxS = px - sx; val dyS = py - sy
                    val rS2 = (dxS * dxS + dyS * dyS).coerceAtLeast(220f)
                    val rS3 = rS2 * sqrt(rS2)

                    bx += q * (dxN / rN3 - dxS / rS3)
                    by += q * (dyN / rN3 - dyS / rS3)
                }
                ElemType.WIRE -> {
                    // Right-hand rule: dir=+1 (out of screen ⊙) -> CCW field (-dy, dx)/r^2
                    val dx = px - ex; val dy = py - ey
                    val r2 = (dx * dx + dy * dy).coerceAtLeast(260f)
                    val k = el.strength * 65f * el.dir
                    bx += k * (-dy / r2)
                    by += k * (dx / r2)
                }
                ElemType.COMPASS, ElemType.COIL_G -> Unit
            }
        }
        return bx to by
    }

    private fun refreshColors() {
        bgPaint.color = ContextCompat.getColor(context, R.color.canvas_bg)
        gridPaint.color = ContextCompat.getColor(context, R.color.canvas_grid)
        chipBgPaint.color = ContextCompat.getColor(context, R.color.canvas_badge_bg)
    }

    private fun drawGrid(canvas: Canvas, w: Float, h: Float) {
        val step = 44f
        var x = step
        while (x < w) { canvas.drawLine(x, 0f, x, h, gridPaint); x += step }
        var y = step
        while (y < h) { canvas.drawLine(0f, y, w, y, gridPaint); y += step }
    }

    private fun drawArrowHead(canvas: Canvas, x: Float, y: Float, angle: Float, color: Int, size: Float = 7.5f) {
        fillPaint.color = color
        val p = Path()
        p.moveTo(x + cos(angle) * size, y + sin(angle) * size)
        p.lineTo(x + cos(angle + 2.4f) * size * 0.8f, y + sin(angle + 2.4f) * size * 0.8f)
        p.lineTo(x + cos(angle - 2.4f) * size * 0.8f, y + sin(angle - 2.4f) * size * 0.8f)
        p.close()
        canvas.drawPath(p, fillPaint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        refreshColors()

        canvas.drawRoundRect(RectF(0f, 0f, w, h), 20f, 20f, bgPaint)
        drawGrid(canvas, w, h)

        val hasSource = elements.any { it.type != ElemType.COMPASS }
        if (hasSource) {
            drawFieldVectorGrid(canvas, w, h)
        }

        val unit = min(w, h)
        for (el in elements) {
            val cx = el.x * w; val cy = el.y * h
            val selected = el.id == selectedId
            when (el.type) {
                ElemType.BAR_MAGNET -> drawBarMagnet(canvas, el, cx, cy, unit, selected)
                ElemType.SOLENOID -> drawSolenoid(canvas, el, cx, cy, unit, selected)
                ElemType.WIRE -> drawWire(canvas, el, cx, cy, unit, selected)
                ElemType.COMPASS -> drawCompass(canvas, el, cx, cy, w, h, selected)
                ElemType.COIL_G -> drawCoilG(canvas, el, cx, cy, w, h, unit, selected)
            }
        }
    }

    private fun drawFieldVectorGrid(canvas: Canvas, w: Float, h: Float) {
        // Subtle proportional vector field arrows everywhere so superposition is immediately visible!
        val cols = 9
        val rows = 6
        val dx = w / (cols + 1)
        val dy = h / (rows + 1)
        for (r in 1..rows) {
            for (c in 1..cols) {
                val px = c * dx
                val py = r * dy
                val (bx, by) = totalField(px, py, w, h)
                val mag = hypot(bx, by)
                if (mag < 0.005f) continue
                val ux = bx / mag
                val uy = by / mag
                val alpha = ((mag * 420f).toInt()).coerceIn(45, 195)
                val col = Color.argb(alpha, 6, 182, 212)
                val len = (10f + mag * 30f).coerceIn(10f, 20f)
                linePaint.color = col
                linePaint.strokeWidth = 2f
                canvas.drawLine(px - ux * len * 0.5f, py - uy * len * 0.5f, px + ux * len * 0.5f, py + uy * len * 0.5f, linePaint)
                drawArrowHead(canvas, px + ux * len * 0.5f, py + uy * len * 0.5f, atan2(uy, ux), col, 6.2f)
            }
        }
    }

    private fun drawBarMagnet(canvas: Canvas, el: MagElem, cx: Float, cy: Float, unit: Float, selected: Boolean) {
        val halfW = unit * 0.16f
        val halfH = unit * 0.055f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(el.angleDeg)
        if (selected) {
            canvas.drawRoundRect(RectF(-halfW - 7f, -halfH - 7f, halfW + 7f, halfH + 7f), 11f, 11f, selectPaint)
        }
        val leftN = el.dir < 0
        fillPaint.color = if (leftN) redN else blueS
        canvas.drawRoundRect(RectF(-halfW, -halfH, 0f, halfH), 7f, 7f, fillPaint)
        canvas.drawRect(-7f, -halfH, 0f, halfH, fillPaint)

        fillPaint.color = if (leftN) blueS else redN
        canvas.drawRoundRect(RectF(0f, -halfH, halfW, halfH), 7f, 7f, fillPaint)
        canvas.drawRect(0f, -halfH, 7f, halfH, fillPaint)

        strokePaint.color = Color.argb(130, 255, 255, 255); strokePaint.strokeWidth = 1.8f
        canvas.drawRoundRect(RectF(-halfW, -halfH, halfW, halfH), 7f, 7f, strokePaint)

        textPaint.color = Color.WHITE; textPaint.textSize = halfH * 1.15f; textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val ty = -(fm.ascent + fm.descent) / 2f
        canvas.drawText(if (leftN) "N" else "S", -halfW * 0.5f, ty, textPaint)
        canvas.drawText(if (leftN) "S" else "N", halfW * 0.5f, ty, textPaint)
        canvas.restore()

        textPaint.color = ContextCompat.getColor(context, R.color.canvas_text)
        textPaint.textSize = 18f; textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(getTag(el), cx, cy - halfH - 12f, textPaint)
    }

    private fun drawSolenoid(canvas: Canvas, el: MagElem, cx: Float, cy: Float, unit: Float, selected: Boolean) {
        val halfW = unit * 0.19f
        val halfH = unit * 0.085f
        val rightIsN = el.dir >= 0
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(el.angleDeg)
        if (selected) {
            canvas.drawRoundRect(RectF(-halfW - 8f, -halfH - 8f, halfW + 8f, halfH + 8f), 12f, 12f, selectPaint)
        }
        fillPaint.color = Color.argb(40, 148, 163, 184)
        canvas.drawRoundRect(RectF(-halfW, -halfH * 0.72f, halfW, halfH * 0.72f), 8f, 8f, fillPaint)

        val loops = 6
        val dx = (halfW * 2f) / loops
        strokePaint.color = amberI; strokePaint.strokeWidth = 4.2f
        for (i in 0 until loops) {
            val lx = -halfW + i * dx
            val rect = RectF(lx - dx * 0.14f, -halfH * 0.85f, lx + dx * 0.54f, halfH * 0.85f)
            canvas.drawArc(rect, -90f, 180f, false, strokePaint)
            if (el.strength > 0.1f) {
                val arrowAng = if (rightIsN) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
                drawArrowHead(canvas, rect.right - 1f, 0f, arrowAng, Color.parseColor("#FEF08A"), 6.5f)
            }
        }
        textPaint.textSize = 18f; textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = if (rightIsN) blueS else redN
        canvas.drawText(if (rightIsN) "S" else "N", -halfW - 14f, 6f, textPaint)
        textPaint.color = if (rightIsN) redN else blueS
        canvas.drawText(if (rightIsN) "N" else "S", halfW + 14f, 6f, textPaint)
        canvas.restore()

        textPaint.color = ContextCompat.getColor(context, R.color.canvas_marker_text)
        textPaint.textSize = 22f; textPaint.isFakeBoldText = true; textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("${getTag(el)} (${if (rightIsN) "↓" else "↑"})", cx, cy - halfH - 14f, textPaint)
    }

    private fun drawWire(canvas: Canvas, el: MagElem, cx: Float, cy: Float, unit: Float, selected: Boolean) {
        val r = unit * 0.055f
        if (selected) canvas.drawCircle(cx, cy, r + 9f, selectPaint)
        // Concentric dashed field ring hint
        val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.8f
            color = Color.argb(120, 6, 182, 212)
            pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }
        canvas.drawCircle(cx, cy, r * 2.1f, ringP)
        fillPaint.color = ContextCompat.getColor(context, R.color.canvas_surface)
        canvas.drawCircle(cx, cy, r, fillPaint)
        strokePaint.color = amberI; strokePaint.strokeWidth = 3f
        canvas.drawCircle(cx, cy, r, strokePaint)
        if (el.dir >= 0) {
            // ⊙ out of page
            fillPaint.color = amberI
            canvas.drawCircle(cx, cy, r * 0.28f, fillPaint)
        } else {
            // ⊗ into page
            val d = r * 0.45f
            canvas.drawLine(cx - d, cy - d, cx + d, cy + d, strokePaint)
            canvas.drawLine(cx - d, cy + d, cx + d, cy - d, strokePaint)
        }
        textPaint.color = amberI; textPaint.textSize = 18f; textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("${getTag(el)} ${if (el.dir >= 0) "⊙" else "⊗"}", cx, cy - r - 10f, textPaint)
    }


    private fun drawCoilG(canvas: Canvas, el: MagElem, cx: Float, cy: Float, w: Float, h: Float, unit: Float, selected: Boolean) {
        val (bx, by) = totalField(cx, cy, w, h)
        val flux = bx * 0.5f + hypot(bx, by) * 0.15f
        val now = System.currentTimeMillis()
        val dt = ((now - lastCoilTimeMs).coerceIn(16L, 200L)) / 1000f
        lastCoilTimeMs = now
        val prev = lastFluxMap[el.id] ?: flux
        lastFluxMap[el.id] = flux
        val rawEmf = -(flux - prev) / dt * 0.35f
        val oldEmf = coilEmfMap[el.id] ?: 0f
        val emf = (oldEmf * 0.72f + rawEmf * 0.28f).coerceIn(-5f, 5f)
        coilEmfMap[el.id] = emf
        if (abs(emf) > 0.04f) postInvalidateDelayed(33L)

        val halfW = unit * 0.12f; val halfH = unit * 0.12f
        if (selected) {
            canvas.drawRoundRect(RectF(cx - halfW - 8f, cy - halfH - 8f, cx + halfW + 8f, cy + halfH + 8f), 12f, 12f, selectPaint)
        }
        val loops = 5; val dx = (halfW * 2f) / loops
        strokePaint.color = if (abs(emf) > 0.15f) Color.parseColor("#10B981") else amberI
        strokePaint.strokeWidth = 4.5f
        for (i in 0 until loops) {
            val lx = cx - halfW + i * dx
            val rect = RectF(lx - dx * 0.14f, cy - halfH * 0.65f, lx + dx * 0.54f, cy + halfH * 0.65f)
            canvas.drawArc(rect, -90f, 180f, false, strokePaint)
        }
        val gr = unit * 0.072f; val gx = cx; val gy = cy - halfH * 1.15f
        fillPaint.color = ContextCompat.getColor(context, R.color.canvas_surface)
        canvas.drawCircle(gx, gy, gr, fillPaint)
        strokePaint.color = if (abs(emf) > 0.15f) Color.parseColor("#10B981") else ContextCompat.getColor(context, R.color.canvas_stroke)
        strokePaint.strokeWidth = 2.6f
        canvas.drawCircle(gx, gy, gr, strokePaint)

        val deflDeg = (emf * 16f).coerceIn(-65f, 65f)
        val nr = Math.toRadians((-90.0 + deflDeg))
        strokePaint.color = amberI; strokePaint.strokeWidth = 2.8f
        canvas.drawLine(gx, gy + gr * 0.2f, gx + (cos(nr) * gr * 0.7f).toFloat(), gy + gr * 0.2f + (sin(nr) * gr * 0.7f).toFloat(), strokePaint)
        textPaint.color = ContextCompat.getColor(context, R.color.canvas_text)
        textPaint.textSize = 16f; textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("G", gx, gy + gr * 0.72f, textPaint)
    }

    private fun drawCompass(canvas: Canvas, el: MagElem, cx: Float, cy: Float, w: Float, h: Float, selected: Boolean) {
        val r = min(w, h) * 0.068f
        if (selected) canvas.drawCircle(cx, cy, r + 8f, selectPaint)
        val (bx, by) = totalField(cx, cy, w, h)
        val angle = if (hypot(bx, by) > 0.001f) atan2(by, bx) else -PI.toFloat() / 2f

        fillPaint.color = ContextCompat.getColor(context, R.color.canvas_surface)
        canvas.drawCircle(cx, cy, r, fillPaint)
        strokePaint.color = violet; strokePaint.strokeWidth = 2.8f
        canvas.drawCircle(cx, cy, r, strokePaint)

        val pN = Path()
        pN.moveTo(cx + cos(angle) * r * 0.78f, cy + sin(angle) * r * 0.78f)
        pN.lineTo(cx + cos(angle + 1.57f) * r * 0.24f, cy + sin(angle + 1.57f) * r * 0.24f)
        pN.lineTo(cx + cos(angle - 1.57f) * r * 0.24f, cy + sin(angle - 1.57f) * r * 0.24f)
        pN.close()
        fillPaint.color = redN; canvas.drawPath(pN, fillPaint)

        val pS = Path()
        pS.moveTo(cx - cos(angle) * r * 0.78f, cy - sin(angle) * r * 0.78f)
        pS.lineTo(cx + cos(angle + 1.57f) * r * 0.24f, cy + sin(angle + 1.57f) * r * 0.24f)
        pS.lineTo(cx + cos(angle - 1.57f) * r * 0.24f, cy + sin(angle - 1.57f) * r * 0.24f)
        pS.close()
        fillPaint.color = blueS; canvas.drawPath(pS, fillPaint)

        fillPaint.color = Color.WHITE; canvas.drawCircle(cx, cy, 3f, fillPaint)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        return super.dispatchTouchEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                var best: MagElem? = null
                var bestD = min(w, h) * 0.16f
                for (el in elements.asReversed()) {
                    val d = hypot(el.x * w - event.x, el.y * h - event.y)
                    if (d < bestD) { bestD = d; best = el }
                }
                if (best != null) {
                    selectedId = best.id
                    dragId = best.id
                    dragOffX = best.x * w - event.x
                    dragOffY = best.y * h - event.y
                    onSelectionChanged?.invoke(best)
                    notifyMetrics()
                    parent?.requestDisallowInterceptTouchEvent(true)
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val el = elements.firstOrNull { it.id == dragId } ?: return false
                el.x = ((event.x + dragOffX) / w).coerceIn(0.08f, 0.92f)
                el.y = ((event.y + dragOffY) / h).coerceIn(0.10f, 0.90f)
                notifyMetrics()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragId = -1
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    fun notifyMetrics() {
        val en = LangManager.isEnglish
        val w = width.toFloat().coerceAtLeast(360f)
        val h = height.toFloat().coerceAtLeast(280f)
        val compass = elements.firstOrNull { it.type == ElemType.COMPASS && it.id == selectedId }
            ?: elements.firstOrNull { it.type == ElemType.COMPASS }

        val list = mutableListOf<MagMetric>()
        list.add(MagMetric(if (en) "Parts" else "Số dụng cụ", "${elements.size}", "#10B981"))
        if (compass != null) {
            val (bx, by) = totalField(compass.x * w, compass.y * h, w, h)
            val deg = ((-Math.toDegrees(atan2(by, bx).toDouble())).roundToInt() + 360) % 360
            val relB = (hypot(bx, by) * 120f).coerceIn(0f, 99.9f)
            list.add(MagMetric(if (en) "Angle <i>B⃗</i>" else "Góc <i>B⃗</i>", "$deg°", "#06B6D4"))
            list.add(MagMetric("<i>B</i>", "%.1f mT".format(relB), "#F59E0B"))
        } else {
            list.add(MagMetric(if (en) "Sources" else "Nguồn từ", "${elements.count { it.type != ElemType.COMPASS }}", "#06B6D4"))
        }
        val status = if (en) {
            "Drag parts freely • Tap + Add to combine fields"
        } else {
            "Kéo thả tự do • Nhấn + Thêm để chồng chập từ trường"
        }
        onMetricsUpdated?.invoke(list, status, "#06B6D4")
    }
}
