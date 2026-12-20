package com.abyss.ffesp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

@SuppressLint("ViewConstructor")
class OverlayView(context: Context) : View(context) {

    private val boxes = ArrayList<Detection>()

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = 0xFF39FF14.toInt()
    }

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFF3B30.toInt()
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 28f
        setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    private var srcW = 1
    private var srcH = 1
    private var frame = RectF()
    private var lastW = 0
    private var lastH = 0

    fun setDetections(list: List<Detection>, sw: Int, sh: Int) {
        boxes.clear()
        boxes.addAll(list)
        if (sw > 0) srcW = sw
        if (sh > 0) srcH = sh
        recalcFrame(lastW, lastH)
        invalidate()
    }

    fun screenRect(d: Detection): RectF {
        if (frame.width() <= 0f || srcW <= 0) return RectF()
        val k = frame.width() / srcW
        return RectF(
            frame.left + d.rect.left * k,
            frame.top + d.rect.top * k,
            frame.left + d.rect.right * k,
            frame.top + d.rect.bottom * k
        )
    }

    fun closestDetection(): Detection? {
        if (boxes.isEmpty() || frame.width() <= 0f) return null
        val cx = width / 2f
        val cy = height / 2f
        var best: Detection? = null
        var bestD = Float.MAX_VALUE

        for (d in boxes) {
            val r = screenRect(d)
            val dx = r.centerX() - cx
            val dy = r.centerY() - cy
            val dist = dx * dx + dy * dy
            if (dist < bestD) {
                bestD = dist
                best = d
            }
        }
        return best
    }

    private fun recalcFrame(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || srcW <= 0 || srcH <= 0) return
        val s = minOf(w.toFloat() / srcW, h.toFloat() / srcH)
        val dx = (w - srcW * s) / 2f
        val dy = (h - srcH * s) / 2f
        frame = RectF(dx, dy, dx + srcW * s, dy + srcH * s)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        lastW = w
        lastH = h
        recalcFrame(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (boxes.isEmpty() || frame.width() <= 0f) return

        for (d in boxes) {
            val r = screenRect(d)
            if (r.width() <= 0f || r.height() <= 0f) continue

            canvas.drawRect(r, boxPaint)

            val hx = r.centerX()
            val hy = r.top + r.height() * 0.22f
            canvas.drawCircle(hx, hy, 7f, headPaint)

            canvas.drawText(
                "${(d.score * 100).toInt()}%",
                r.left,
                (r.top - 8f).coerceAtLeast(24f),
                textPaint
            )
        }
    }
}
