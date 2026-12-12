package com.example.audio360

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*
import kotlin.random.Random

class AuroraOverlayView(ctx: Context) : View(ctx) {
    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val size: Float,
        val isSmoke: Boolean,
        val isCyan: Boolean,
        val startTime: Long,
        val lifeMs: Long
    )

    private val particles = mutableListOf<Particle>()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun spawnBurst(rawX: Float, rawY: Float) {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val cx = rawX - loc[0]
        val cy = rawY - loc[1]
        val now = System.currentTimeMillis()

        // 28 Smoky Nebula Swirl Particles
        for (i in 0 until 28) {
            val angle = (i * (360.0 / 28.0) + Random.nextDouble(-10.0, 10.0)) * (PI / 180.0)
            val speed = Random.nextDouble(2.4, 4.6).toFloat()
            particles.add(
                Particle(
                    x = cx,
                    y = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    size = Random.nextDouble(18.0, 32.0).toFloat(),
                    isSmoke = true,
                    isCyan = (i % 2 == 0),
                    startTime = now,
                    lifeMs = Random.nextLong(480L, 620L)
                )
            )
        }

        // 34 Sparkling Dust Particles
        for (i in 0 until 34) {
            val angle = Random.nextDouble(0.0, 2 * PI)
            val speed = Random.nextDouble(3.0, 6.2).toFloat()
            particles.add(
                Particle(
                    x = cx,
                    y = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    size = Random.nextDouble(2.2, 4.5).toFloat(),
                    isSmoke = false,
                    isCyan = Random.nextBoolean(),
                    startTime = now,
                    lifeMs = Random.nextLong(420L, 580L)
                )
            )
        }
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        if (particles.isEmpty()) return
        val now = System.currentTimeMillis()
        val it = particles.iterator()

        while (it.hasNext()) {
            val pt = it.next()
            val elapsed = now - pt.startTime
            if (elapsed >= pt.lifeMs) {
                it.remove()
                continue
            }

            // Swirl & Drag Physics
            val swirl = 0.065f
            val nvx = pt.vx * 0.94f - pt.vy * swirl
            val nvy = pt.vy * 0.94f + pt.vx * swirl
            pt.vx = nvx
            pt.vy = nvy
            pt.x += pt.vx
            pt.y += pt.vy

            val t = elapsed.toFloat() / pt.lifeMs
            val alpha = ((1f - t) * (if (pt.isSmoke) 125 else 235)).toInt().coerceIn(0, 255)
            val baseColor = if (pt.isCyan) Color.rgb(56, 189, 248) else Color.rgb(52, 211, 153)

            if (pt.isSmoke) {
                val r = pt.size * (0.7f + 0.5f * t)
                val c1 = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                val c2 = Color.argb((alpha * 0.4f).toInt(), 20, 184, 166)
                p.shader = RadialGradient(pt.x, pt.y, r, intArrayOf(c1, c2, Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(pt.x, pt.y, r, p)
                p.shader = null
            } else {
                p.style = Paint.Style.FILL
                p.color = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                c.drawCircle(pt.x, pt.y, pt.size, p)
            }
        }

        if (particles.isNotEmpty()) postInvalidateOnAnimation()
    }
}
