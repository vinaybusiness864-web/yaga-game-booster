package com.yaga.gamebooster

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** Animated Arc Reactor core (prototype idea, native implementation). Tap = boost pulse. */
class ArcReactorView(context: Context) : View(context) {
    var coreColor: Int = Color.parseColor("#FFD700")
        set(value) { field = value; invalidate() }
    private var angle = 0f
    private var pulse = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = true
        setOnClickListener { pulse = 1f }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f * 0.92f
        angle = (angle + 1.6f) % 360f
        if (pulse > 0f) pulse = (pulse - 0.02f).coerceAtLeast(0f)
        val glow = 0.75f + 0.25f * sin(System.currentTimeMillis() / 420.0).toFloat() + pulse

        // outer ring
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.045f
        paint.color = coreColor
        paint.alpha = (120 * glow).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r * 0.96f, paint)

        // rotating arc segments (3 layers, opposite directions)
        val layers = listOf(
            Triple(0.84f, angle, 6),
            Triple(0.68f, -angle * 1.4f, 8),
            Triple(0.52f, angle * 2.1f, 10)
        )
        for ((rf, rot, count) in layers) {
            val rect = RectF(cx - r * rf, cy - r * rf, cx + r * rf, cy + r * rf)
            paint.strokeWidth = r * 0.07f
            paint.alpha = (200 * glow).toInt().coerceIn(0, 255)
            val sweep = 360f / count * 0.55f
            for (i in 0 until count) {
                canvas.drawArc(rect, rot + i * 360f / count, sweep, false, paint)
            }
        }

        // spokes
        paint.strokeWidth = r * 0.035f
        paint.alpha = (160 * glow).toInt().coerceIn(0, 255)
        for (i in 0 until 6) {
            val a = Math.toRadians((angle * 0.6f + i * 60f).toDouble())
            canvas.drawLine(
                cx + (r * 0.30f * cos(a)).toFloat(), cy + (r * 0.30f * sin(a)).toFloat(),
                cx + (r * 0.80f * cos(a)).toFloat(), cy + (r * 0.80f * sin(a)).toFloat(), paint)
        }

        // core
        paint.style = Paint.Style.FILL
        paint.color = coreColor
        paint.alpha = (90 * glow).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r * (0.30f + pulse * 0.06f), paint)
        paint.color = Color.WHITE
        paint.alpha = (235 * glow).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r * 0.17f, paint)
        paint.color = coreColor
        paint.alpha = 255
        canvas.drawCircle(cx, cy, r * 0.10f, paint)

        postInvalidateDelayed(33) // ~30fps animation, battery-friendly
    }
}
