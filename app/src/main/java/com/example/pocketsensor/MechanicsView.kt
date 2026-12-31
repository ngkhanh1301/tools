package com.example.pocketsensor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.*

class MechanicsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { PROJECTILE, PENDULUM, COLLISION, GRAVITY }
    enum class GravPreset { SOLAR, EARTH_MOON }
    enum class PendulumType { SIMPLE, SPRING }

    data class MechMetric(val labelHtml: String, val value: String, val accentHex: String)

    var mode: Mode = Mode.PROJECTILE
        set(value) {
            field = value
            resetSim()
        }

    var onMetricsUpdated: ((List<MechMetric>, String, String) -> Unit)? = null
    var onParamsChangedByTouch: (() -> Unit)? = null
    var onGravZoomChanged: ((Float) -> Unit)? = null
    private var lastMetricPostMs = 0L
    private var metricPostPending = false

    private fun postNotifyMetrics(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (metricPostPending || now - lastMetricPostMs < 90L)) return
        metricPostPending = true
        lastMetricPostMs = now
        post {
            metricPostPending = false
            notifyMetrics()
        }
    }

    var isRunning: Boolean = false
        private set
    private var lastFrameMs = 0L

    // --- Mode 1: Projectile ---
    var projV0 = 24f
    var projAngleDeg = 48f
    var projH0 = 4f
    var projG = 9.81f
    var projDrag = false
    private var projX = 0f
    private var projY = 4f
    private var projVx = 0f
    private var projVy = 0f
    private var projT = 0f
    private var projTrail = mutableListOf<Pair<Float, Float>>()
    private var prevProjTrail = listOf<Pair<Float, Float>>() // Ghost trail for comparison
    private var projLanded = false
    private var projMaxH = 0f
    private var projRange = 0f
    private var draggingAim = false

    // --- Mode 2: Pendulum / Spring ---
    var pendType: PendulumType = PendulumType.SIMPLE
    var pendLength = 1.2f
    var pendMass = 1.0f
    var pendAngleDeg = 35f
    var springK = 40f
    var springAmp = 0.25f
    var pendDamping = false
    private var pendT = 0f
    private var pendTrail = ArrayDeque<Pair<Float, Float>>(24)
    private var waveHistory = ArrayDeque<Float>(120)
    private var draggingBob = false

    // --- Mode 3: 1D Collision ---
    var colM1 = 2.0f
    var colM2 = 3.0f
    var colV1Init = 4.5f
    var colV2Init = -2.5f
    var colRestitution = 1.0f
    var colWallsEnabled = true
    private var colX1 = -2.3f
    private var colX2 = 2.1f
    private var colV1 = 4.5f
    private var colV2 = -2.5f
    private var colHits = 0
    private var colFlashAlpha = 0f
    private var colFlashX = 0f
    private var sparks = mutableListOf<Spark>()
    private var draggingBlock = 0 // 0=none, 1=m1, 2=m2

    private data class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float)

    // --- Mode 4: Cosmic Gravity ---
    var gravPreset: GravPreset = GravPreset.SOLAR
    var gravMassScale: Float = 1.0f
    var simSpeed: Float = 1.0f
    var gravSpeedScale: Float = 1.0f
    var gravZoom: Float = 1.0f
    private val gravScaleDetector by lazy {
        android.view.ScaleGestureDetector(context, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                gravZoom = (gravZoom * detector.scaleFactor).coerceIn(0.45f, 3.0f)
                onGravZoomChanged?.invoke(gravZoom)
                invalidate()
                return true
            }
        })
    }
    var gravShowTrails: Boolean = true
    var gravShowVectors: Boolean = true
    private data class Body(
        var name: String,
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        var rPx: Float, var color: Int,
        val trail: ArrayDeque<Pair<Float, Float>> = ArrayDeque(90)
    )
    private val gravBodies = mutableListOf<Body>()

    fun loadGravityPreset(preset: GravPreset = gravPreset) {
        gravPreset = preset
        gravBodies.clear()
        val gm = 18000f * gravMassScale
        if (preset == GravPreset.SOLAR) {
            val specs = listOf(
                Triple("Me", 52f, Color.parseColor("#94A3B8")),
                Triple("Ve", 78f, Color.parseColor("#F59E0B")),
                Triple("Ea", 108f, Color.parseColor("#3B82F6")),
                Triple("Ma", 138f, Color.parseColor("#EF4444"))
            )
            specs.forEachIndexed { idx, (name, dist, col) ->
                val v = sqrt(gm / dist)
                val ang = idx * 1.4f
                gravBodies.add(Body(name, cos(ang) * dist, sin(ang) * dist, -sin(ang) * v, cos(ang) * v, if (idx == 2) 7.5f else 5.5f + (idx % 2), col))
            }
        } else {
            val dist = 104f
            val v = sqrt(gm / dist)
            gravBodies.add(Body("Moon", dist, 0f, 0f, v, 8.5f, Color.parseColor("#CBD5E1")))
        }
        notifyMetrics()
        invalidate()
    }

    fun addGravitySatellite() {
        val gm = 18000f * gravMassScale
        val dist = (60f + Math.random() * 88f).toFloat()
        val ang = (Math.random() * Math.PI * 2.0).toFloat()
        val v = sqrt(gm / dist) * (0.94f + (Math.random() * 0.14f).toFloat())
        val cols = listOf("#06B6D4", "#34D399", "#F59E0B", "#EC4899", "#A78BFA")
        val col = Color.parseColor(cols[gravBodies.size % cols.size])
        gravBodies.add(Body("P${gravBodies.size + 1}", cos(ang) * dist, sin(ang) * dist, -sin(ang) * v, cos(ang) * v, 6f, col))
        notifyMetrics()
        invalidate()
    }

    // --- Paints ---
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val violet = Color.parseColor("#10B981")
    private val cyan = Color.parseColor("#06B6D4")
    private val amber = Color.parseColor("#F59E0B")
    private val green = Color.parseColor("#10B981")
    private val pink = Color.parseColor("#EC4899")

    init {
        resetSim()
    }

    fun startPause(): Boolean {
        if (mode == Mode.PROJECTILE && projLanded) {
            prevProjTrail = projTrail.toList()
            resetSim(keepGhost = true)
        }
        isRunning = !isRunning
        if (isRunning) {
            lastFrameMs = System.currentTimeMillis()
            postInvalidateOnAnimation()
        }
        notifyMetrics()
        return isRunning
    }

    fun resetSim(keepGhost: Boolean = false) {
        isRunning = false
        lastFrameMs = 0L

        if (mode == Mode.PROJECTILE && !keepGhost && projTrail.size > 5) {
            prevProjTrail = projTrail.toList()
        }

        val rad = Math.toRadians(projAngleDeg.toDouble())
        projX = 0f
        projY = projH0
        projVx = (projV0 * cos(rad)).toFloat()
        projVy = (projV0 * sin(rad)).toFloat()
        projT = 0f
        projLanded = false
        projTrail.clear()
        projTrail.add(projX to projY)
        val preview = computeProjectilePreview()
        projMaxH = preview.first
        projRange = preview.second

        pendT = 0f
        pendTrail.clear()
        waveHistory.clear()

        colX1 = -2.3f
        colX2 = 2.1f
        colV1 = colV1Init
        colV2 = colV2Init
        colHits = 0
        colFlashAlpha = 0f
        sparks.clear()

        gravZoom = 1.0f
        onGravZoomChanged?.invoke(gravZoom)
        loadGravityPreset(gravPreset)
        notifyMetrics()
        invalidate()
    }

    private fun spawnSparks(wx: Float, count: Int = 14) {
        for (i in 0 until count) {
            val ang = (Math.random() * Math.PI * 2.0).toFloat()
            val spd = (40f + Math.random() * 140f).toFloat()
            sparks.add(Spark(wx, 0f, cos(ang) * spd, sin(ang) * spd, 1.0f))
        }
    }

    private fun computeProjectilePreview(): Triple<Float, Float, Float> {
        val rad = Math.toRadians(projAngleDeg.toDouble())
        var vx = (projV0 * cos(rad)).toFloat()
        var vy = (projV0 * sin(rad)).toFloat()
        if (!projDrag) {
            val tUp = (vy / projG).coerceAtLeast(0f)
            val hMax = projH0 + (vy * vy) / (2f * projG)
            val disc = (vy * vy + 2f * projG * projH0).coerceAtLeast(0f)
            val tFlight = (vy + sqrt(disc)) / projG
            return Triple(hMax, vx * tFlight, tFlight.coerceAtLeast(tUp))
        }
        val dt = 0.02f
        val k = 0.015f
        var x = 0f; var y = projH0; var t = 0f; var maxH = projH0
        for (step in 0 until 2000) {
            val v = hypot(vx, vy)
            vx += (-k * v * vx) * dt
            vy += (-projG - k * v * vy) * dt
            x += vx * dt; y += vy * dt; t += dt
            if (y > maxH) maxH = y
            if (y <= 0f && t > 0.05f) break
        }
        return Triple(maxH, x.coerceAtLeast(0f), t)
    }

    private fun refreshColors() {
        bgPaint.color = ContextCompat.getColor(context, R.color.canvas_bg)
        gridPaint.color = ContextCompat.getColor(context, R.color.canvas_grid)
        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        chipBgPaint.color = ContextCompat.getColor(context, R.color.canvas_badge_bg)
    }

    private fun drawGrid(canvas: Canvas, w: Float, h: Float) {
        val step = 44f
        var x = step
        while (x < w) { canvas.drawLine(x, 0f, x, h, gridPaint); x += step }
        var y = step
        while (y < h) { canvas.drawLine(0f, y, w, y, gridPaint); y += step }
    }

    private fun drawChip(canvas: Canvas, text: String, cx: Float, cy: Float, accentColor: Int) {
        textPaint.textSize = 20f
        textPaint.textAlign = Paint.Align.CENTER
        val tw = textPaint.measureText(text)
        val padX = 10f; val padY = 5f
        val rect = RectF(cx - tw / 2f - padX, cy - 15f - padY, cx + tw / 2f + padX, cy + 7f + padY)
        canvas.drawRoundRect(rect, 10f, 10f, chipBgPaint)
        strokePaint.color = accentColor
        strokePaint.strokeWidth = 1.5f
        canvas.drawRoundRect(rect, 10f, 10f, strokePaint)
        textPaint.color = accentColor
        canvas.drawText(text, cx, cy + 2f, textPaint)
    }

    private fun drawArrow(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, widthPx: Float = 4f) {
        strokePaint.color = color
        strokePaint.strokeWidth = widthPx
        canvas.drawLine(x1, y1, x2, y2, strokePaint)
        val ang = atan2(y2 - y1, x2 - x1)
        val sz = 11f
        fillPaint.color = color
        val p = Path()
        p.moveTo(x2, y2)
        p.lineTo(x2 - cos(ang - 0.5f) * sz, y2 - sin(ang - 0.5f) * sz)
        p.lineTo(x2 - cos(ang + 0.5f) * sz, y2 - sin(ang + 0.5f) * sz)
        p.close()
        canvas.drawPath(p, fillPaint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        refreshColors()

        if (isRunning) {
            val now = System.currentTimeMillis()
            val dt = ((now - lastFrameMs).coerceIn(1L, 40L)) / 1000f
            lastFrameMs = now
            stepPhysics(dt * simSpeed)
            postInvalidateOnAnimation()
        } else if (colFlashAlpha > 0f || sparks.isNotEmpty()) {
            colFlashAlpha = (colFlashAlpha - 0.05f).coerceAtLeast(0f)
            sparks.forEach { it.x += it.vx * 0.02f; it.y += it.vy * 0.02f; it.life -= 0.05f }
            sparks.removeAll { it.life <= 0f }
            postInvalidateDelayed(33L)
        }

        canvas.drawRoundRect(RectF(0f, 0f, w, h), 20f, 20f, bgPaint)
        drawGrid(canvas, w, h)

        when (mode) {
            Mode.PROJECTILE -> drawProjectile(canvas, w, h)
            Mode.PENDULUM -> drawPendulum(canvas, w, h)
            Mode.COLLISION -> drawCollision(canvas, w, h)
            Mode.GRAVITY -> drawGravity(canvas, w, h)
        }
    }

    private fun stepPhysics(dt: Float) {
        when (mode) {
            Mode.PROJECTILE -> {
                if (projLanded) return
                val sub = 4; val hDt = dt / sub
                val k = if (projDrag) 0.015f else 0f
                for (i in 0 until sub) {
                    val v = hypot(projVx, projVy)
                    projVx += (-k * v * projVx) * hDt
                    projVy += (-projG - k * v * projVy) * hDt
                    projX += projVx * hDt
                    projY += projVy * hDt
                    projT += hDt
                    if (projY > projMaxH) projMaxH = projY
                    if (projY <= 0f && projT > 0.04f) {
                        projY = 0f; projLanded = true; isRunning = false; postNotifyMetrics(force = true)
                        break
                    }
                }
                projTrail.add(projX to projY)
                postNotifyMetrics()
            }
            Mode.PENDULUM -> {
                pendT += dt
                val decay = if (pendDamping) exp(-0.18f * pendT) else 1f
                val value = if (pendType == PendulumType.SIMPLE) {
                    val omega = sqrt(projG / pendLength.coerceAtLeast(0.1f))
                    sin(Math.toRadians(pendAngleDeg.toDouble())).toFloat() * decay * cos(omega * pendT)
                } else {
                    val omega = sqrt(springK / pendMass.coerceAtLeast(0.1f))
                    decay * cos(omega * pendT)
                }
                waveHistory.addLast(value)
                if (waveHistory.size > 110) waveHistory.removeFirst()
                postNotifyMetrics()
            }
            Mode.GRAVITY -> {
                val gm = 18000f * gravMassScale
                val sub = 6
                val hDt = (dt * gravSpeedScale * 1.4f) / sub
                for (b in gravBodies) {
                    for (i in 0 until sub) {
                        val r2 = (b.x * b.x + b.y * b.y).coerceAtLeast(900f)
                        val r = sqrt(r2)
                        val aMag = -gm / r2
                        val ax = aMag * (b.x / r)
                        val ay = aMag * (b.y / r)
                        b.vx += ax * hDt
                        b.vy += ay * hDt
                        b.x += b.vx * hDt
                        b.y += b.vy * hDt
                    }
                    b.trail.addLast(b.x to b.y)
                    if (b.trail.size > 90) b.trail.removeFirst()
                }
                postNotifyMetrics()
            }
            Mode.COLLISION -> {
                val sub = 3; val hDt = dt / sub
                val minGap = 1.0f
                val wallLimit = 4.35f
                for (s in 0 until sub) {
                    colX1 += colV1 * hDt
                    colX2 += colV2 * hDt
                    if (colX2 - colX1 <= minGap && (colV1 - colV2) > 0f) {
                        val m1 = colM1; val m2 = colM2
                        val u1 = colV1; val u2 = colV2
                        val e = colRestitution
                        colV1 = ((m1 - e * m2) * u1 + (1f + e) * m2 * u2) / (m1 + m2)
                        colV2 = ((m2 - e * m1) * u2 + (1f + e) * m1 * u1) / (m1 + m2)
                        colHits++
                        val mid = (colX1 + colX2) * 0.5f
                        colX1 = mid - minGap * 0.5f
                        colX2 = mid + minGap * 0.5f
                        colFlashX = mid; colFlashAlpha = 1f
                        spawnSparks(mid, 16)
                    }
                    if (colWallsEnabled) {
                        if (colX1 < -wallLimit && colV1 < 0f) { colX1 = -wallLimit; colV1 = -colV1; spawnSparks(-wallLimit - 0.3f, 8) }
                        if (colX2 > wallLimit && colV2 > 0f) { colX2 = wallLimit; colV2 = -colV2; spawnSparks(wallLimit + 0.3f, 8) }
                    } else if (colX1 < -6.2f || colX2 > 6.2f) {
                        isRunning = false
                    }
                }
                if (colFlashAlpha > 0f) colFlashAlpha = (colFlashAlpha - dt * 2.8f).coerceAtLeast(0f)
                sparks.forEach { it.x += it.vx * dt; it.y += it.vy * dt; it.life -= dt * 2.4f }
                sparks.removeAll { it.life <= 0f }
                postNotifyMetrics()
            }
        }
    }

    private fun drawProjectile(canvas: Canvas, w: Float, h: Float) {
        val padL = 38f; val padR = 24f; val padB = 42f; val padT = 30f
        val (previewH, previewR, _) = computeProjectilePreview()
        val worldW = max(previewR * 1.15f, 12f)
        val worldH = max(previewH * 1.28f, 8f)
        val scale = min((w - padL - padR) / worldW, (h - padT - padB) / worldH)
        val groundY = h - padB

        fun wx(x: Float) = padL + x * scale
        fun wy(y: Float) = groundY - y * scale

        canvas.drawLine(padL - 8f, groundY, w - padR, groundY, axisPaint)
        canvas.drawLine(padL, padT, padL, groundY + 6f, axisPaint)

        // Ghost previous shot for comparison!
        if (prevProjTrail.size > 2) {
            val gPath = Path()
            gPath.moveTo(wx(prevProjTrail[0].first), wy(prevProjTrail[0].second))
            for (i in 1 until prevProjTrail.size) gPath.lineTo(wx(prevProjTrail[i].first), wy(prevProjTrail[i].second))
            val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.5f
                color = Color.argb(95, 245, 158, 11)
            }
            canvas.drawPath(gPath, ghostPaint)
        }

        // Theoretical preview
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.4f
            color = Color.argb(135, 139, 92, 246)
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val path = Path()
        val rad = Math.toRadians(projAngleDeg.toDouble())
        var pvx = (projV0 * cos(rad)).toFloat(); var pvy = (projV0 * sin(rad)).toFloat()
        var px = 0f; var py = projH0; val k = if (projDrag) 0.015f else 0f
        var apexX = 0f; var apexY = projH0
        path.moveTo(wx(px), wy(py))
        for (i in 0 until 600) {
            val v = hypot(pvx, pvy)
            pvx += (-k * v * pvx) * 0.04f; pvy += (-projG - k * v * pvy) * 0.04f
            px += pvx * 0.04f; py += pvy * 0.04f
            if (py > apexY) { apexY = py; apexX = px }
            if (py <= 0f) { path.lineTo(wx(px), wy(0f)); break }
            path.lineTo(wx(px), wy(py))
        }
        canvas.drawPath(path, dashPaint)

        fillPaint.color = amber
        canvas.drawCircle(wx(apexX), wy(apexY), 5.5f, fillPaint)
        val (syncMaxH, syncRange, _) = computeProjectilePreview()
        drawChip(canvas, "H=%.1fm".format(syncMaxH), wx(apexX).coerceIn(58f, w - 58f), (wy(apexY) - 22f).coerceAtLeast(24f), amber)
        drawChip(canvas, "L=%.1fm".format(syncRange), wx(px).coerceIn(58f, w - 58f), groundY + 24f, cyan)

        if (projTrail.size > 1) {
            val tPath = Path()
            tPath.moveTo(wx(projTrail[0].first), wy(projTrail[0].second))
            for (i in 1 until projTrail.size) tPath.lineTo(wx(projTrail[i].first), wy(projTrail[i].second))
            strokePaint.color = cyan; strokePaint.strokeWidth = 4f
            canvas.drawPath(tPath, strokePaint)
        }

        if (projH0 > 0.1f) {
            fillPaint.color = Color.argb(110, 148, 163, 184)
            canvas.drawRect(padL - 10f, wy(projH0), padL + 8f, groundY, fillPaint)
        }

        val bx = wx(projX); val by = wy(projY)
        fillPaint.color = Color.argb(90, 6, 182, 212)
        canvas.drawCircle(bx, by, 18f, fillPaint)
        fillPaint.color = cyan
        canvas.drawCircle(bx, by, 10f, fillPaint)
        fillPaint.color = Color.WHITE
        canvas.drawCircle(bx - 3f, by - 3f, 3f, fillPaint)

        val vScale = 2.4f
        drawArrow(canvas, bx, by, bx + projVx * vScale, by - projVy * vScale, amber, 4f)
        if (!isRunning && !projLanded) {
            drawChip(
                canvas,
                if (LangManager.isEnglish) "Drag arrow tip to aim" else "Kéo mũi tên để ngắm bắn",
                w * 0.68f, 24f, violet
            )
        }
    }

    private fun drawPendulum(canvas: Canvas, w: Float, h: Float) {
        val pivotX = w * 0.34f; val pivotY = 38f; val maxArm = h * 0.56f
        val decay = if (pendDamping) exp(-0.18f * pendT) else 1f
        val peRatio: Float; val keRatio: Float
        val bobX: Float; val bobY: Float

        if (pendType == PendulumType.SIMPLE) {
            val omega = sqrt(projG / pendLength.coerceAtLeast(0.1f))
            val thMax = Math.toRadians(pendAngleDeg.toDouble()).toFloat() * decay
            val th = thMax * cos(omega * pendT)
            val armPx = (maxArm * (0.48f + 0.50f * (pendLength / 2.5f))).coerceIn(80f, maxArm)
            bobX = pivotX + armPx * sin(th)
            bobY = pivotY + armPx * cos(th)

            axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
            canvas.drawLine(pivotX - 42f, pivotY, pivotX + 42f, pivotY, axisPaint)

            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2f
                color = Color.argb(100, 148, 163, 184)
                pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
            }
            canvas.drawLine(pivotX, pivotY, pivotX, pivotY + armPx + 20f, dash)

            // Fading motion trail
            if (isRunning) {
                pendTrail.addLast(bobX to bobY)
                if (pendTrail.size > 22) pendTrail.removeFirst()
            }
            pendTrail.forEachIndexed { idx, pt ->
                fillPaint.color = Color.argb((idx * 6).coerceAtMost(140), 139, 92, 246)
                canvas.drawCircle(pt.first, pt.second, 4f + idx * 0.25f, fillPaint)
            }

            strokePaint.color = Color.parseColor("#CBD5E1"); strokePaint.strokeWidth = 3f
            canvas.drawLine(pivotX, pivotY, bobX, bobY, strokePaint)

            val rBob = (14f + pendMass * 3f).coerceIn(14f, 26f)
            fillPaint.color = violet
            canvas.drawCircle(bobX, bobY, rBob, fillPaint)
            fillPaint.color = Color.WHITE
            canvas.drawCircle(bobX - rBob * 0.3f, bobY - rBob * 0.3f, 3.5f, fillPaint)

            val hRatio = ((1f - cos(th)) / (1f - cos(thMax)).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            peRatio = hRatio; keRatio = 1f - hRatio
        } else {
            val omega = sqrt(springK / pendMass.coerceAtLeast(0.1f))
            val disp = decay * cos(omega * pendT)
            val eqY = pivotY + maxArm * 0.56f
            val ampPx = (maxArm * 0.30f * (springAmp / 0.4f)).coerceIn(22f, maxArm * 0.34f)
            bobX = pivotX; bobY = eqY + disp * ampPx

            canvas.drawLine(pivotX - 42f, pivotY, pivotX + 42f, pivotY, axisPaint)
            val coils = 9; val sPath = Path(); sPath.moveTo(pivotX, pivotY)
            val segH = (bobY - 18f - pivotY) / coils
            for (i in 0 until coils) {
                sPath.lineTo(pivotX + (if (i % 2 == 0) 18f else -18f), pivotY + segH * (i + 0.5f))
            }
            sPath.lineTo(pivotX, bobY - 18f)
            strokePaint.color = amber; strokePaint.strokeWidth = 3.5f
            canvas.drawPath(sPath, strokePaint)

            val bw = 22f + pendMass * 3f
            fillPaint.color = cyan
            canvas.drawRoundRect(RectF(pivotX - bw, bobY - 18f, pivotX + bw, bobY + 18f), 8f, 8f, fillPaint)
            textPaint.color = Color.WHITE; textPaint.textSize = 18f; textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("%.1fkg".format(pendMass), pivotX, bobY + 6f, textPaint)

            peRatio = (disp * disp).coerceIn(0f, 1f); keRatio = 1f - peRatio
        }

        val rx = w * 0.62f; val barW = 28f; val barMaxH = h * 0.30f; val barBaseY = h * 0.46f
        fillPaint.color = Color.argb(45, 148, 163, 184)
        canvas.drawRoundRect(RectF(rx, barBaseY - barMaxH, rx + barW, barBaseY), 6f, 6f, fillPaint)
        canvas.drawRoundRect(RectF(rx + 46f, barBaseY - barMaxH, rx + 46f + barW, barBaseY), 6f, 6f, fillPaint)
        fillPaint.color = cyan
        canvas.drawRoundRect(RectF(rx, barBaseY - barMaxH * keRatio, rx + barW, barBaseY), 6f, 6f, fillPaint)
        fillPaint.color = amber
        canvas.drawRoundRect(RectF(rx + 46f, barBaseY - barMaxH * peRatio, rx + 46f + barW, barBaseY), 6f, 6f, fillPaint)

        textPaint.textSize = 18f; textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = cyan; canvas.drawText(if (LangManager.isEnglish) "KE" else "Wđ", rx + barW / 2f, barBaseY + 20f, textPaint)
        textPaint.color = amber; canvas.drawText(if (LangManager.isEnglish) "PE" else "Wt", rx + 46f + barW / 2f, barBaseY + 20f, textPaint)

        val gx1 = w * 0.54f; val gx2 = w - 18f; val gyMid = h * 0.78f; val gyAmp = h * 0.13f
        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        canvas.drawLine(gx1, gyMid, gx2, gyMid, axisPaint)
        if (waveHistory.size > 1) {
            val wp = Path(); val stepX = (gx2 - gx1) / 109f
            waveHistory.forEachIndexed { i, v ->
                val x = gx1 + i * stepX; val y = gyMid - v * gyAmp
                if (i == 0) wp.moveTo(x, y) else wp.lineTo(x, y)
            }
            strokePaint.color = green; strokePaint.strokeWidth = 3f
            canvas.drawPath(wp, strokePaint)
        }
        drawChip(canvas, "x(t)", gx1 + 26f, gyMid - gyAmp - 12f, green)
        if (!isRunning) {
            drawChip(canvas, if (LangManager.isEnglish) "Drag bob to pull" else "Kéo quả nặng để thả", w * 0.34f, h - 22f, violet)
        }
    }

    private fun drawCollision(canvas: Canvas, w: Float, h: Float) {
        val trackY = h * 0.64f; val cx = w * 0.5f; val scale = (w - 48f) / 10f

        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        axisPaint.strokeWidth = 5f
        canvas.drawLine(24f, trackY, w - 24f, trackY, axisPaint)

        if (colWallsEnabled) {
            fillPaint.color = Color.argb(140, 139, 92, 246)
            canvas.drawRoundRect(RectF(12f, trackY - 78f, 26f, trackY + 4f), 5f, 5f, fillPaint)
            canvas.drawRoundRect(RectF(w - 26f, trackY - 78f, w - 12f, trackY + 4f), 5f, 5f, fillPaint)
        }

        fun drawBlock(wx: Float, mass: Float, vel: Float, color: Int, label: String) {
            val px = cx + wx * scale
            val halfW = (24f + mass * 3.5f).coerceIn(24f, 44f)
            val bh = (46f + mass * 4f).coerceIn(46f, 68f)
            fillPaint.color = color
            canvas.drawRoundRect(RectF(px - halfW, trackY - bh, px + halfW, trackY), 10f, 10f, fillPaint)
            textPaint.color = Color.WHITE; textPaint.textSize = 20f; textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(label, px, trackY - bh * 0.52f, textPaint)
            textPaint.textSize = 16f
            canvas.drawText("%.1fkg".format(mass), px, trackY - bh * 0.22f, textPaint)

            if (abs(vel) > 0.05f) {
                val ax2 = px + vel * 16f
                drawArrow(canvas, px, trackY - bh - 18f, ax2, trackY - bh - 18f, color, 4f)
                drawChip(canvas, "%.1fm/s".format(vel), ((px + ax2) * 0.5f).coerceIn(48f, w - 48f), trackY - bh - 42f, color)
            }
        }

        drawBlock(colX1, colM1, colV1, cyan, "m₁")
        drawBlock(colX2, colM2, colV2, pink, "m₂")

        if (colFlashAlpha > 0.02f) {
            val mx = cx + colFlashX * scale
            strokePaint.color = Color.argb((colFlashAlpha * 210).toInt(), 250, 204, 21)
            strokePaint.strokeWidth = 4f
            canvas.drawCircle(mx, trackY - 30f, 18f + (1f - colFlashAlpha) * 34f, strokePaint)
        }
        sparks.forEach { sp ->
            val sx = cx + colFlashX * scale + sp.x * 0.35f
            val sy = trackY - 30f + sp.y * 0.35f
            fillPaint.color = Color.argb((sp.life * 255).toInt().coerceIn(0, 255), 250, 204, 21)
            canvas.drawCircle(sx, sy, 3.5f * sp.life + 1f, fillPaint)
        }

        val eLabel = when {
            colRestitution >= 0.99f -> if (LangManager.isEnglish) "Elastic (e=1)" else "Đàn hồi (e=1)"
            colRestitution <= 0.01f -> if (LangManager.isEnglish) "Inelastic (e=0)" else "Va chạm mềm (e=0)"
            else -> "e = %.2f".format(colRestitution)
        }
        drawChip(canvas, "$eLabel • ${if (LangManager.isEnglish) "Hits" else "Va"}: $colHits", cx, 28f, violet)
    }


    private fun drawGravity(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f; val cy = h * 0.5f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(gravZoom, gravZoom)
        canvas.translate(-cx, -cy)
        val starR = if (gravPreset == GravPreset.SOLAR) 20f else 22f
        val starCol = if (gravPreset == GravPreset.SOLAR) Color.parseColor("#F59E0B") else Color.parseColor("#3B82F6")

        // Subtle star glow
        fillPaint.color = Color.argb(65, Color.red(starCol), Color.green(starCol), Color.blue(starCol))
        canvas.drawCircle(cx, cy, starR * 1.65f, fillPaint)
        fillPaint.color = starCol
        canvas.drawCircle(cx, cy, starR, fillPaint)
        textPaint.color = Color.WHITE; textPaint.textSize = 16f; textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(if (gravPreset == GravPreset.SOLAR) "☀" else "E", cx, cy + 6f, textPaint)

        for (b in gravBodies) {
            if (gravShowTrails && b.trail.size > 1) {
                val tp = Path()
                tp.moveTo(cx + b.trail.first().first, cy + b.trail.first().second)
                b.trail.forEach { (tx, ty) -> tp.lineTo(cx + tx, cy + ty) }
                strokePaint.color = Color.argb(110, Color.red(b.color), Color.green(b.color), Color.blue(b.color))
                strokePaint.strokeWidth = 2f
                canvas.drawPath(tp, strokePaint)
            }
            val bx = cx + b.x; val by = cy + b.y
            fillPaint.color = b.color
            canvas.drawCircle(bx, by, b.rPx, fillPaint)
            if (gravShowVectors) {
                val d = hypot(b.x, b.y).coerceAtLeast(1f)
                // Force vector toward center (amber) & velocity tangent (cyan)
                drawArrow(canvas, bx, by, bx - (b.x / d) * 24f, by - (b.y / d) * 24f, amber, 2.5f)
                drawArrow(canvas, bx, by, bx + b.vx * 1.5f, by + b.vy * 1.5f, cyan, 2.5f)
            }
        }
        val title = if (gravPreset == GravPreset.SOLAR) {
            if (LangManager.isEnglish) "Solar System" else "Hệ Mặt Trời"
        } else {
            if (LangManager.isEnglish) "Earth – Moon" else "Trái Đất – Mặt Trăng"
        }
        canvas.restore()
        drawChip(canvas, "$title • ${gravBodies.size} • %.1f×".format(gravZoom), cx, 26f, green)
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
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return false
        when (mode) {
            Mode.PROJECTILE -> {
                if (isRunning) return false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { draggingAim = true; parent?.requestDisallowInterceptTouchEvent(true); return true }
                    MotionEvent.ACTION_MOVE -> {
                        if (draggingAim) {
                            val padL = 38f; val groundY = h - 42f
                            val dx = (event.x - padL).coerceAtLeast(10f)
                            val dy = (groundY - event.y).coerceAtLeast(0f)
                            projAngleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat().coerceIn(0f, 90f)
                            projV0 = (hypot(dx, dy) * 0.14f).coerceIn(2f, 60f)
                            resetSim(keepGhost = true)
                            onParamsChangedByTouch?.invoke()
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        draggingAim = false; parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }
            Mode.PENDULUM -> {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        draggingBob = true; isRunning = false
                        parent?.requestDisallowInterceptTouchEvent(true); return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (draggingBob) {
                            val pivotX = w * 0.34f; val pivotY = 38f
                            if (pendType == PendulumType.SIMPLE) {
                                val dx = event.x - pivotX
                                val dy = (event.y - pivotY).coerceAtLeast(20f)
                                pendAngleDeg = abs(Math.toDegrees(atan2(dx.toDouble(), dy.toDouble())).toFloat()).coerceIn(5f, 75f)
                            } else {
                                val eqY = pivotY + h * 0.56f * 0.56f
                                springAmp = (abs(event.y - eqY) / (h * 0.24f)).coerceIn(0.05f, 0.50f)
                            }
                            pendT = 0f; pendTrail.clear()
                            notifyMetrics(); invalidate()
                            onParamsChangedByTouch?.invoke()
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        draggingBob = false
                        parent?.requestDisallowInterceptTouchEvent(false)
                        isRunning = true
                        lastFrameMs = System.currentTimeMillis()
                        postInvalidateOnAnimation()
                        notifyMetrics()
                    }
                }
            }
            Mode.COLLISION -> {
                val cx = w * 0.5f; val scale = (w - 48f) / 10f
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val wx = (event.x - cx) / scale
                        draggingBlock = when {
                            abs(wx - colX1) < 0.9f -> 1
                            abs(wx - colX2) < 0.9f -> 2
                            else -> 0
                        }
                        if (draggingBlock != 0) {
                            isRunning = false
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (draggingBlock != 0) {
                            val wx = ((event.x - cx) / scale).coerceIn(-4.3f, 4.3f)
                            if (draggingBlock == 1) colX1 = min(wx, colX2 - 1.1f)
                            if (draggingBlock == 2) colX2 = max(wx, colX1 + 1.1f)
                            invalidate()
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        draggingBlock = 0; parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }
            Mode.GRAVITY -> {
                gravScaleDetector.onTouchEvent(event)
                return true
            }
        }
        return true
    }

    fun notifyMetrics() {
        val en = LangManager.isEnglish
        val list = mutableListOf<MechMetric>()
        val status: String
        val statusHex: String

        when (mode) {
            Mode.PROJECTILE -> {
                val (hMax, range, tFlight) = computeProjectilePreview()
                val rad = Math.toRadians(projAngleDeg.toDouble())
                val vImpact = sqrt((projV0 * cos(rad)).pow(2) + (projV0 * sin(rad)).pow(2) + 2f * projG * projH0).toFloat()
                list.add(MechMetric("<i>H</i><sub><small>max</small></sub>", "%.1f m".format(hMax), "#F59E0B"))
                list.add(MechMetric("<i>L</i>", "%.1f m".format(range), "#06B6D4"))
                list.add(MechMetric(if (en) "<i>t</i><sub><small>air</small></sub>" else "<i>t</i><sub><small>bay</small></sub>", "%.2f s".format(tFlight), "#10B981"))
                list.add(MechMetric(if (en) "<i>v</i><sub><small>end</small></sub>" else "<i>v</i><sub><small>chạm</small></sub>", "%.1f m/s".format(vImpact), "#10B981"))
                status = when {
                    projLanded -> if (en) "Landed at L = %.1f m • Launch again to compare".format(projX) else "Chạm đất tại L = %.1f m • Bắn lại để so sánh".format(projX)
                    isRunning -> if (en) "Flying • t = %.2f s".format(projT) else "Đang bay • t = %.2f s".format(projT)
                    else -> if (en) "Drag on canvas to aim, or tap Launch" else "Kéo trên hình để ngắm, hoặc nhấn Bắn thử"
                }
                statusHex = if (projLanded || isRunning) "#10B981" else "#10B981"
            }
            Mode.PENDULUM -> {
                if (pendType == PendulumType.SIMPLE) {
                    val omega = sqrt(projG / pendLength.coerceAtLeast(0.1f))
                    val tPeriod = (2f * PI.toFloat()) / omega
                    val energy = pendMass * projG * pendLength * (1f - cos(Math.toRadians(pendAngleDeg.toDouble())).toFloat())
                    list.add(MechMetric("<i>T</i>", "%.2f s".format(tPeriod), "#10B981"))
                    list.add(MechMetric("<i>f</i>", "%.2f Hz".format(1f / tPeriod), "#06B6D4"))
                    list.add(MechMetric("<i>ω</i>", "%.2f rad/s".format(omega), "#F59E0B"))
                    list.add(MechMetric("<i>W</i>", "%.2f J".format(energy), "#10B981"))
                    status = if (en) "Drag bob & release to swing!" else "Kéo quả nặng rồi thả tay để dao động!"
                } else {
                    val omega = sqrt(springK / pendMass.coerceAtLeast(0.1f))
                    val tPeriod = (2f * PI.toFloat()) / omega
                    val energy = 0.5f * springK * springAmp * springAmp
                    list.add(MechMetric("<i>T</i>", "%.2f s".format(tPeriod), "#10B981"))
                    list.add(MechMetric("<i>f</i>", "%.2f Hz".format(1f / tPeriod), "#06B6D4"))
                    list.add(MechMetric("<i>ω</i>", "%.2f rad/s".format(omega), "#F59E0B"))
                    list.add(MechMetric("<i>W</i>", "%.2f J".format(energy), "#10B981"))
                    status = if (en) "Drag mass & release to bounce!" else "Kéo vật lò xo rồi thả tay để dao động!"
                }
                statusHex = "#10B981"
            }
            Mode.GRAVITY -> {
                val gm = 18000f * gravMassScale
                val vMean = if (gravBodies.isNotEmpty()) gravBodies.map { hypot(it.vx, it.vy) }.average().toFloat() else 0f
                val rRef = if (gravBodies.isNotEmpty()) gravBodies.map { hypot(it.x, it.y) }.average().toFloat() else 100f
                val tRef = (2f * PI.toFloat() * rRef / vMean.coerceAtLeast(1f))
                list.add(MechMetric(if (en) "Bodies" else "Thiên thể", "${gravBodies.size}", "#10B981"))
                list.add(MechMetric("<i>M</i>", "%.1f×".format(gravMassScale), "#F59E0B"))
                list.add(MechMetric("<i>v̄</i>", "%.1f u/s".format(vMean), "#06B6D4"))
                list.add(MechMetric("<i>T̄</i>", "%.1f s".format(tRef), "#34D399"))
                status = if (isRunning) {
                    if (en) "F = G·M·m / r² • Orbit running" else "F = G·M·m / r² • Đang quay quỹ đạo"
                } else {
                    if (en) "Tap Run or add satellites to orbit" else "Nhấn Chạy hoặc thêm vệ tinh mới"
                }
                statusHex = "#10B981"
            }
            Mode.COLLISION -> {
                val m1 = colM1; val m2 = colM2
                val u1 = colV1Init; val u2 = colV2Init
                val e = colRestitution
                val v1p = ((m1 - e * m2) * u1 + (1f + e) * m2 * u2) / (m1 + m2)
                val v2p = ((m2 - e * m1) * u2 + (1f + e) * m1 * u1) / (m1 + m2)
                val pTot = m1 * colV1 + m2 * colV2
                val keDiff = 0.5f * (m1 * v1p * v1p + m2 * v2p * v2p) - 0.5f * (m1 * u1 * u1 + m2 * u2 * u2)
                list.add(MechMetric("<i>v'</i><sub><small>1</small></sub>", "%.2f m/s".format(v1p), "#06B6D4"))
                list.add(MechMetric("<i>v'</i><sub><small>2</small></sub>", "%.2f m/s".format(v2p), "#EC4899"))
                list.add(MechMetric("<i>p</i>", "%.2f kg·m/s".format(pTot), "#10B981"))
                list.add(MechMetric("<i>ΔW</i><sub><small>đ</small></sub>", "%.2f J".format(keDiff), "#F59E0B"))
                status = if (colHits > 0) {
                    if (en) "Hits: $colHits • Momentum p = %.2f kg·m/s".format(pTot) else "Số lần va: $colHits • Động lượng p = %.2f".format(pTot)
                } else {
                    if (en) "Drag blocks or tap Run to smash!" else "Kéo 2 khối hoặc nhấn Chạy để va chạm!"
                }
                statusHex = if (colHits > 0) "#10B981" else "#10B981"
            }
        }
        onMetricsUpdated?.invoke(list, status, statusHex)
    }
}
