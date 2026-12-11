package com.example.audio360

import android.content.Context
import android.graphics.*
import android.view.View

class AuroraOverlayView(ctx: Context) : View(ctx) {
    private data class Puff(val x: Float, val y: Float, val startTime: Long, val hueShift: Float)
    private val puffs = mutableListOf<Puff>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val durationMs = 750L

    fun spawnBurst(x: Float, y: Float) {
        puffs.add(Puff(x, y, System.currentTimeMillis(), (Math.random() * 360).toFloat()))
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        if (puffs.isEmpty()) return
        val now = System.currentTimeMillis()
        val it = puffs.iterator()
        while (it.hasNext()) {
            val puff = it.next()
            val elapsed = now - puff.startTime
            if (elapsed >= durationMs) {
                it.remove()
                continue
            }
            val t = elapsed.toFloat() / durationMs
            val ease = 1f - (1f - t) * (1f - t)
            val radius = 30f + 220f * ease
            val alpha = ((1f - t) * 185).toInt().coerceIn(0, 255)

            val colors = intArrayOf(
                Color.argb(alpha, 56, 189, 248),
                Color.argb((alpha * 0.85f).toInt(), 244, 63, 94),
                Color.argb((alpha * 0.7f).toInt(), 168, 85, 247),
                Color.argb((alpha * 0.5f).toInt(), 52, 211, 153),
                Color.TRANSPARENT
            )
            p.shader = RadialGradient(puff.x, puff.y, radius, colors, floatArrayOf(0f, 0.35f, 0.65f, 0.85f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(puff.x, puff.y, radius, p)
            p.shader = null
        }
        if (puffs.isNotEmpty()) postInvalidateOnAnimation()
    }
}
