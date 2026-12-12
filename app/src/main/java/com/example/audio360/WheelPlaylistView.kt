package com.example.audio360

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import java.io.File
import kotlin.math.*

class WheelPlaylistView(ctx: Context) : View(ctx) {
    var songs: List<File> = emptyList()
        set(value) {
            field = value
            scrollPos = scrollPos.coerceIn(0f, maxOf(0f, (value.size - 1).toFloat()))
            invalidate()
        }

    var playingIndex: Int = -1
    var isPlayingCurrent: Boolean = false
    var onPlaySongAt: ((Int) -> Unit)? = null

    private var scrollPos = 0f
    private var lastTouchX = 0f
    private var isDragging = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)

    fun focusIndex(idx: Int) {
        if (idx in songs.indices) {
            scrollPos = idx.toFloat()
            invalidate()
        }
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (songs.isEmpty()) return super.onTouchEvent(ev)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> { lastTouchX = ev.x; isDragging = false; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - lastTouchX
                if (abs(dx) > 10f) isDragging = true
                if (isDragging) {
                    scrollPos = (scrollPos - dx / 250f).coerceIn(0f, (songs.size - 1).toFloat())
                    lastTouchX = ev.x
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!isDragging) {
                    val centerIdx = scrollPos.roundToInt().coerceIn(songs.indices)
                    val cx = width / 2f
                    val tapOffset = ((ev.x - cx) / 260f).roundToInt()
                    val targetIdx = (centerIdx + tapOffset).coerceIn(songs.indices)
                    if (targetIdx == centerIdx) onPlaySongAt?.invoke(targetIdx)
                    else { scrollPos = targetIdx.toFloat(); invalidate() }
                } else {
                    scrollPos = scrollPos.roundToInt().toFloat().coerceIn(0f, (songs.size - 1).toFloat())
                    invalidate()
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f

        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.argb(40, 56, 189, 248)
        c.drawArc(RectF(cx - w * 0.46f, cy - h * 0.42f, cx + w * 0.46f, cy + h * 0.42f), 195f, 150f, false, p)

        if (songs.isEmpty()) {
            tp.color = Color.parseColor("#64748B"); tp.textSize = 34f; tp.textAlign = Paint.Align.CENTER
            tp.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c.drawText("No 8D songs in playlist", cx, cy + 8f, tp)
            return
        }

        val order = songs.indices.sortedByDescending { abs(it - scrollPos) }
        for (i in order) {
            val diff = i - scrollPos
            if (abs(diff) > 2.4f) continue
            val scale = (1f - abs(diff) * 0.25f).coerceIn(0.45f, 1f)
            val cardW = 240f * scale; val cardH = 220f * scale
            val x = cx + diff * 255f; val y = cy + (diff * diff) * 14f
            val alpha = (255 * (1f - abs(diff) * 0.34f)).toInt().coerceIn(45, 255)
            val isCenter = abs(diff) < 0.35f
            val isThisPlaying = (i == playingIndex)

            val rect = RectF(x - cardW / 2f, y - cardH / 2f, x + cardW / 2f, y + cardH / 2f)
            p.style = Paint.Style.FILL
            p.color = if (isThisPlaying) Color.argb(alpha, 26, 38, 72) else Color.argb(alpha, 20, 26, 46)
            c.drawRoundRect(rect, 34f * scale, 34f * scale, p)

            p.style = Paint.Style.STROKE; p.strokeWidth = if (isCenter) 3.5f else 2f
            p.color = if (isThisPlaying) Color.argb(alpha, 56, 189, 248) else if (isCenter) Color.argb(alpha, 129, 140, 248) else Color.argb(alpha, 51, 65, 85)
            c.drawRoundRect(rect, 34f * scale, 34f * scale, p)

            val discR = 44f * scale; val discY = y - 24f * scale
            p.style = Paint.Style.FILL; p.color = Color.argb(alpha, 15, 23, 42); c.drawCircle(x, discY, discR, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f * scale
            p.color = if (isThisPlaying) Color.argb(alpha, 244, 63, 94) else Color.argb(alpha, 56, 189, 248); c.drawCircle(x, discY, discR, p)

            p.style = Paint.Style.FILL; p.color = Color.argb(alpha, 255, 255, 255)
            if (isThisPlaying && isPlayingCurrent) {
                val bw = 5.5f * scale; val bh = 18f * scale
                c.drawRect(x - 10f * scale, discY - bh / 2, x - 10f * scale + bw, discY + bh / 2, p)
                c.drawRect(x + 4.5f * scale, discY - bh / 2, x + 4.5f * scale + bw, discY + bh / 2, p)
            } else {
                val tri = Path().apply {
                    moveTo(x - 7f * scale, discY - 11f * scale)
                    lineTo(x + 13f * scale, discY)
                    lineTo(x - 7f * scale, discY + 11f * scale)
                    close()
                }
                c.drawPath(tri, p)
            }

            val rawName = songs[i].nameWithoutExtension
            val shortName = if (rawName.length > 13) rawName.take(12) + ".." else rawName
            tp.color = Color.argb(alpha, 255, 255, 255); tp.textSize = 26f * scale; tp.textAlign = Paint.Align.CENTER
            tp.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            c.drawText(shortName, x, y + 54f * scale, tp)
        }
    }
}
