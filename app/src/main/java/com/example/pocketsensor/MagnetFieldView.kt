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

    enum class Mode { MAGNET, SOLENOID, INDUCTION }

    data class MagMetric(val labelHtml: String, val value: String, val accentHex: String)

    var mode: Mode = Mode.MAGNET
        set(value) {
            field = value
            notifyMetrics()
            invalidate()
        }

    // Mode 1: Draggable compass relative to canvas (0..1)
    private var compassNx = 0.68f
    private var compassNy = 0.32f
    private var draggingCompass = false

    // Mode 2: Solenoid current direction (+1 = +I right, -1 = -I left) & magnitude (0..5 A)
    var solenoidDir: Int = 1
        set(value) {
            field = if (value >= 0) 1 else -1
            notifyMetrics()
            invalidate()
        }
    var solenoidMag: Float = 2.5f
        set(value) {
            field = value.coerceIn(0f, 5f)
            notifyMetrics()
            invalidate()
        }
    val solenoidCurrent: Float get() = solenoidDir * solenoidMag

    var solenoidTurns: Int = 600
        set(value) {
            field = value.coerceIn(100, 2000)
            notifyMetrics()
            invalidate()
        }

    // Mode 3: Faraday/Lenz induction magnet position (0..1)
    private var indMagnetNx = 0.24f
    private var indMagnetVel = 0f
    private var draggingMagnet = false
    private var lastTouchX = 0f
    private var lastTouchTime = 0L
    private var inducedEmf = 0f
    private var lastFlux = 0f
    private var coilFlip = 1f
    private var animPhase = 0f

    var onMetricsUpdated: ((List<MagMetric>, String, String) -> Unit)? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true }
    private val chipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val redN = Color.parseColor("#EF4444")
    private val blueS = Color.parseColor("#3B82F6")
    private val cyanB = Color.parseColor("#06B6D4")
    private val amberI = Color.parseColor("#F59E0B")
    private val greenOk = Color.parseColor("#10B981")
    private val violet = Color.parseColor("#8B5CF6")

    private fun refreshColors() {
        bgPaint.color = ContextCompat.getColor(context, R.color.canvas_bg)
        gridPaint.color = ContextCompat.getColor(context, R.color.canvas_grid)
        chipBgPaint.color = ContextCompat.getColor(context, R.color.canvas_badge_bg)
    }

    private fun drawGrid(canvas: Canvas, w: Float, h: Float) {
        val step = 44f
        var x = step
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, gridPaint)
            x += step
        }
        var y = step
        while (y < h) {
            canvas.drawLine(0f, y, w, y, gridPaint)
            y += step
        }
    }

    private fun dipoleField(
        px: Float, py: Float,
        nx: Float, ny: Float,
        sx: Float, sy: Float
    ): Pair<Float, Float> {
        val dxN = px - nx
        val dyN = py - ny
        val rN2 = (dxN * dxN + dyN * dyN).coerceAtLeast(180f)
        val rN3 = rN2 * sqrt(rN2)

        val dxS = px - sx
        val dyS = py - sy
        val rS2 = (dxS * dxS + dyS * dyS).coerceAtLeast(180f)
        val rS3 = rS2 * sqrt(rS2)

        return (dxN / rN3 - dxS / rS3) to (dyN / rN3 - dyS / rS3)
    }

    private fun drawFieldArrow(canvas: Canvas, x: Float, y: Float, angle: Float, color: Int, size: Float = 8f) {
        fillPaint.color = color
        val p = Path()
        p.moveTo(x + cos(angle) * size, y + sin(angle) * size)
        p.lineTo(x + cos(angle + 2.4f) * size * 0.8f, y + sin(angle + 2.4f) * size * 0.8f)
        p.lineTo(x + cos(angle - 2.4f) * size * 0.8f, y + sin(angle - 2.4f) * size * 0.8f)
        p.close()
        canvas.drawPath(p, fillPaint)
    }

    private fun drawBarMagnet(canvas: Canvas, cx: Float, cy: Float, halfW: Float, halfH: Float, flip: Boolean = false) {
        val leftColor = if (flip) redN else blueS
        val rightColor = if (flip) blueS else redN
        val leftLabel = if (flip) "N" else "S"
        val rightLabel = if (flip) "S" else "N"

        fillPaint.color = leftColor
        canvas.drawRoundRect(RectF(cx - halfW, cy - halfH, cx, cy + halfH), 8f, 8f, fillPaint)
        canvas.drawRect(cx - 8f, cy - halfH, cx, cy + halfH, fillPaint)

        fillPaint.color = rightColor
        canvas.drawRoundRect(RectF(cx, cy - halfH, cx + halfW, cy + halfH), 8f, 8f, fillPaint)
        canvas.drawRect(cx, cy - halfH, cx + 8f, cy + halfH, fillPaint)

        strokePaint.color = Color.argb(120, 255, 255, 255)
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH), 8f, 8f, strokePaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = halfH * 1.15f
        textPaint.textAlign = Paint.Align.CENTER
        val fm = textPaint.fontMetrics
        val textY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(leftLabel, cx - halfW * 0.5f, textY, textPaint)
        canvas.drawText(rightLabel, cx + halfW * 0.5f, textY, textPaint)
    }

    private fun drawChip(canvas: Canvas, text: String, cx: Float, cy: Float, accentColor: Int) {
        textPaint.textSize = 21f
        textPaint.textAlign = Paint.Align.CENTER
        val tw = textPaint.measureText(text)
        val padX = 12f
        val padY = 6f
        val rect = RectF(cx - tw / 2f - padX, cy - 16f - padY, cx + tw / 2f + padX, cy + 8f + padY)
        canvas.drawRoundRect(rect, 12f, 12f, chipBgPaint)
        strokePaint.color = accentColor
        strokePaint.strokeWidth = 1.6f
        canvas.drawRoundRect(rect, 12f, 12f, strokePaint)
        textPaint.color = accentColor
        canvas.drawText(text, cx, cy + 2f, textPaint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        refreshColors()
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        canvas.drawRoundRect(RectF(0f, 0f, w, h), 20f, 20f, bgPaint)
        drawGrid(canvas, w, h)

        when (mode) {
            Mode.MAGNET -> drawMagnetMode(canvas, w, h)
            Mode.SOLENOID -> drawSolenoidMode(canvas, w, h)
            Mode.INDUCTION -> drawInductionMode(canvas, w, h)
        }
    }

    private fun drawMagnetMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h * 0.52f
        val halfW = min(w * 0.20f, 96f)
        val halfH = min(h * 0.085f, 26f)
        val nx = cx + halfW * 0.85f
        val sx = cx - halfW * 0.85f

        val startAngles = listOf(-140f, -100f, -65f, -35f, 0f, 35f, 65f, 100f, 140f)
        linePaint.color = Color.argb(145, 6, 182, 212)
        linePaint.strokeWidth = 2.4f
        val startR = halfH * 0.9f

        for (deg in startAngles) {
            val rad = Math.toRadians(deg.toDouble())
            var px = nx + (cos(rad) * startR).toFloat()
            var py = cy + (sin(rad) * startR).toFloat()
            val path = Path()
            path.moveTo(px, py)
            var arrowDone = false
            val step = 10f
            for (i in 0 until 95) {
                val (bx, by) = dipoleField(px, py, nx, cy, sx, cy)
                val mag = hypot(bx, by)
                if (mag < 1e-9f) break
                val ux = bx / mag
                val uy = by / mag
                px += ux * step
                py += uy * step
                path.lineTo(px, py)
                if (!arrowDone && i == 22) {
                    drawFieldArrow(canvas, px, py, atan2(uy, ux), cyanB, 8f)
                    arrowDone = true
                }
                if (hypot(px - sx, py - cy) < halfH * 0.95f) break
                if (px < 10f || px > w - 10f || py < 10f || py > h - 10f) break
            }
            canvas.drawPath(path, linePaint)
        }

        drawBarMagnet(canvas, cx, cy, halfW, halfH, flip = false)

        val cpx = (compassNx * w).coerceIn(36f, w - 36f)
        val cpy = (compassNy * h).coerceIn(36f, h - 36f)
        val (bx, by) = dipoleField(cpx, cpy, nx, cy, sx, cy)
        val angle = atan2(by, bx)

        fillPaint.color = ContextCompat.getColor(context, R.color.canvas_surface)
        canvas.drawCircle(cpx, cpy, 26f, fillPaint)
        strokePaint.color = violet
        strokePaint.strokeWidth = 3f
        canvas.drawCircle(cpx, cpy, 26f, strokePaint)

        val pN = Path()
        pN.moveTo(cpx + cos(angle) * 20f, cpy + sin(angle) * 20f)
        pN.lineTo(cpx + cos(angle + 1.57f) * 6f, cpy + sin(angle + 1.57f) * 6f)
        pN.lineTo(cpx + cos(angle - 1.57f) * 6f, cpy + sin(angle - 1.57f) * 6f)
        pN.close()
        fillPaint.color = redN
        canvas.drawPath(pN, fillPaint)

        val pS = Path()
        pS.moveTo(cpx - cos(angle) * 20f, cpy - sin(angle) * 20f)
        pS.lineTo(cpx + cos(angle + 1.57f) * 6f, cpy + sin(angle + 1.57f) * 6f)
        pS.lineTo(cpx + cos(angle - 1.57f) * 6f, cpy + sin(angle - 1.57f) * 6f)
        pS.close()
        fillPaint.color = blueS
        canvas.drawPath(pS, fillPaint)

        fillPaint.color = Color.WHITE
        canvas.drawCircle(cpx, cpy, 3.5f, fillPaint)

        val degShow = ((-Math.toDegrees(angle.toDouble())).roundToInt() + 360) % 360
        val label = if (LangManager.isEnglish) "Compass: $degShow°" else "La bàn: $degShow°"
        drawChip(canvas, label, cpx, cpy - 38f, violet)
    }

    private fun drawSolenoidMode(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h * 0.45f
        val coilW = min(w * 0.48f, 250f)
        val coilH = min(h * 0.22f, 64f)
        val left = cx - coilW / 2f
        val right = cx + coilW / 2f

        val iAbs = solenoidMag
        val rightIsN = solenoidDir >= 0

        // Magnetic field lines
        if (iAbs > 0.05f) {
            val numLines = (1 + (iAbs * 1.0f).toInt()).coerceIn(2, 5)
            linePaint.color = cyanB
            linePaint.strokeWidth = 2.6f
            for (k in 0 until numLines) {
                val frac = if (numLines == 1) 0f else (k.toFloat() / (numLines - 1)) * 2f - 1f
                val ly = cy + frac * (coilH * 0.55f)
                canvas.drawLine(left - 50f, ly, right + 50f, ly, linePaint)
                val arrowDir = if (rightIsN) 0f else PI.toFloat()
                drawFieldArrow(canvas, cx - 22f, ly, arrowDir, cyanB, 8f)
                drawFieldArrow(canvas, cx + 26f, ly, arrowDir, cyanB, 8f)
            }

            linePaint.color = Color.argb(120, 6, 182, 212)
            linePaint.strokeWidth = 2f
            val rx = coilW * 0.62f
            val ry1 = coilH * 1.25f
            val ry2 = coilH * 1.80f
            canvas.drawArc(RectF(cx - rx, cy - ry1, cx + rx, cy + ry1), 180f, 180f, false, linePaint)
            canvas.drawArc(RectF(cx - rx, cy - ry1, cx + rx, cy + ry1), 0f, 180f, false, linePaint)
            canvas.drawArc(RectF(cx - rx * 1.1f, cy - ry2, cx + rx * 1.1f, cy + ry2), 180f, 180f, false, linePaint)
            canvas.drawArc(RectF(cx - rx * 1.1f, cy - ry2, cx + rx * 1.1f, cy + ry2), 0f, 180f, false, linePaint)
            val topDir = if (rightIsN) PI.toFloat() else 0f
            drawFieldArrow(canvas, cx, cy - ry1, topDir, cyanB, 7f)
            drawFieldArrow(canvas, cx, cy + ry1, topDir, cyanB, 7f)
        }

        // Core outline
        fillPaint.color = Color.argb(38, 148, 163, 184)
        canvas.drawRoundRect(RectF(left, cy - coilH * 0.72f, right, cy + coilH * 0.72f), 10f, 10f, fillPaint)

        // Copper coil loops + ALWAYS-VISIBLE current direction arrows on front arcs
        val loops = (solenoidTurns / 120).coerceIn(5, 11)
        val dx = coilW / loops
        strokePaint.color = amberI
        strokePaint.strokeWidth = 5f
        for (idx in 0 until loops) {
            val lx = left + idx * dx
            val rect = RectF(lx - dx * 0.18f, cy - coilH * 0.85f, lx + dx * 0.52f, cy + coilH * 0.85f)
            canvas.drawArc(rect, -90f, 180f, false, strokePaint)
            // Current arrow on every front loop (rightIsN -> current flows DOWN on front side; !rightIsN -> UP)
            if (iAbs > 0.05f) {
                val ax = rect.right - 1f
                val ay = cy
                val arrowAngle = if (rightIsN) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
                drawFieldArrow(canvas, ax, ay, arrowAngle, Color.parseColor("#FEF08A"), 9f)
            }
        }

        // Lead wires dropping down with explicit current arrowheads & +/- labels
        val leadY = h * 0.79f
        val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            color = amberI
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(left + 4f, cy + coilH * 0.85f, left + 4f, leadY, wirePaint)
        canvas.drawLine(left + 4f, leadY, left + coilW * 0.34f, leadY, wirePaint)
        canvas.drawLine(right - 4f, cy + coilH * 0.85f, right - 4f, leadY, wirePaint)
        canvas.drawLine(right - 4f, leadY, right - coilW * 0.34f, leadY, wirePaint)

        // DC polarity circles & current arrows on bottom wires
        fillPaint.color = if (rightIsN) redN else blueS
        canvas.drawCircle(left + coilW * 0.34f, leadY, 7f, fillPaint)
        fillPaint.color = if (rightIsN) blueS else redN
        canvas.drawCircle(right - coilW * 0.34f, leadY, 7f, fillPaint)

        textPaint.textSize = 20f
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = if (rightIsN) redN else blueS
        canvas.drawText(if (rightIsN) "+" else "−", left + coilW * 0.34f - 20f, leadY + 6f, textPaint)
        textPaint.color = if (rightIsN) blueS else redN
        canvas.drawText(if (rightIsN) "−" else "+", right - coilW * 0.34f + 20f, leadY + 6f, textPaint)

        if (iAbs > 0.05f) {
            // Arrow on left vertical lead: if rightIsN (+ on left), current goes UP into coil
            val leftDir = if (rightIsN) (-PI / 2.0).toFloat() else (PI / 2.0).toFloat()
            val rightDir = if (rightIsN) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
            drawFieldArrow(canvas, left + 4f, (cy + coilH * 0.85f + leadY) * 0.5f, leftDir, Color.parseColor("#FEF08A"), 10f)
            drawFieldArrow(canvas, right - 4f, (cy + coilH * 0.85f + leadY) * 0.5f, rightDir, Color.parseColor("#FEF08A"), 10f)
        }

        // Pole chips
        if (iAbs > 0.05f) {
            drawChip(canvas, if (rightIsN) "S" else "N", left - 26f, cy - coilH * 0.95f, if (rightIsN) blueS else redN)
            drawChip(canvas, if (rightIsN) "N" else "S", right + 26f, cy - coilH * 0.95f, if (rightIsN) redN else blueS)
        }

        // Bottom direction pill (always shown clearly!)
        val dirTxt = when {
            iAbs <= 0.05f -> if (LangManager.isEnglish) "No current (I = 0 A)" else "Không có dòng điện (I = 0 A)"
            rightIsN -> if (LangManager.isEnglish) "I = %.1f A • Front ↓ (N right)".format(iAbs) else "Dòng I = %.1f A • Mặt trước ↓ (cực N phải)".format(iAbs)
            else -> if (LangManager.isEnglish) "I = %.1f A • Front ↑ (N left)".format(iAbs) else "Dòng I = %.1f A • Mặt trước ↑ (cực N trái)".format(iAbs)
        }
        drawChip(canvas, dirTxt, cx, h - 22f, amberI)
    }

    private fun drawInductionMode(canvas: Canvas, w: Float, h: Float) {
        val cy = h * 0.52f
        val coilX = w * 0.68f
        val coilW = min(w * 0.24f, 120f)
        val coilH = min(h * 0.28f, 80f)

        if (!draggingMagnet) {
            indMagnetVel *= 0.85f
            inducedEmf *= 0.86f
            if (abs(inducedEmf) > 0.02f) {
                animPhase += inducedEmf * 0.1f
                postInvalidateDelayed(33L)
            }
        }

        val gx = w * 0.68f
        val gy = h * 0.19f
        val gr = min(w * 0.095f, 38f)
        fillPaint.color = ContextCompat.getColor(context, R.color.canvas_surface)
        canvas.drawCircle(gx, gy, gr, fillPaint)
        strokePaint.color = if (abs(inducedEmf) > 0.3f) greenOk else ContextCompat.getColor(context, R.color.canvas_stroke)
        strokePaint.strokeWidth = 3f
        canvas.drawCircle(gx, gy, gr, strokePaint)

        val deflDeg = (inducedEmf * 14f).coerceIn(-65f, 65f)
        val needleRad = Math.toRadians((-90.0 + deflDeg))
        strokePaint.color = if (abs(inducedEmf) > 0.3f) amberI else ContextCompat.getColor(context, R.color.canvas_text_muted)
        strokePaint.strokeWidth = 3.2f
        canvas.drawLine(gx, gy + gr * 0.2f, gx + (cos(needleRad) * gr * 0.72f).toFloat(), gy + gr * 0.2f + (sin(needleRad) * gr * 0.72f).toFloat(), strokePaint)
        textPaint.color = ContextCompat.getColor(context, R.color.canvas_text)
        textPaint.textSize = 18f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("G", gx, gy + gr * 0.72f, textPaint)

        linePaint.color = ContextCompat.getColor(context, R.color.canvas_text_muted)
        linePaint.strokeWidth = 3f
        canvas.drawLine(coilX - coilW * 0.35f, cy - coilH * 0.8f, gx - gr * 0.65f, gy + gr * 0.65f, linePaint)
        canvas.drawLine(coilX + coilW * 0.35f, cy - coilH * 0.8f, gx + gr * 0.65f, gy + gr * 0.65f, linePaint)

        val loops = 6
        val dx = coilW / loops
        strokePaint.color = if (abs(inducedEmf) > 0.25f) greenOk else amberI
        strokePaint.strokeWidth = 6f
        for (i in 0 until loops) {
            val lx = coilX - coilW / 2f + i * dx
            val rect = RectF(lx - dx * 0.15f, cy - coilH * 0.8f, lx + dx * 0.55f, cy + coilH * 0.8f)
            canvas.drawArc(rect, -90f, 180f, false, strokePaint)
        }

        val magHalfW = min(w * 0.14f, 70f)
        val magHalfH = min(h * 0.085f, 25f)
        val mx = (indMagnetNx * w).coerceIn(magHalfW + 14f, w - magHalfW - 14f)
        drawBarMagnet(canvas, mx, cy, magHalfW, magHalfH, flip = coilFlip < 0f)

        val hint = if (abs(inducedEmf) > 0.2f) {
            if (LangManager.isEnglish) "Induced EMF: e = %.2f V".format(inducedEmf)
            else "Đang cảm ứng: e = %.2f V".format(inducedEmf)
        } else {
            if (LangManager.isEnglish) "Drag magnet in/out of the coil"
            else "Kéo thanh nam châm vào/ra ống dây"
        }
        drawChip(canvas, hint, w * 0.5f, h - 26f, if (abs(inducedEmf) > 0.2f) greenOk else violet)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return false

        when (mode) {
            Mode.MAGNET -> {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val cpx = compassNx * w
                        val cpy = compassNy * h
                        if (hypot(event.x - cpx, event.y - cpy) < 60f) {
                            draggingCompass = true
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        } else {
                            compassNx = (event.x / w).coerceIn(0.08f, 0.92f)
                            compassNy = (event.y / h).coerceIn(0.12f, 0.88f)
                            notifyMetrics()
                            invalidate()
                            return true
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (draggingCompass) {
                            compassNx = (event.x / w).coerceIn(0.08f, 0.92f)
                            compassNy = (event.y / h).coerceIn(0.12f, 0.88f)
                            notifyMetrics()
                            invalidate()
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        draggingCompass = false
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }
            Mode.INDUCTION -> {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        draggingMagnet = true
                        lastTouchX = event.x
                        lastTouchTime = System.currentTimeMillis()
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (draggingMagnet) {
                            val now = System.currentTimeMillis()
                            val dt = ((now - lastTouchTime).coerceAtLeast(8L)) / 1000f
                            val dx = event.x - lastTouchX
                            indMagnetNx = (indMagnetNx + dx / w).coerceIn(0.12f, 0.88f)
                            indMagnetVel = (dx / w) / dt

                            val dist = (indMagnetNx - 0.68f)
                            val flux = (exp(-dist * dist * 16f) * coilFlip)
                            val dFlux = flux - lastFlux
                            lastFlux = flux
                            inducedEmf = (-dFlux / dt * 0.45f).coerceIn(-5f, 5f)

                            lastTouchX = event.x
                            lastTouchTime = now
                            notifyMetrics()
                            invalidate()
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        draggingMagnet = false
                        parent?.requestDisallowInterceptTouchEvent(false)
                        notifyMetrics()
                        invalidate()
                    }
                }
            }
            Mode.SOLENOID -> return false
        }
        return super.onTouchEvent(event)
    }

    fun flipInductionMagnet() {
        coilFlip = -coilFlip
        notifyMetrics()
        invalidate()
    }

    fun notifyMetrics() {
        val en = LangManager.isEnglish
        val list = mutableListOf<MagMetric>()
        val statusText: String
        val statusColor: String

        when (mode) {
            Mode.MAGNET -> {
                val (bx, by) = dipoleField(compassNx * 100f, compassNy * 100f, 65f, 52f, 35f, 52f)
                val relB = (hypot(bx, by) * 65000f).coerceIn(0.1f, 99f)
                val deg = ((-Math.toDegrees(atan2(by, bx).toDouble())).roundToInt() + 360) % 360
                list.add(MagMetric(if (en) "Angle <i>B⃗</i>" else "Góc <i>B⃗</i>", "$deg°", "#8B5CF6"))
                list.add(MagMetric(if (en) "Rel. <i>B</i>" else "<i>B</i> tương đối", "%.1f mT".format(relB), "#06B6D4"))
                list.add(MagMetric(if (en) "Poles" else "Cực nguồn", "N → S", "#EF4444"))
                statusText = if (en) "Drag compass around magnet to inspect field lines" else "Kéo kim la bàn quanh nam châm để xem hướng đường sức từ"
                statusColor = "#06B6D4"
            }
            Mode.SOLENOID -> {
                val mu0 = 4.0 * Math.PI * 1e-7
                val bMt = mu0 * solenoidTurns * solenoidMag * 1000.0
                val pole = when {
                    solenoidMag <= 0.05f -> if (en) "None" else "Không có"
                    solenoidDir >= 0 -> if (en) "Right = N" else "Phải = N"
                    else -> if (en) "Left = N" else "Trái = N"
                }
                list.add(MagMetric(if (en) "<i>B</i> inside" else "<i>B</i> trong ống", "%.2f mT".format(bMt), "#06B6D4"))
                list.add(MagMetric(if (en) "Current <i>I</i>" else "Dòng <i>I</i>", "%.1f A".format(solenoidMag), "#F59E0B"))
                list.add(MagMetric(if (en) "Turns <i>n</i>" else "Số vòng <i>n</i>", if (en) "$solenoidTurns t/m" else "$solenoidTurns v/m", "#8B5CF6"))
                list.add(MagMetric(if (en) "Pole" else "Cực từ", pole, "#EF4444"))
                statusText = if (en) "Right-hand grip rule: thumb points to North (N)" else "Quy tắc nắm tay phải: ngón cái chỉ cực Bắc (N)"
                statusColor = "#10B981"
            }
            Mode.INDUCTION -> {
                val dist = (indMagnetNx - 0.68f)
                val flux = (exp(-dist * dist * 16f) * 1.2 * coilFlip)
                list.add(MagMetric(if (en) "Flux <i>Φ</i>" else "Từ thông <i>Φ</i>", "%.2f mWb".format(flux), "#06B6D4"))
                list.add(MagMetric(if (en) "<i>e</i><sub><small>ind</small></sub>" else "<i>e</i><sub><small>cư</small></sub>", "%.2f V".format(inducedEmf), "#F59E0B"))
                list.add(MagMetric(if (en) "Magnet" else "Chiều NC", if (coilFlip > 0) "S – N" else "N – S", "#EF4444"))
                statusText = if (abs(inducedEmf) > 0.25f) {
                    if (en) "Induced EMF opposes flux change (Lenz's law)" else "Suất điện động cảm ứng chống lại sự biến thiên từ thông (Lenz)"
                } else {
                    if (en) "Drag magnet swiftly through coil to deflect G" else "Kéo nam châm nhanh qua ống dây để thấy kim điện kế lệch"
                }
                statusColor = if (abs(inducedEmf) > 0.25f) "#10B981" else "#8B5CF6"
            }
        }
        onMetricsUpdated?.invoke(list, statusText, statusColor)
    }
}
