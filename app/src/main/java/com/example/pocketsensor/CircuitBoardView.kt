package com.example.pocketsensor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.*

class CircuitBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class CompType {
        BATTERY, WIRE, RESISTOR, RHEOSTAT, BULB, SWITCH, AMMETER, VOLTMETER
    }

    data class CircuitComp(
        val id: Int,
        var type: CompType,
        var c1: Int, var r1: Int, // grid node 1
        var c2: Int, var r2: Int, // grid node 2
        var voltageV: Float = 12f,    // BATTERY E
        var internalR: Float = 1f,    // BATTERY r
        var resistance: Float = 10f,  // RESISTOR / RHEOSTAT
        var ratedU: Float = 6f,       // BULB Uđm
        var ratedP: Float = 3f,       // BULB Pđm
        var switchClosed: Boolean = true,
        // Solved live values
        var liveI: Float = 0f,
        var liveU: Float = 0f,
        var liveP: Float = 0f
    ) {
        fun effectiveR(): Float = when (type) {
            CompType.WIRE, CompType.AMMETER -> 0.001f
            CompType.VOLTMETER -> 1_000_000f
            CompType.SWITCH -> if (switchClosed) 0.001f else 1_000_000_000f
            CompType.RESISTOR, CompType.RHEOSTAT -> resistance.coerceAtLeast(0.05f)
            CompType.BULB -> {
                val r = (ratedU * ratedU) / ratedP.coerceAtLeast(0.01f)
                r.coerceAtLeast(0.1f)
            }
            CompType.BATTERY -> internalR.coerceAtLeast(0.01f)
        }
    }

    data class CircuitMetric(val labelHtml: String, val value: String, val accentHex: String)

    private val cols = 5
    private val rows = 4

    val components = mutableListOf<CircuitComp>()
    var selectedId: Int = -1
        set(value) { field = value; invalidate() }
    private var nextId = 1

    var onSelectionChanged: ((CircuitComp?) -> Unit)? = null
    var onMetricsUpdated: ((List<CircuitMetric>, String, String) -> Unit)? = null

    private var dragCompId = -1
    private var dragEnd = 0 // 0=move whole, 1=node1, 2=node2
    private var lastTouchCol = 0
    private var lastTouchRow = 0
    private var animPhase = 0f
    private var wireStartNode: Pair<Int, Int>? = null
    private var downOnNode: Pair<Int, Int>? = null
    private var downX = 0f
    private var downY = 0f
    private var didDrag = false
    private var hasActiveCurrent = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val selectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#10B981")
        pathEffect = DashPathEffect(floatArrayOf(9f, 6f), 0f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
        isFakeBoldText = true
    }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F59E0B")
    }

    init {
        loadDefaultCircuit()
    }

    fun loadDefaultCircuit() {
        components.clear()
        nextId = 1
        // Clean textbook closed loop: Battery (bottom), Switch K (left), Bulb (top-left), Resistor (top-right), Ammeter (right)
        components.add(CircuitComp(nextId++, CompType.BATTERY, 1, 3, 3, 3, voltageV = 12f, internalR = 1f))
        components.add(CircuitComp(nextId++, CompType.WIRE, 0, 3, 1, 3))
        components.add(CircuitComp(nextId++, CompType.SWITCH, 0, 1, 0, 3, switchClosed = true))
        components.add(CircuitComp(nextId++, CompType.BULB, 0, 1, 2, 1, ratedU = 6f, ratedP = 3f))
        components.add(CircuitComp(nextId++, CompType.RESISTOR, 2, 1, 4, 1, resistance = 11f))
        components.add(CircuitComp(nextId++, CompType.AMMETER, 4, 1, 4, 3))
        components.add(CircuitComp(nextId++, CompType.WIRE, 3, 3, 4, 3))
        wireStartNode = null
        selectedId = components.first { it.type == CompType.BULB }.id
        solveAndNotify()
        onSelectionChanged?.invoke(getSelected())
        invalidate()
    }

    fun addComponent(type: CompType) {
        val c1 = (components.size % 3) + 1
        val r1 = (components.size / 3) % 3
        val c2 = (c1 + 1).coerceAtMost(cols - 1)
        val comp = CircuitComp(nextId++, type, c1, r1, c2, r1)
        components.add(comp)
        selectedId = comp.id
        solveAndNotify()
        onSelectionChanged?.invoke(comp)
        invalidate()
    }

    fun deleteSelected(): Boolean {
        val removed = components.removeAll { it.id == selectedId }
        selectedId = components.lastOrNull()?.id ?: -1
        solveAndNotify()
        onSelectionChanged?.invoke(getSelected())
        invalidate()
        return removed
    }

    fun rotateSelected() {
        val c = getSelected() ?: return
        val dc = c.c2 - c.c1
        val dr = c.r2 - c.r1
        // 90° rotate around node1
        val nc2 = (c.c1 - dr).coerceIn(0, cols - 1)
        val nr2 = (c.r1 + dc).coerceIn(0, rows - 1)
        if (nc2 != c.c1 || nr2 != c.r1) {
            c.c2 = nc2; c.r2 = nr2
        } else {
            val fc2 = (c.c1 + 1).coerceIn(0, cols - 1)
            c.c2 = if (fc2 != c.c1) fc2 else (c.c1 - 1).coerceAtLeast(0)
            c.r2 = c.r1
        }
        solveAndNotify()
        invalidate()
    }

    fun getSelected(): CircuitComp? = components.firstOrNull { it.id == selectedId }

    fun getDisplayTag(comp: CircuitComp): String {
        val base = when (comp.type) {
            CompType.BATTERY -> "E"
            CompType.RESISTOR -> "R"
            CompType.RHEOSTAT -> "Rb"
            CompType.BULB -> if (LangManager.isEnglish) "B" else "Đ"
            CompType.SWITCH -> "K"
            CompType.AMMETER -> "A"
            CompType.VOLTMETER -> "V"
            CompType.WIRE -> return ""
        }
        val same = components.filter { it.type == comp.type }
        if (same.size <= 1) return base
        val idx = same.indexOfFirst { it.id == comp.id } + 1
        return "$base$idx"
    }

    private fun padX(w: Float) = w * 0.10f
    private fun padY(h: Float) = h * 0.14f
    private fun cellW(w: Float) = (w - 2f * padX(w)) / (cols - 1)
    private fun cellH(h: Float) = (h - 2f * padY(h)) / (rows - 1)
    private fun nodeX(c: Int, w: Float) = padX(w) + c * cellW(w)
    private fun nodeY(r: Int, h: Float) = padY(h) + r * cellH(h)

    /** Real Modified Nodal Analysis (DC) using Gaussian elimination with partial pivoting */
    fun solveAndNotify() {
        components.forEach { it.liveI = 0f; it.liveU = 0f; it.liveP = 0f }

        val nodeMap = mutableMapOf<Pair<Int, Int>, Int>()
        fun nodeId(c: Int, r: Int): Int = nodeMap.getOrPut(c to r) { nodeMap.size }

        for (comp in components) {
            nodeId(comp.c1, comp.r1)
            nodeId(comp.c2, comp.r2)
        }

        val battery = components.firstOrNull { it.type == CompType.BATTERY }
        val n = nodeMap.size
        if (battery == null || n < 2) {
            hasActiveCurrent = false
            onMetricsUpdated?.invoke(
                emptyList(),
                if (LangManager.isEnglish) "Add a power source (E, r)" else "Thêm nguồn điện (E, r)",
                "#94A3B8"
            )
            return
        }

        // Ground at battery negative terminal (node 1 of battery)
        val gnd = nodeId(battery.c1, battery.r1)
        val activeNodes = (0 until n).filter { it != gnd }
        val idxMap = activeNodes.withIndex().associate { it.value to it.index }
        val m = activeNodes.size

        val A = Array(m) { DoubleArray(m) }
        val b = DoubleArray(m)

        for (comp in components) {
            val u = nodeId(comp.c1, comp.r1)
            val v = nodeId(comp.c2, comp.r2)
            if (u == v) continue
            val g = 1.0 / comp.effectiveR().toDouble()
            val iu = idxMap[u]
            val iv = idxMap[v]

            if (iu != null) A[iu][iu] += g
            if (iv != null) A[iv][iv] += g
            if (iu != null && iv != null) {
                A[iu][iv] -= g
                A[iv][iu] -= g
            }

            if (comp.type == CompType.BATTERY) {
                // Norton equivalent: current E / r from node1 (u) into node2 (v)
                val isrc = comp.voltageV.toDouble() / comp.effectiveR().toDouble()
                if (iv != null) b[iv] += isrc
                if (iu != null) b[iu] -= isrc
            }
        }

        val voltages = DoubleArray(n)
        val sol = solveLinear(A, b)
        if (sol != null) {
            activeNodes.forEachIndexed { i, nid -> voltages[nid] = sol[i] }
        }

        var totalP = 0f
        for (comp in components) {
            val u = nodeId(comp.c1, comp.r1)
            val v = nodeId(comp.c2, comp.r2)
            val du = (voltages[v] - voltages[u]).toFloat() // V2 - V1
            if (comp.type == CompType.BATTERY) {
                val r = comp.effectiveR()
                val iOut = ((comp.voltageV - du) / r)
                comp.liveI = iOut
                comp.liveU = du
                comp.liveP = (comp.voltageV * abs(iOut))
            } else {
                val r = comp.effectiveR()
                comp.liveU = abs(du)
                comp.liveI = (voltages[u] - voltages[v]).toFloat() / r
                comp.liveP = abs(du * comp.liveI)
                totalP += comp.liveP
            }
        }

        val iMain = abs(battery.liveI)
        hasActiveCurrent = iMain > 0.005f
        val uExt = abs(battery.liveU)
        val rEq = if (iMain > 0.001f) uExt / iMain else Float.POSITIVE_INFINITY
        val eff = if (battery.voltageV > 0.01f && iMain > 0.001f) (uExt / battery.voltageV * 100f).coerceIn(0f, 100f) else 0f

        val metrics = listOf(
            CircuitMetric("<i>I</i>", "%.2f A".format(iMain), "#F59E0B"),
            CircuitMetric("<i>U</i><sub>N</sub>", "%.2f V".format(uExt), "#06B6D4"),
            CircuitMetric("<i>R</i><sub>td</sub>", if (rEq.isFinite()) "%.1f Ω".format(rEq) else "∞", "#10B981"),
            CircuitMetric("<i>P</i>", "%.2f W".format(totalP), "#34D399")
        )
        val badge = if (hasActiveCurrent) {
            (if (LangManager.isEnglish) "Closed circuit • η = %.0f%%" else "Mạch kín • Hiệu suất H = %.0f%%").format(eff)
        } else {
            if (LangManager.isEnglish) "Open circuit (I = 0)" else "Mạch hở (I = 0 A)"
        }
        onMetricsUpdated?.invoke(metrics, badge, if (hasActiveCurrent) "#10B981" else "#94A3B8")
    }

    private fun solveLinear(A: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val M = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) A[r][c] else b[r] } }
        for (i in 0 until n) {
            var pivot = i
            for (r in i + 1 until n) if (abs(M[r][i]) > abs(M[pivot][i])) pivot = r
            if (abs(M[pivot][i]) < 1e-12) continue
            val tmp = M[i]; M[i] = M[pivot]; M[pivot] = tmp
            val div = M[i][i]
            for (c in i..n) M[i][c] /= div
            for (r in 0 until n) {
                if (r == i) continue
                val f = M[r][i]
                for (c in i..n) M[r][c] -= f * M[i][c]
            }
        }
        return DoubleArray(n) { i -> M[i][n] }
    }

    private fun refreshColors() {
        bgPaint.color = ContextCompat.getColor(context, R.color.canvas_bg)
        gridPaint.color = ContextCompat.getColor(context, R.color.canvas_grid)
        val isDark = Color.red(bgPaint.color) < 80
        chipBgPaint.color = if (isDark) Color.argb(220, 22, 27, 38) else Color.argb(235, 255, 255, 255)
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
        val x = event.x; val y = event.y

        // Nearest grid node helper
        val nearC = (((x - padX(w)) / cellW(w)).roundToInt()).coerceIn(0, cols - 1)
        val nearR = (((y - padY(h)) / cellH(h)).roundToInt()).coerceIn(0, rows - 1)
        val dNearNode = hypot(nodeX(nearC, w) - x, nodeY(nearR, h) - y)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y
                didDrag = false
                downOnNode = if (dNearNode < 42f) (nearC to nearR) else null

                // Hit test endpoints first, then component center
                var bestComp: CircuitComp? = null
                var bestDist = 72f
                var bestEnd = 0
                for (c in components.asReversed()) {
                    val x1 = nodeX(c.c1, w); val y1 = nodeY(c.r1, h)
                    val x2 = nodeX(c.c2, w); val y2 = nodeY(c.r2, h)
                    val d1 = hypot(x1 - x, y1 - y)
                    val d2 = hypot(x2 - x, y2 - y)
                    val dm = hypot((x1 + x2) * 0.5f - x, (y1 + y2) * 0.5f - y)
                    if (dm < bestDist) { bestDist = dm; bestComp = c; bestEnd = 0 }
                    if (d1 < 42f && d1 < bestDist) { bestDist = d1; bestComp = c; bestEnd = 1 }
                    if (d2 < 42f && d2 < bestDist) { bestDist = d2; bestComp = c; bestEnd = 2 }
                }

                if (bestComp != null) {
                    if (bestComp.type == CompType.SWITCH && bestEnd == 0 && bestComp.id == selectedId && wireStartNode == null) {
                        bestComp.switchClosed = !bestComp.switchClosed
                        solveAndNotify()
                        invalidate()
                        downOnNode = null
                        return true
                    }
                    selectedId = bestComp.id
                    dragCompId = bestComp.id
                    dragEnd = bestEnd
                    lastTouchCol = nearC
                    lastTouchRow = nearR
                    onSelectionChanged?.invoke(bestComp)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    invalidate()
                    return true
                } else if (downOnNode != null) {
                    // Tapping an empty grid dot (for tap-to-wire)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                } else if (wireStartNode != null) {
                    // Tapping far outside cancels pending wire
                    wireStartNode = null
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(x - downX, y - downY) > 16f) didDrag = true
                val comp = components.firstOrNull { it.id == dragCompId } ?: return false
                if (!didDrag) return true
                if (nearC != lastTouchCol || nearR != lastTouchRow) {
                    wireStartNode = null
                    when (dragEnd) {
                        1 -> if (nearC != comp.c2 || nearR != comp.r2) { comp.c1 = nearC; comp.r1 = nearR }
                        2 -> if (nearC != comp.c1 || nearR != comp.r1) { comp.c2 = nearC; comp.r2 = nearR }
                        else -> {
                            val dc = nearC - lastTouchCol; val dr = nearR - lastTouchRow
                            val nc1 = comp.c1 + dc; val nr1 = comp.r1 + dr
                            val nc2 = comp.c2 + dc; val nr2 = comp.r2 + dr
                            if (nc1 in 0 until cols && nc2 in 0 until cols && nr1 in 0 until rows && nr2 in 0 until rows) {
                                comp.c1 = nc1; comp.r1 = nr1; comp.c2 = nc2; comp.r2 = nr2
                            }
                        }
                    }
                    lastTouchCol = nearC; lastTouchRow = nearR
                    solveAndNotify()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tapNode = downOnNode
                if (!didDrag && event.actionMasked == MotionEvent.ACTION_UP && tapNode != null) {
                    val startNode = wireStartNode
                    if (startNode == null) {
                        wireStartNode = tapNode
                    } else if (startNode == tapNode) {
                        wireStartNode = null
                    } else {
                        val exists = components.any {
                            it.type == CompType.WIRE &&
                                ((it.c1 to it.r1 == startNode && it.c2 to it.r2 == tapNode) ||
                                 (it.c1 to it.r1 == tapNode && it.c2 to it.r2 == startNode))
                        }
                        if (!exists) {
                            val wire = CircuitComp(
                                nextId++, CompType.WIRE,
                                startNode.first, startNode.second,
                                tapNode.first, tapNode.second
                            )
                            components.add(wire)
                            selectedId = wire.id
                            onSelectionChanged?.invoke(wire)
                            solveAndNotify()
                        }
                        wireStartNode = null
                    }
                    invalidate()
                }
                dragCompId = -1
                downOnNode = null
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        refreshColors()

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Draw grid dots
        fillPaint.color = ContextCompat.getColor(context, R.color.canvas_tick)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                canvas.drawCircle(nodeX(c, w), nodeY(r, h), 5.5f, fillPaint)
            }
        }

        // Draw components
        for (comp in components) {
            drawComp(canvas, comp, w, h, comp.id == selectedId)
        }

        // Highlight pending tap-to-wire start terminal
        wireStartNode?.let { (sc, sr) ->
            val sx = nodeX(sc, w); val sy = nodeY(sr, h)
            val pulse = 15f + 5f * sin(animPhase * 2f * PI.toFloat())
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = Color.parseColor("#06B6D4")
            }
            canvas.drawCircle(sx, sy, pulse, ringPaint)
            fillPaint.color = Color.parseColor("#06B6D4")
            canvas.drawCircle(sx, sy, 8f, fillPaint)

            val hint = if (LangManager.isEnglish) {
                "Tap 2nd node/terminal to auto-wire"
            } else {
                "Chạm chốt thứ 2 để tự nối dây dẫn"
            }
            drawLabel(canvas, hint, w * 0.5f, 24f, Color.parseColor("#06B6D4"))
        }

        // Animate tiny current-flow dots if circuit is closed (or wireStartNode pulse)
        if (hasActiveCurrent || wireStartNode != null) {
            animPhase = (animPhase + 0.025f) % 1f
            postInvalidateDelayed(33L)
        }
    }

    private fun drawComp(canvas: Canvas, c: CircuitComp, w: Float, h: Float, selected: Boolean) {
        val x1 = nodeX(c.c1, w); val y1 = nodeY(c.r1, h)
        val x2 = nodeX(c.c2, w); val y2 = nodeY(c.r2, h)
        val mx = (x1 + x2) * 0.5f; val my = (y1 + y2) * 0.5f
        val len = hypot(x2 - x1, y2 - y1).coerceAtLeast(1f)
        val ang = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()

        if (selected) {
            canvas.save()
            canvas.translate(mx, my)
            canvas.rotate(ang)
            canvas.drawRoundRect(RectF(-len * 0.48f, -26f, len * 0.48f, 26f), 12f, 12f, selectPaint)
            canvas.restore()
        }

        val activeColor = ContextCompat.getColor(context, R.color.canvas_stroke)
        wirePaint.color = activeColor

        when (c.type) {
            CompType.WIRE -> {
                canvas.drawLine(x1, y1, x2, y2, wirePaint)
            }
            CompType.BATTERY -> {
                canvas.drawLine(x1, y1, x1 + (x2 - x1) * 0.42f, y1 + (y2 - y1) * 0.42f, wirePaint)
                canvas.drawLine(x2 - (x2 - x1) * 0.42f, y2 - (y2 - y1) * 0.42f, x2, y2, wirePaint)
                canvas.save()
                canvas.translate(mx, my); canvas.rotate(ang)
                // Negative (short thick), Positive (long thin)
                wirePaint.color = Color.parseColor("#3B82F6"); wirePaint.strokeWidth = 7f
                canvas.drawLine(-8f, -12f, -8f, 12f, wirePaint)
                wirePaint.color = Color.parseColor("#EF4444"); wirePaint.strokeWidth = 4.5f
                canvas.drawLine(8f, -22f, 8f, 22f, wirePaint)
                wirePaint.strokeWidth = 5f
                canvas.restore()
                val eTag = getDisplayTag(c); drawLabel(canvas, "$eTag: ${c.voltageV.toInt()}V", mx, my + 34f, Color.parseColor("#EF4444"))
            }
            CompType.RESISTOR, CompType.RHEOSTAT -> {
                canvas.drawLine(x1, y1, x1 + (x2 - x1) * 0.25f, y1 + (y2 - y1) * 0.25f, wirePaint)
                canvas.drawLine(x2 - (x2 - x1) * 0.25f, y2 - (y2 - y1) * 0.25f, x2, y2, wirePaint)
                canvas.save()
                canvas.translate(mx, my); canvas.rotate(ang)
                fillPaint.color = chipBgPaint.color
                val box = RectF(-len * 0.25f, -13f, len * 0.25f, 13f)
                canvas.drawRect(box, fillPaint)
                wirePaint.color = if (c.type == CompType.RHEOSTAT) Color.parseColor("#F59E0B") else Color.parseColor("#06B6D4")
                canvas.drawRect(box, wirePaint)
                if (c.type == CompType.RHEOSTAT) {
                    canvas.drawLine(-10f, -22f, 10f, 18f, wirePaint)
                }
                canvas.restore()
                val rTag = getDisplayTag(c); drawLabel(canvas, "$rTag: %.1fΩ".format(c.resistance), mx, my - 24f, Color.parseColor("#06B6D4"))
            }
            CompType.BULB -> {
                canvas.drawLine(x1, y1, x1 + (x2 - x1) * 0.35f, y1 + (y2 - y1) * 0.35f, wirePaint)
                canvas.drawLine(x2 - (x2 - x1) * 0.35f, y2 - (y2 - y1) * 0.35f, x2, y2, wirePaint)
                val ratio = (c.liveP / c.ratedP.coerceAtLeast(0.1f)).coerceIn(0f, 1.5f)
                if (ratio > 0.05f) {
                    fillPaint.color = if (ratio > 1.2f) Color.argb(120, 239, 68, 68) else Color.argb((ratio * 145).toInt().coerceIn(25, 160), 250, 204, 21)
                    canvas.drawCircle(mx, my, 24f + ratio * 10f, fillPaint)
                }
                fillPaint.color = chipBgPaint.color
                canvas.drawCircle(mx, my, 20f, fillPaint)
                wirePaint.color = if (ratio > 1.2f) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")
                canvas.drawCircle(mx, my, 20f, wirePaint)
                canvas.drawLine(mx - 12f, my - 12f, mx + 12f, my + 12f, wirePaint)
                canvas.drawLine(mx - 12f, my + 12f, mx + 12f, my - 12f, wirePaint)
                val bTag = getDisplayTag(c); drawLabel(canvas, "$bTag: %.1fW".format(c.liveP), mx, my - 28f, Color.parseColor("#F59E0B"))
            }
            CompType.SWITCH -> {
                canvas.drawLine(x1, y1, x1 + (x2 - x1) * 0.30f, y1 + (y2 - y1) * 0.30f, wirePaint)
                canvas.drawLine(x2 - (x2 - x1) * 0.30f, y2 - (y2 - y1) * 0.30f, x2, y2, wirePaint)
                val s1x = x1 + (x2 - x1) * 0.30f; val s1y = y1 + (y2 - y1) * 0.30f
                val s2x = x2 - (x2 - x1) * 0.30f; val s2y = y2 - (y2 - y1) * 0.30f
                wirePaint.color = if (c.switchClosed) Color.parseColor("#10B981") else Color.parseColor("#EF4444")
                if (c.switchClosed) {
                    canvas.drawLine(s1x, s1y, s2x, s2y, wirePaint)
                } else {
                    canvas.drawLine(s1x, s1y, s2x - 16f, s2y - 20f, wirePaint)
                }
                fillPaint.color = wirePaint.color
                canvas.drawCircle(s1x, s1y, 5f, fillPaint)
                canvas.drawCircle(s2x, s2y, 5f, fillPaint)
                drawLabel(canvas, getDisplayTag(c), mx + 22f, my + 6f, wirePaint.color)
            }
            CompType.AMMETER, CompType.VOLTMETER -> {
                val isA = c.type == CompType.AMMETER
                val col = if (isA) Color.parseColor("#10B981") else Color.parseColor("#10B981")
                canvas.drawLine(x1, y1, x1 + (x2 - x1) * 0.33f, y1 + (y2 - y1) * 0.33f, wirePaint)
                canvas.drawLine(x2 - (x2 - x1) * 0.33f, y2 - (y2 - y1) * 0.33f, x2, y2, wirePaint)
                fillPaint.color = chipBgPaint.color
                canvas.drawCircle(mx, my, 20f, fillPaint)
                wirePaint.color = col
                canvas.drawCircle(mx, my, 20f, wirePaint)
                textPaint.color = col
                val letter = if (isA) "A" else "V"
                canvas.drawText(letter, mx - 7f, my + 7f, textPaint)
                val valStr = if (isA) "%.2fA".format(abs(c.liveI)) else "%.1fV".format(c.liveU)
                drawLabel(canvas, "${getDisplayTag(c)}: $valStr", mx, my + 34f, col)
            }
        }

        // Animated current dots
        if (hasActiveCurrent && abs(c.liveI) > 0.01f && c.type != CompType.VOLTMETER) {
            val dir = if (c.liveI >= 0f) 1f else -1f
            val p = if (dir > 0f) animPhase else (1f - animPhase)
            val dx = x1 + (x2 - x1) * p
            val dy = y1 + (y2 - y1) * p
            canvas.drawCircle(dx, dy, 4.5f, dotPaint)
        }
    }

    private fun drawLabel(canvas: Canvas, txt: String, cx: Float, cy: Float, color: Int) {
        textPaint.textSize = 18f
        val tw = textPaint.measureText(txt)
        val rect = RectF(cx - tw * 0.5f - 7f, cy - 15f, cx + tw * 0.5f + 7f, cy + 7f)
        canvas.drawRoundRect(rect, 7f, 7f, chipBgPaint)
        textPaint.color = color
        canvas.drawText(txt, cx - tw * 0.5f, cy + 2f, textPaint)
        textPaint.textSize = 20f
    }
}
