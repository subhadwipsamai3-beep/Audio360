package com.example.audio360

import android.content.Context
import android.graphics.*
import android.view.*
import android.widget.OverScroller
import java.io.File
import kotlin.math.*

class WheelPlaylistView(ctx: Context) : View(ctx) {
    var songs: List<File> = emptyList()
        set(value) {
            field = value
            if (currentIndex >= value.size) currentIndex = max(0, value.size - 1)
            scrollYPos = currentIndex * itemHeight
            invalidate()
        }
    var currentIndex = 0
    var isPlayingCurrent = false
    var onPlaySongAt: ((Int) -> Unit)? = null

    private val itemHeight = 148f
    private var scrollYPos = 0f
    private var lastTouchY = 0f
    private var downY = 0f
    private var isDragging = false
    private val scroller = OverScroller(ctx)
    private var velocityTracker: VelocityTracker? = null

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textSize = 26f }

    fun focusIndex(idx: Int) {
        if (idx in songs.indices) {
            currentIndex = idx
            scroller.startScroll(0, scrollYPos.toInt(), 0, (idx * itemHeight - scrollYPos).toInt(), 280)
            invalidate()
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollYPos = scroller.currY.toFloat()
            invalidate()
        }
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (songs.isEmpty()) return false
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
        velocityTracker?.addMovement(ev)

        val maxScroll = max(0f, (songs.size - 1) * itemHeight)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                lastTouchY = ev.y; downY = ev.y; isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = lastTouchY - ev.y
                if (abs(ev.y - downY) > 12f) isDragging = true
                if (isDragging) {
                    scrollYPos = (scrollYPos + dy).coerceIn(0f, maxScroll)
                    invalidate()
                }
                lastTouchY = ev.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!isDragging) {
                    val centerIdx = (scrollYPos / itemHeight).roundToInt().coerceIn(0, songs.size - 1)
                    if (abs(ev.y - height / 2f) < itemHeight * 0.65f) {
                        onPlaySongAt?.invoke(centerIdx)
                    } else {
                        val clickedOffset = ((ev.y - height / 2f) / itemHeight).roundToInt()
                        val target = (centerIdx + clickedOffset).coerceIn(0, songs.size - 1)
                        focusIndex(target)
                    }
                } else {
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vy = -(velocityTracker?.yVelocity ?: 0f)
                    scroller.fling(0, scrollYPos.toInt(), 0, vy.toInt(), 0, 0, 0, maxScroll.toInt())
                    postDelayed({
                        val snapIdx = (scroller.finalY / itemHeight).roundToInt().coerceIn(0, songs.size - 1)
                        focusIndex(snapIdx)
                    }, 180)
                    invalidate()
                }
                velocityTracker?.recycle(); velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun onDraw(c: Canvas) {
        val cy = height / 2f
        if (songs.isEmpty()) {
            txtP.textSize = 36f; txtP.textAlign = Paint.Align.CENTER; txtP.color = Color.parseColor("#64748B")
            c.drawText("No 8D songs in playlist yet", width / 2f, cy - 10f, txtP)
            c.drawText("Tap 'Convert Audio' to add songs", width / 2f, cy + 36f, subP.apply { textAlign = Paint.Align.CENTER })
            return
        }

        val centerFloat = scrollYPos / itemHeight
        for (i in songs.indices) {
            val diff = i - centerFloat
            val yPos = cy + diff * itemHeight
            if (yPos < -itemHeight || yPos > height + itemHeight) continue

            val normDist = (abs(diff) / 2.6f).coerceIn(0f, 1f)
            val scale = 1.0f - 0.26f * normDist
            val alpha = ((1.0f - 0.72f * normDist) * 255).toInt().coerceIn(25, 255)
            val isCenter = abs(diff) < 0.45f

            val cardW = (width - 24f) * scale
            val cardH = (itemHeight - 22f) * scale
            val left = (width - cardW) / 2f
            val top = yPos - cardH / 2f
            val rect = RectF(left, top, left + cardW, top + cardH)

            // Transparent Glassy Card
            p.style = Paint.Style.FILL
            p.color = if (isCenter) Color.argb(alpha, 30, 41, 75) else Color.argb((alpha * 0.65f).toInt(), 20, 27, 48)
            c.drawRoundRect(rect, 28f * scale, 28f * scale, p)

            p.style = Paint.Style.STROKE
            p.strokeWidth = if (isCenter) 3.5f else 2f
            p.color = if (isCenter) Color.argb(alpha, 56, 189, 248) else Color.argb((alpha * 0.5f).toInt(), 100, 116, 139)
            c.drawRoundRect(rect, 28f * scale, 28f * scale, p)

            // Song Name
            txtP.textAlign = Paint.Align.LEFT
            txtP.textSize = 36f * scale
            txtP.color = Color.argb(alpha, 255, 255, 255)
            val title = songs[i].nameWithoutExtension
            val maxChars = if (isCenter) 22 else 26
            val dispTitle = if (title.length > maxChars) title.substring(0, maxChars) + "..." else title
            c.drawText(dispTitle, left + 30f * scale, yPos + 12f * scale, txtP)

            // Center Play Circle Button (হুবহু স্কেচের মতো Song 3-এর ডানপাশে)
            if (isCenter) {
                val btnR = 34f * scale
                val bx = rect.right - 56f * scale
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#4F46E5")
                c.drawCircle(bx, yPos, btnR, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.parseColor("#A5B4FC")
                c.drawCircle(bx, yPos, btnR, p)

                p.style = Paint.Style.FILL; p.color = Color.WHITE
                if (i == currentIndex && isPlayingCurrent) {
                    c.drawRect(bx - 10f, yPos - 12f, bx - 3f, yPos + 12f, p)
                    c.drawRect(bx + 3f, yPos - 12f, bx + 10f, yPos + 12f, p)
                } else {
                    val path = Path().apply { moveTo(bx - 8f, yPos - 13f); lineTo(bx + 14f, yPos); lineTo(bx - 8f, yPos + 13f); close() }
                    c.drawPath(path, p)
                }
            }
        }
    }
}
