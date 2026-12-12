package com.example.audio360

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import java.io.File
import kotlin.math.*

class WheelPlaylistView(ctx: Context) : View(ctx) {
    var songs: List<File> = emptyList()
        set(value) {
            field = value
            if (value.isEmpty()) { selectedIndex = 0; currentOffset = 0f }
            else {
                selectedIndex = selectedIndex.coerceIn(0, value.size - 1)
                currentOffset = selectedIndex.toFloat()
            }
            invalidate()
        }

    var playingIndex: Int = -1
        set(value) { field = value; invalidate() }

    var isPlayingCurrent: Boolean = false
        set(value) { field = value; invalidate() }

    var onPlaySongAt: ((Int) -> Unit)? = null

    private var selectedIndex = 0
    private var currentOffset = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var snapAnim: ValueAnimator? = null
    private val centerBarRect = RectF()

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 31f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun focusIndex(idx: Int) {
        if (idx in songs.indices) {
            selectedIndex = idx
            animateTo(idx.toFloat())
        }
    }

    private fun animateTo(target: Float) {
        snapAnim?.cancel()
        snapAnim = ValueAnimator.ofFloat(currentOffset, target).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { currentOffset = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (songs.isEmpty()) return super.onTouchEvent(ev)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                snapAnim?.cancel()
                downY = ev.y; lastY = ev.y; dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = ev.y - lastY
                if (abs(ev.y - downY) > 12f) dragging = true
                if (dragging) {
                    currentOffset = (currentOffset - dy / 115f).coerceIn(0f, (songs.size - 1).toFloat())
                    lastY = ev.y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    selectedIndex = currentOffset.roundToInt().coerceIn(0, songs.size - 1)
                    animateTo(selectedIndex.toFloat())
                } else {
                    if (centerBarRect.contains(ev.x, ev.y)) {
                        onPlaySongAt?.invoke(selectedIndex)
                    } else if (ev.y < centerBarRect.top && ev.y > centerBarRect.top - 160f && selectedIndex > 0) {
                        selectedIndex--
                        animateTo(selectedIndex.toFloat())
                    } else if (ev.y > centerBarRect.bottom && ev.y < centerBarRect.bottom + 160f && selectedIndex < songs.size - 1) {
                        selectedIndex++
                        animateTo(selectedIndex.toFloat())
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cy = h / 2f
        centerBarRect.setEmpty()

        if (songs.isEmpty()) {
            p.style = Paint.Style.FILL; p.color = Color.parseColor("#64748B")
            p.textSize = 33f; p.textAlign = Paint.Align.CENTER
            c.drawText("No 8D songs in playlist yet", w / 2f, cy - 10f, p)
            p.textSize = 25f
            c.drawText("Tap 'Convert Audio' to add songs", w / 2f, cy + 34f, p)
            return
        }

        val indices = songs.indices.sortedByDescending { abs(it - currentOffset) }
        for (i in indices) {
            val rel = i - currentOffset
            if (abs(rel) > 2.2f) continue

            val scale = (1f - abs(rel) * 0.14f).coerceIn(0.65f, 1.0f)
            val alpha = (255 * (1f - abs(rel) * 0.38f)).toInt().coerceIn(45, 255)
            val isCenter = abs(rel) < 0.35f
            val isThisPlaying = (i == playingIndex)

            val barW = (w - 36f) * scale
            val barH = 116f * scale
            val itemY = cy + rel * 126f
            val left = (w - barW) / 2f
            val rect = RectF(left, itemY - barH / 2f, left + barW, itemY + barH / 2f)
            if (isCenter) centerBarRect.set(rect)

            val rad = 28f * scale
            p.style = Paint.Style.FILL
            p.color = if (isCenter || isThisPlaying) Color.argb(alpha, 20, 27, 48) else Color.argb(alpha, 16, 21, 38)
            c.drawRoundRect(rect, rad, rad, p)

            p.style = Paint.Style.STROKE
            p.strokeWidth = if (isCenter) 3.2f else 2f
            p.color = if (isThisPlaying) Color.argb(alpha, 56, 189, 248) else if (isCenter) Color.argb(alpha, 56, 189, 248) else Color.argb(alpha, 51, 65, 85)
            c.drawRoundRect(rect, rad, rad, p)

            val rightPad = if (isCenter) 98f * scale else 24f * scale
            tp.color = Color.argb(alpha, 255, 255, 255)
            tp.textSize = 31f * scale
            val rawName = songs[i].nameWithoutExtension
            val ellipsized = TextUtils.ellipsize(rawName, tp, barW - 36f * scale - rightPad, TextUtils.TruncateAt.END).toString()
            c.drawText(ellipsized, left + 28f * scale, itemY + 11f * scale, tp)

            if (isCenter) {
                val btnR = 34f * scale
                val btnCx = rect.right - 54f * scale
                val btnCy = itemY
                p.style = Paint.Style.FILL; p.color = Color.argb(alpha, 79, 70, 229)
                c.drawCircle(btnCx, btnCy, btnR, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * scale; p.color = Color.argb(alpha, 165, 180, 252)
                c.drawCircle(btnCx, btnCy, btnR, p)

                p.style = Paint.Style.FILL; p.color = Color.argb(alpha, 255, 255, 255)
                if (isThisPlaying && isPlayingCurrent) {
                    val bw = 5f * scale; val bh = 18f * scale
                    c.drawRect(btnCx - 9f * scale, btnCy - bh / 2f, btnCx - 9f * scale + bw, btnCy + bh / 2f, p)
                    c.drawRect(btnCx + 4f * scale, btnCy - bh / 2f, btnCx + 4f * scale + bw, btnCy + bh / 2f, p)
                } else {
                    val tri = Path().apply {
                        moveTo(btnCx - 6f * scale, btnCy - 11f * scale)
                        lineTo(btnCx + 12f * scale, btnCy)
                        lineTo(btnCx - 6f * scale, btnCy + 11f * scale)
                        close()
                    }
                    c.drawPath(tri, p)
                }
            }
        }
    }
}
