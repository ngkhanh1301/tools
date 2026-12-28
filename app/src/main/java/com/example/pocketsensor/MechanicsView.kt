package com.example.pocketsensor

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.*

class MechanicsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { PROJECTILE, PENDULUM, COLLISION }
    enum class PendulumType { SIMPLE, SPRING }

    data class MechMetric(val labelHtml: String, val value: String, val accentHex: String)

    var mode: Mode = Mode.PROJECTILE
        set(value) {
            field = value
            resetSim()
        }

    var onMetricsUpdated: ((List<MechMetric>, String, String) -> Unit)? = null

    // --- Shared animation state ---
    var isRunning: Boolean = false
        private set
    private var lastFrameMs = 0L

    // --- Mode 1: Projectile ---
    var projV0 = 24f        // m/s
    var projAngleDeg = 48f  // deg
    var projH0 = 4f         // m
    var projG = 9.81f       // m/s^2
    var projDrag = false
    private var projX = 0f
    private var projY = 4f
    private var projVx = 0f
    private var projVy = 0f
    private var projT = 0f
    private var projTrail = mutableListOf<Pair<Float, Float>>()
    private var projLanded = false
    private var projMaxH = 0f
    private var projRange = 0f

    // --- Mode 2: Pendulum / Spring ---
    var pendType: PendulumType = PendulumType.SIMPLE
    var pendLength = 1.2f    // m
    var pendMass = 1.0f      // kg
    var pendAngleDeg = 35f   // deg (initial)
    var springK = 40f        // N/m
    var springAmp = 0.25f    // m
    private var pendT = 0f
    private var waveHistory = ArrayDeque<Float>(120)

    // --- Mode 3: 1D Collision ---
    var colM1 = 2.0f
    var colM2 = 3.0f
    var colV1Init = 4.0f
    var colV2Init = -2.0f
    var colRestitution = 1.0f // 1.0 elastic, 0.0 inelastic
    private var colX1 = -2.2f
    private var colX2 = 2.2f
    private var colV1 = 4.0f
    private var colV2 = -2.0f
    private var colHasCollided = false
    private var colFlashAlpha = 0f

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

    private val violet = Color.parseColor("#8B5CF6")
    private val cyan = Color.parseColor("#06B6D4")
    private val amber = Color.parseColor("#F59E0B")
    private val green = Color.parseColor("#10B981")
    private val red = Color.parseColor("#EF4444")
    private val pink = Color.parseColor("#EC4899")

    init {
        resetSim()
    }

    fun startPause(): Boolean {
        if (mode == Mode.PROJECTILE && projLanded) {
            resetSim()
        }
        isRunning = !isRunning
        if (isRunning) {
            lastFrameMs = System.currentTimeMillis()
            postInvalidateOnAnimation()
        }
        notifyMetrics()
        return isRunning
    }

    fun resetSim() {
        isRunning = false
        lastFrameMs = 0L

        // Projectile reset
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

        // Pendulum reset
        pendT = 0f
        waveHistory.clear()

        // Collision reset
        colX1 = -2.2f
        colX2 = 2.2f
        colV1 = colV1Init
        colV2 = colV2Init
        colHasCollided = false
        colFlashAlpha = 0f

        notifyMetrics()
        invalidate()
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
            val range = vx * tFlight
            return Triple(hMax, range, tFlight.coerceAtLeast(tUp))
        }
        // Numerical preview with simple quadratic air drag
        val dt = 0.02f
        val k = 0.015f
        var x = 0f; var y = projH0; var t = 0f; var maxH = projH0
        for (step in 0 until 2000) {
            val v = hypot(vx, vy)
            val ax = -k * v * vx
            val ay = -projG - k * v * vy
            vx += ax * dt; vy += ay * dt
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

        // Step physics
        if (isRunning) {
            val now = System.currentTimeMillis()
            val dt = ((now - lastFrameMs).coerceIn(1L, 40L)) / 1000f
            lastFrameMs = now
            stepPhysics(dt)
            postInvalidateOnAnimation()
        } else if (colFlashAlpha > 0f) {
            colFlashAlpha = (colFlashAlpha - 0.05f).coerceAtLeast(0f)
            postInvalidateDelayed(33L)
        }

        canvas.drawRoundRect(RectF(0f, 0f, w, h), 20f, 20f, bgPaint)
        drawGrid(canvas, w, h)

        when (mode) {
            Mode.PROJECTILE -> drawProjectile(canvas, w, h)
            Mode.PENDULUM -> drawPendulum(canvas, w, h)
            Mode.COLLISION -> drawCollision(canvas, w, h)
        }
    }

    private fun stepPhysics(dt: Float) {
        when (mode) {
            Mode.PROJECTILE -> {
                if (projLanded) return
                val sub = 4
                val hDt = dt / sub
                val k = if (projDrag) 0.015f else 0f
                for (i in 0 until sub) {
                    val v = hypot(projVx, projVy)
                    val ax = -k * v * projVx
                    val ay = -projG - k * v * projVy
                    projVx += ax * hDt
                    projVy += ay * hDt
                    projX += projVx * hDt
                    projY += projVy * hDt
                    projT += hDt
                    if (projY > projMaxH) projMaxH = projY
                    if (projY <= 0f && projT > 0.04f) {
                        projY = 0f
                        projLanded = true
                        isRunning = false
                        break
                    }
                }
                projTrail.add(projX to projY)
                notifyMetrics()
            }
            Mode.PENDULUM -> {
                pendT += dt
                val value = if (pendType == PendulumType.SIMPLE) {
                    val omega = sqrt(projG / pendLength.coerceAtLeast(0.1f))
                    sin(Math.toRadians(pendAngleDeg.toDouble())).toFloat() * cos(omega * pendT)
                } else {
                    val omega = sqrt(springK / pendMass.coerceAtLeast(0.1f))
                    cos(omega * pendT)
                }
                waveHistory.addLast(value)
                if (waveHistory.size > 110) waveHistory.removeFirst()
                notifyMetrics()
            }
            Mode.COLLISION -> {
                colX1 += colV1 * dt
                colX2 += colV2 * dt
                val minGap = 1.0f
                if (!colHasCollided && colX2 - colX1 <= minGap && (colV1 - colV2) > 0f) {
                    val m1 = colM1; val m2 = colM2
                    val u1 = colV1; val u2 = colV2
                    val e = colRestitution
                    val nv1 = ((m1 - e * m2) * u1 + (1f + e) * m2 * u2) / (m1 + m2)
                    val nv2 = ((m2 - e * m1) * u2 + (1f + e) * m1 * u1) / (m1 + m2)
                    colV1 = nv1; colV2 = nv2
                    colHasCollided = true
                    colFlashAlpha = 1f
                    // Prevent overlap
                    val mid = (colX1 + colX2) * 0.5f
                    colX1 = mid - minGap * 0.5f
                    colX2 = mid + minGap * 0.5f
                }
                if (colFlashAlpha > 0f) colFlashAlpha = (colFlashAlpha - dt * 2.5f).coerceAtLeast(0f)
                if (colX1 < -5.8f || colX2 > 5.8f) {
                    isRunning = false
                }
                notifyMetrics()
            }
        }
    }

    private fun drawProjectile(canvas: Canvas, w: Float, h: Float) {
        val padL = 38f; val padR = 24f; val padB = 42f; val padT = 30f
        val (_, previewR, _) = computeProjectilePreview()
        val previewH = computeProjectilePreview().first
        val worldW = max(previewR * 1.15f, 12f)
        val worldH = max(previewH * 1.28f, 8f)
        val sx = (w - padL - padR) / worldW
        val sy = (h - padT - padB) / worldH
        val scale = min(sx, sy)
        val groundY = h - padB

        fun wx(x: Float) = padL + x * scale
        fun wy(y: Float) = groundY - y * scale

        // Ground & Y axis
        canvas.drawLine(padL - 8f, groundY, w - padR, groundY, axisPaint)
        canvas.drawLine(padL, padT, padL, groundY + 6f, axisPaint)

        // Dashed theoretical/preview trajectory
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = Color.argb(135, 139, 92, 246)
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val path = Path()
        val rad = Math.toRadians(projAngleDeg.toDouble())
        var pvx = (projV0 * cos(rad)).toFloat()
        var pvy = (projV0 * sin(rad)).toFloat()
        var px = 0f; var py = projH0
        val k = if (projDrag) 0.015f else 0f
        var apexX = 0f; var apexY = projH0
        path.moveTo(wx(px), wy(py))
        for (i in 0 until 600) {
            val v = hypot(pvx, pvy)
            pvx += (-k * v * pvx) * 0.04f
            pvy += (-projG - k * v * pvy) * 0.04f
            px += pvx * 0.04f
            py += pvy * 0.04f
            if (py > apexY) { apexY = py; apexX = px }
            if (py <= 0f) { path.lineTo(wx(px), wy(0f)); break }
            path.lineTo(wx(px), wy(py))
        }
        canvas.drawPath(path, dashPaint)

        // Apex & range markers
        fillPaint.color = amber
        canvas.drawCircle(wx(apexX), wy(apexY), 5.5f, fillPaint)
        drawChip(canvas, "H=%.1fm".format(apexY), wx(apexX).coerceIn(58f, w - 58f), (wy(apexY) - 22f).coerceAtLeast(24f), amber)
        drawChip(canvas, "L=%.1fm".format(px), wx(px).coerceIn(58f, w - 58f), groundY + 24f, cyan)

        // Actual live trail
        if (projTrail.size > 1) {
            val tPath = Path()
            tPath.moveTo(wx(projTrail[0].first), wy(projTrail[0].second))
            for (i in 1 until projTrail.size) {
                tPath.lineTo(wx(projTrail[i].first), wy(projTrail[i].second))
            }
            strokePaint.color = cyan
            strokePaint.strokeWidth = 4f
            canvas.drawPath(tPath, strokePaint)
        }

        // Launch platform if h0 > 0
        if (projH0 > 0.1f) {
            fillPaint.color = Color.argb(110, 148, 163, 184)
            canvas.drawRect(padL - 10f, wy(projH0), padL + 8f, groundY, fillPaint)
        }

        // Current ball
        val bx = wx(projX); val by = wy(projY)
        fillPaint.color = Color.argb(90, 6, 182, 212)
        canvas.drawCircle(bx, by, 18f, fillPaint)
        fillPaint.color = cyan
        canvas.drawCircle(bx, by, 10f, fillPaint)
        fillPaint.color = Color.WHITE
        canvas.drawCircle(bx - 3f, by - 3f, 3f, fillPaint)

        // Velocity vector arrow
        val vScale = 2.0f
        drawArrow(canvas, bx, by, bx + projVx * vScale, by - projVy * vScale, amber, 3.6f)
    }

    private fun drawPendulum(canvas: Canvas, w: Float, h: Float) {
        val pivotX = w * 0.34f
        val pivotY = 38f
        val maxArm = h * 0.56f

        val peRatio: Float
        val keRatio: Float

        if (pendType == PendulumType.SIMPLE) {
            val omega = sqrt(projG / pendLength.coerceAtLeast(0.1f))
            val thMax = Math.toRadians(pendAngleDeg.toDouble()).toFloat()
            val th = thMax * cos(omega * pendT)
            val armPx = (maxArm * (0.48f + 0.50f * (pendLength / 2.5f))).coerceIn(80f, maxArm)
            val bx = pivotX + armPx * sin(th)
            val by = pivotY + armPx * cos(th)

            // Support bar
            axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
            canvas.drawLine(pivotX - 42f, pivotY, pivotX + 42f, pivotY, axisPaint)

            // Equilibrium dashed line
            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2f
                color = Color.argb(100, 148, 163, 184)
                pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
            }
            canvas.drawLine(pivotX, pivotY, pivotX, pivotY + armPx + 20f, dash)

            // String
            strokePaint.color = Color.parseColor("#CBD5E1")
            strokePaint.strokeWidth = 3f
            canvas.drawLine(pivotX, pivotY, bx, by, strokePaint)

            // Bob
            val rBob = (14f + pendMass * 3f).coerceIn(14f, 26f)
            fillPaint.color = violet
            canvas.drawCircle(bx, by, rBob, fillPaint)
            fillPaint.color = Color.WHITE
            canvas.drawCircle(bx - rBob * 0.3f, by - rBob * 0.3f, 3.5f, fillPaint)

            val hRatio = ((1f - cos(th)) / (1f - cos(thMax)).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            peRatio = hRatio
            keRatio = 1f - hRatio
        } else {
            val omega = sqrt(springK / pendMass.coerceAtLeast(0.1f))
            val disp = cos(omega * pendT)
            val eqY = pivotY + maxArm * 0.56f
            val ampPx = (maxArm * 0.30f * (springAmp / 0.4f)).coerceIn(22f, maxArm * 0.34f)
            val bobY = eqY + disp * ampPx

            // Support
            canvas.drawLine(pivotX - 42f, pivotY, pivotX + 42f, pivotY, axisPaint)

            // Zigzag spring
            val coils = 9
            val sPath = Path()
            sPath.moveTo(pivotX, pivotY)
            val segH = (bobY - 18f - pivotY) / coils
            for (i in 0 until coils) {
                val yMid = pivotY + segH * (i + 0.5f)
                val xOff = if (i % 2 == 0) 18f else -18f
                sPath.lineTo(pivotX + xOff, yMid)
            }
            sPath.lineTo(pivotX, bobY - 18f)
            strokePaint.color = amber
            strokePaint.strokeWidth = 3.5f
            canvas.drawPath(sPath, strokePaint)

            // Mass block
            val bw = 22f + pendMass * 3f
            fillPaint.color = cyan
            canvas.drawRoundRect(RectF(pivotX - bw, bobY - 18f, pivotX + bw, bobY + 18f), 8f, 8f, fillPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 18f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("%.1fkg".format(pendMass), pivotX, bobY + 6f, textPaint)

            peRatio = (disp * disp).coerceIn(0f, 1f)
            keRatio = 1f - peRatio
        }

        // Right-hand side: Energy bars (Wđ, Wt) + live x(t) wave graph
        val rx = w * 0.62f
        val barW = 28f
        val barMaxH = h * 0.30f
        val barBaseY = h * 0.46f

        fillPaint.color = Color.argb(45, 148, 163, 184)
        canvas.drawRoundRect(RectF(rx, barBaseY - barMaxH, rx + barW, barBaseY), 6f, 6f, fillPaint)
        canvas.drawRoundRect(RectF(rx + 46f, barBaseY - barMaxH, rx + 46f + barW, barBaseY), 6f, 6f, fillPaint)

        fillPaint.color = cyan
        canvas.drawRoundRect(RectF(rx, barBaseY - barMaxH * keRatio, rx + barW, barBaseY), 6f, 6f, fillPaint)
        fillPaint.color = amber
        canvas.drawRoundRect(RectF(rx + 46f, barBaseY - barMaxH * peRatio, rx + 46f + barW, barBaseY), 6f, 6f, fillPaint)

        textPaint.textSize = 18f; textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = cyan
        canvas.drawText(if (LangManager.isEnglish) "KE" else "Wđ", rx + barW / 2f, barBaseY + 20f, textPaint)
        textPaint.color = amber
        canvas.drawText(if (LangManager.isEnglish) "PE" else "Wt", rx + 46f + barW / 2f, barBaseY + 20f, textPaint)

        // Live x(t) mini waveform at bottom right
        val gx1 = w * 0.54f; val gx2 = w - 18f
        val gyMid = h * 0.78f; val gyAmp = h * 0.13f
        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        canvas.drawLine(gx1, gyMid, gx2, gyMid, axisPaint)
        if (waveHistory.size > 1) {
            val wp = Path()
            val stepX = (gx2 - gx1) / 109f
            waveHistory.forEachIndexed { i, v ->
                val x = gx1 + i * stepX
                val y = gyMid - v * gyAmp
                if (i == 0) wp.moveTo(x, y) else wp.lineTo(x, y)
            }
            strokePaint.color = green
            strokePaint.strokeWidth = 3f
            canvas.drawPath(wp, strokePaint)
        }
        drawChip(canvas, "x(t)", gx1 + 26f, gyMid - gyAmp - 12f, green)
    }

    private fun drawCollision(canvas: Canvas, w: Float, h: Float) {
        val trackY = h * 0.62f
        val cx = w * 0.5f
        val scale = (w - 48f) / 10f

        // Frictionless rail
        axisPaint.color = ContextCompat.getColor(context, R.color.canvas_stroke)
        axisPaint.strokeWidth = 5f
        canvas.drawLine(24f, trackY, w - 24f, trackY, axisPaint)

        // Center reference tick
        strokePaint.color = Color.argb(90, 148, 163, 184)
        strokePaint.strokeWidth = 2f
        canvas.drawLine(cx, trackY - 12f, cx, trackY + 12f, strokePaint)

        fun drawBlock(wx: Float, mass: Float, vel: Float, color: Int, label: String) {
            val px = cx + wx * scale
            val halfW = (24f + mass * 3.5f).coerceIn(24f, 44f)
            val bh = (46f + mass * 4f).coerceIn(46f, 68f)
            fillPaint.color = color
            canvas.drawRoundRect(RectF(px - halfW, trackY - bh, px + halfW, trackY), 10f, 10f, fillPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 20f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(label, px, trackY - bh * 0.52f, textPaint)
            textPaint.textSize = 16f
            canvas.drawText("%.1fkg".format(mass), px, trackY - bh * 0.22f, textPaint)

            if (abs(vel) > 0.05f) {
                val ax2 = px + vel * 18f
                drawArrow(canvas, px, trackY - bh - 18f, ax2, trackY - bh - 18f, color, 4f)
                drawChip(canvas, "%.1fm/s".format(vel), (px + ax2) * 0.5f, trackY - bh - 42f, color)
            }
        }

        drawBlock(colX1, colM1, colV1, cyan, "m₁")
        drawBlock(colX2, colM2, colV2, pink, "m₂")

        // Impact flash
        if (colFlashAlpha > 0.02f) {
            val mx = cx + ((colX1 + colX2) * 0.5f) * scale
            fillPaint.color = Color.argb((colFlashAlpha * 180).toInt(), 250, 204, 21)
            canvas.drawCircle(mx, trackY - 30f, 26f + (1f - colFlashAlpha) * 20f, fillPaint)
        }

        // Restitution pill
        val eLabel = when {
            colRestitution >= 0.99f -> if (LangManager.isEnglish) "Elastic collision (e = 1)" else "Va chạm đàn hồi (e = 1)"
            colRestitution <= 0.01f -> if (LangManager.isEnglish) "Perfectly inelastic (e = 0)" else "Va chạm mềm (e = 0)"
            else -> if (LangManager.isEnglish) "Partial elastic (e = %.2f)".format(colRestitution) else "Va chạm không đàn hồi (e = %.2f)".format(colRestitution)
        }
        drawChip(canvas, eLabel, cx, 30f, violet)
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
                list.add(MechMetric(if (en) "<i>t</i><sub><small>air</small></sub>" else "<i>t</i><sub><small>bay</small></sub>", "%.2f s".format(tFlight), "#8B5CF6"))
                list.add(MechMetric(if (en) "<i>v</i><sub><small>end</small></sub>" else "<i>v</i><sub><small>chạm</small></sub>", "%.1f m/s".format(vImpact), "#10B981"))
                status = when {
                    projLanded -> if (en) "Landed at L = %.1f m".format(projX) else "Đã chạm đất tại L = %.1f m".format(projX)
                    isRunning -> if (en) "Flying • t = %.2f s".format(projT) else "Đang bay • t = %.2f s".format(projT)
                    else -> if (en) "Tap Launch to fire projectile" else "Nhấn Bắn thử để quan sát quỹ đạo"
                }
                statusHex = if (projLanded || isRunning) "#10B981" else "#8B5CF6"
            }
            Mode.PENDULUM -> {
                if (pendType == PendulumType.SIMPLE) {
                    val omega = sqrt(projG / pendLength.coerceAtLeast(0.1f))
                    val tPeriod = (2f * PI.toFloat()) / omega
                    val freq = 1f / tPeriod
                    val hMax = pendLength * (1f - cos(Math.toRadians(pendAngleDeg.toDouble())).toFloat())
                    val energy = pendMass * projG * hMax
                    list.add(MechMetric("<i>T</i>", "%.2f s".format(tPeriod), "#8B5CF6"))
                    list.add(MechMetric("<i>f</i>", "%.2f Hz".format(freq), "#06B6D4"))
                    list.add(MechMetric("<i>ω</i>", "%.2f rad/s".format(omega), "#F59E0B"))
                    list.add(MechMetric("<i>W</i>", "%.2f J".format(energy), "#10B981"))
                    status = if (en) "Simple pendulum: T = 2π√(l/g)" else "Con lắc đơn: T = 2π√(l/g)"
                } else {
                    val omega = sqrt(springK / pendMass.coerceAtLeast(0.1f))
                    val tPeriod = (2f * PI.toFloat()) / omega
                    val freq = 1f / tPeriod
                    val energy = 0.5f * springK * springAmp * springAmp
                    list.add(MechMetric("<i>T</i>", "%.2f s".format(tPeriod), "#8B5CF6"))
                    list.add(MechMetric("<i>f</i>", "%.2f Hz".format(freq), "#06B6D4"))
                    list.add(MechMetric("<i>ω</i>", "%.2f rad/s".format(omega), "#F59E0B"))
                    list.add(MechMetric("<i>W</i>", "%.2f J".format(energy), "#10B981"))
                    status = if (en) "Spring-mass: T = 2π√(m/k)" else "Con lắc lò xo: T = 2π√(m/k)"
                }
                statusHex = "#10B981"
            }
            Mode.COLLISION -> {
                val m1 = colM1; val m2 = colM2
                val u1 = colV1Init; val u2 = colV2Init
                val e = colRestitution
                val v1p = ((m1 - e * m2) * u1 + (1f + e) * m2 * u2) / (m1 + m2)
                val v2p = ((m2 - e * m1) * u2 + (1f + e) * m1 * u1) / (m1 + m2)
                val pTot = m1 * u1 + m2 * u2
                val keBefore = 0.5f * (m1 * u1 * u1 + m2 * u2 * u2)
                val keAfter = 0.5f * (m1 * v1p * v1p + m2 * v2p * v2p)
                list.add(MechMetric("<i>v'</i><sub><small>1</small></sub>", "%.2f m/s".format(v1p), "#06B6D4"))
                list.add(MechMetric("<i>v'</i><sub><small>2</small></sub>", "%.2f m/s".format(v2p), "#EC4899"))
                list.add(MechMetric("<i>p</i>", "%.2f kg·m/s".format(pTot), "#8B5CF6"))
                list.add(MechMetric("<i>ΔW</i><sub><small>đ</small></sub>", "%.2f J".format(keAfter - keBefore), "#F59E0B"))
                status = if (colHasCollided) {
                    if (en) "Momentum conserved: p₁ + p₂ = %.2f kg·m/s".format(pTot) else "Bảo toàn động lượng: p₁ + p₂ = %.2f kg·m/s".format(pTot)
                } else {
                    if (en) "Tap Run to collide the two blocks" else "Nhấn Chạy để xem 2 vật va chạm"
                }
                statusHex = if (colHasCollided) "#10B981" else "#8B5CF6"
            }
        }
        onMetricsUpdated?.invoke(list, status, statusHex)
    }
}
