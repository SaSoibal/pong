package com.pixo.companion.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.pixo.companion.core.model.MascotVisualState
import kotlin.math.sin

/**
 * Lightweight vector mascot view inspired by the Pixo concept sheets:
 * white rounded shell, dark glossy visor, glowing cyan eyes/waveform, and twin antennae.
 * Designed as a drop-in swap target for a Rive animation asset in Phase 2.
 */
class PixoMascotView(context: Context) : View(context) {

    var visualState: MascotVisualState = MascotVisualState.IDLE
        set(value) {
            field = value
            invalidate()
        }

    var isFullBodyMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F4FAFC") }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
    }
    private val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1B2B") }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#67E8F9")
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.FILL
    }
    private val glowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#67E8F9")
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0EA5E9") }

    private val rect = RectF()
    private var tick = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val unit = minOf(w, h)
        borderPaint.strokeWidth = unit * 0.045f
        glowStrokePaint.strokeWidth = unit * 0.05f

        val cx = w / 2f
        val headTop = if (isFullBodyMode) h * 0.22f else h * 0.24f
        val headH = if (isFullBodyMode) h * 0.44f else h * 0.60f
        val headW = if (isFullBodyMode) unit * 0.66f else unit * 0.80f

        // Twin antennae
        val antBaseY = headTop + headH * 0.04f
        val antTopY = headTop - headH * 0.22f
        val antOffset = headW * 0.28f
        glowStrokePaint.color = Color.parseColor("#94A3B8")
        canvas.drawLine(cx - antOffset, antBaseY, cx - antOffset * 1.25f, antTopY, glowStrokePaint)
        canvas.drawLine(cx + antOffset, antBaseY, cx + antOffset * 1.25f, antTopY, glowStrokePaint)
        glowStrokePaint.color = Color.parseColor("#67E8F9")
        canvas.drawCircle(cx - antOffset * 1.25f, antTopY, unit * 0.055f, glowPaint)
        canvas.drawCircle(cx + antOffset * 1.25f, antTopY, unit * 0.055f, glowPaint)

        // Optional simple rounded torso in Full-Body mode (>= 96dp)
        if (isFullBodyMode) {
            val bodyTop = headTop + headH * 0.94f
            rect.set(cx - headW * 0.34f, bodyTop, cx + headW * 0.34f, h * 0.92f)
            canvas.drawRoundRect(rect, unit * 0.14f, unit * 0.14f, shellPaint)
            canvas.drawRoundRect(rect, unit * 0.14f, unit * 0.14f, borderPaint)
            canvas.drawCircle(cx, bodyTop + (h * 0.92f - bodyTop) * 0.45f, unit * 0.07f, accentPaint)
        }

        // Head shell
        rect.set(cx - headW / 2f, headTop, cx + headW / 2f, headTop + headH)
        canvas.drawRoundRect(rect, headH * 0.40f, headH * 0.40f, shellPaint)
        canvas.drawRoundRect(rect, headH * 0.40f, headH * 0.40f, borderPaint)

        // Dark visor
        val padX = headW * 0.12f
        val padY = headH * 0.16f
        rect.set(cx - headW / 2f + padX, headTop + padY, cx + headW / 2f - padX, headTop + headH - padY)
        val visorCy = rect.centerY()
        val visorW = rect.width()
        val visorH = rect.height()
        canvas.drawRoundRect(rect, visorH * 0.36f, visorH * 0.36f, visorPaint)

        // Expressive visor face by state
        when (visualState) {
            MascotVisualState.IDLE -> {
                val eyeX = visorW * 0.22f
                val eyeR = visorH * 0.16f
                rect.set(cx - eyeX - eyeR, visorCy - eyeR * 0.8f, cx - eyeX + eyeR, visorCy + eyeR * 1.1f)
                canvas.drawArc(rect, 180f, 180f, false, glowStrokePaint)
                rect.set(cx + eyeX - eyeR, visorCy - eyeR * 0.8f, cx + eyeX + eyeR, visorCy + eyeR * 1.1f)
                canvas.drawArc(rect, 180f, 180f, false, glowStrokePaint)
                rect.set(cx - eyeR * 0.8f, visorCy + visorH * 0.06f, cx + eyeR * 0.8f, visorCy + visorH * 0.28f)
                canvas.drawArc(rect, 0f, 180f, false, glowStrokePaint)
            }
            MascotVisualState.LISTENING -> {
                val eyeX = visorW * 0.22f
                canvas.drawCircle(cx - eyeX, visorCy, visorH * 0.15f, glowPaint)
                canvas.drawCircle(cx + eyeX, visorCy, visorH * 0.15f, glowPaint)
                glowStrokePaint.alpha = 180
                canvas.drawCircle(cx - antOffset * 1.25f, antTopY, unit * 0.095f, glowStrokePaint)
                canvas.drawCircle(cx + antOffset * 1.25f, antTopY, unit * 0.095f, glowStrokePaint)
                glowStrokePaint.alpha = 255
            }
            MascotVisualState.SCANNING -> {
                val scanY = visorCy + sin(tick.toDouble()).toFloat() * (visorH * 0.28f)
                canvas.drawLine(
                    cx - visorW * 0.36f,
                    scanY,
                    cx + visorW * 0.36f,
                    scanY,
                    glowStrokePaint
                )
                tick += 0.22f
                postInvalidateDelayed(33L)
            }
            MascotVisualState.THINKING -> {
                val r = visorH * 0.24f
                rect.set(cx - r, visorCy - r, cx + r, visorCy + r)
                canvas.drawArc(rect, (tick * 12f) % 360f, 220f, false, glowStrokePaint)
                tick += 0.8f
                postInvalidateDelayed(33L)
            }
            MascotVisualState.SPEAKING -> {
                val bars = 5
                val gap = visorW * 0.12f
                val startX = cx - gap * (bars - 1) / 2f
                for (i in 0 until bars) {
                    val wave = (0.35f + 0.65f * kotlin.math.abs(sin((tick + i * 0.85f).toDouble())).toFloat())
                    val half = visorH * 0.28f * wave
                    val x = startX + i * gap
                    canvas.drawLine(x, visorCy - half, x, visorCy + half, glowStrokePaint)
                }
                tick += 0.28f
                postInvalidateDelayed(40L)
            }
        }
    }
}
