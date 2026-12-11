package com.example.audio360

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.*
import android.net.Uri
import android.os.*
import android.text.TextUtils
import android.view.*
import android.widget.*
import java.io.*
import java.nio.*
import kotlin.math.sin

class MainActivity : Activity() {
    private lateinit var tvSt: TextView; private lateinit var tvSub: TextView; private lateinit var tvSong: TextView
    private lateinit var bConv: GlowBtn; private lateinit var bStop: GlowBtn; private lateinit var bDel: GlowBtn
    private lateinit var bDwn: MiniBtn; private lateinit var bRep: MiniBtn; private lateinit var bPlay: MiniBtn; private lateinit var bMute: MiniBtn
    private lateinit var sb: SeekBar; private lateinit var tvCur: TextView; private lateinit var tvTot: TextView
    private var mp: MediaPlayer? = null; private var fIn: File? = null; private var fOut: File? = null
    private var loaded = false; private var rep = true; private var mute = false; private var songTitle = "No song selected"
    @Volatile private var cancel = false
    private val hnd = Handler(Looper.getMainLooper())

    external fun convertTo360(inP: String, outP: String): Boolean
    external fun requestStop()

    private val tick = object : Runnable {
        override fun run() {
            mp?.let { if (it.isPlaying) { sb.progress = it.currentPosition; tvCur.text = fmt(it.currentPosition) } }
            hnd.postDelayed(this, 250)
        }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        cacheDir.listFiles()?.forEach { it.delete() }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 202)
        }

        val root = object : LinearLayout(this) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f }
            override fun onDraw(c: Canvas) { super.onDraw(c); for (r in 1..4) { bp.color = Color.argb(28 - r * 5, 56, 189, 248); c.drawCircle(width / 2f, height * 0.46f, r * 145f, bp) } }
        }.apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setBackgroundColor(Color.parseColor("#0B0E1A")); fitsSystemWindows=true;setWillNotDraw(false); setPadding(52, 48, 52, 36) }

        val logo = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val cx = width / 2f; val cy = height / 2f + 10f
                p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = Color.parseColor("#38BDF8"); c.drawArc(RectF(cx - 34f, cy - 34f, cx + 34f, cy + 34f), 180f, 180f, false, p)
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#818CF8"); c.drawRoundRect(RectF(cx - 42f, cy - 4f, cx - 28f, cy + 22f), 8f, 8f, p); c.drawRoundRect(RectF(cx + 28f, cy - 4f, cx + 42f, cy + 22f), 8f, 8f, p)
                p.strokeWidth = 4f; val ha = floatArrayOf(10f, 22f, 14f, 28f, 12f)
                for (i in ha.indices) { val o = 56f + i * 11f; p.color = if (i % 2 == 0) Color.parseColor("#38BDF8") else Color.parseColor("#F472B6"); c.drawLine(cx - o, cy - ha[i] / 2, cx - o, cy + ha[i] / 2, p); c.drawLine(cx + o, cy - ha[i] / 2, cx + o, cy + ha[i] / 2, p) }
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(320, 115) }

        val t1 = TextView(this).apply { text = "8D AUDIO CONVERTER"; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        val t2 = TextView(this).apply { text = "SPATIAL AUDIO PROCESSOR"; textSize = 11f; letterSpacing = 0.12f; setTextColor(Color.parseColor("#94A3B8")); gravity = Gravity.CENTER }

        // ওপরের ফাঁকা জায়গা (বাটনগুলোকে ঠিক মাঝখানে নামানোর জন্য)
        val topSpace = Space(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }

        bConv = GlowBtn(this, "Convert Audio", "#BE185D", "#F43F5E", 1)
        bStop = GlowBtn(this, "Stop Converting", "#1D4ED8", "#60A5FA", 2).apply { isEnabled = false; alpha = 0.42f }
        bDel = GlowBtn(this, "Delete Temp", "#991B1B", "#F87171", 3).apply { isEnabled = false; alpha = 0.42f }

        tvSt = TextView(this).apply { text = "●  Status: Idle"; textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E2E8F0")); gravity = Gravity.CENTER; setPadding(0, 14, 0, 2) }
        tvSub = TextView(this).apply { text = "Ready to process spatial 8D audio"; textSize = 11.5f; setTextColor(Color.parseColor("#64748B")); gravity = Gravity.CENTER }

        // নিচের ফাঁকা জায়গা (কন্ট্রোলারকে একদম ফোনের নিচে নামানোর জন্য)
        val botSpace = Space(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }

        val midRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(10, 0, 6, 18) }
        tvSong = TextView(this).apply {
            text = "No song selected"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.MARQUEE; marqueeRepeatLimit = -1; isSelected = true
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 16 }
        }
        bDwn = MiniBtn(this, 4, "#065F46", "#34D399", 108, 108).apply { isEnabled = false; alpha = 0.42f }
        midRow.addView(tvSong); midRow.addView(bDwn)

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(22, 20, 22, 20); background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 34f; setStroke(2, Color.parseColor("#334155")) } }
        bRep = MiniBtn(this, 1, "#1E293B", "#475569", 100, 96)
        bPlay = MiniBtn(this, 2, "#4F46E5", "#A5B4FC", 108, 96).apply { isEnabled = false; alpha = 0.42f }
        val sBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 14; rightMargin = 14 } }
        sb = SeekBar(this).apply { isEnabled = false }
        val tRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(14, 0, 14, 0) }
        tvCur = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 11f; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        tvTot = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 11f }
        tRow.addView(tvCur); tRow.addView(tvTot); sBox.addView(sb); sBox.addView(tRow)
        bMute = MiniBtn(this, 3, "#1E293B", "#475569", 100, 96)
        bar.addView(bRep); bar.addView(bPlay); bar.addView(sBox); bar.addView(bMute)

        root.addView(logo); root.addView(t1); root.addView(t2); root.addView(topSpace)
        root.addView(bConv); root.addView(bStop); root.addView(bDel); root.addView(tvSt); root.addView(tvSub)
        root.addView(botSpace); root.addView(midRow); root.addView(bar)
        setContentView(root)

        try { System.loadLibrary("audio360"); loaded = true } catch (e: Throwable) { tvSt.text = "●  Error"; tvSub.text = "${e.message}"; bConv.isEnabled = false }
        bConv.setOnClickListener { if (loaded) { clean(); startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*" }, "Select"), 101) } }
        bStop.setOnClickListener { cancel = true; requestStop(); tvSt.text = "●  Stopping..."; bStop.isEnabled = false; bStop.alpha = 0.42f }
        bDel.setOnClickListener { clean(); tvSt.text = "●  Status: Idle"; tvSub.text = "Temp deleted"; Toast.makeText(this, "Deleted!", Toast.LENGTH_SHORT).show() }
        bDwn.setOnClickListener { fOut?.let { file -> val ok = IslandHelper.saveToDownloads(this, file, songTitle); Toast.makeText(this, if (ok) "Saved to Downloads!" else "Save failed!", Toast.LENGTH_SHORT).show() } }
        bPlay.setOnClickListener { togglePlay() }
        bRep.setOnClickListener { rep = !rep;bRep.act = rep; bRep.invalidate(); Toast.makeText(this, if (rep) "Repeat: ON" else "One Time", Toast.LENGTH_SHORT).show() }
        bMute.setOnClickListener { mute = !mute; val v = if (mute) 0f else 1f; mp?.setVolume(v, v); bMute.act = mute; bMute.invalidate() }
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) { mp?.seekTo(p); tvCur.text = fmt(p); syncIsland() } }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }
        private fun startPlayback() {
        mp?.let {
            if (!it.isPlaying) {
                IslandHelper.requestFocus(this) { runOnUiThread { pausePlayback() } }
                it.start()
                bPlay.act = true
                bPlay.invalidate()
                hnd.post(tick)
                syncIsland()
            }
        }
    }

    private fun pausePlayback() {
        mp?.let {
            if (it.isPlaying) {
                it.pause()
            }
            bPlay.act = false
            bPlay.invalidate()
            hnd.removeCallbacks(tick)
            syncIsland()
        }
    }

    private fun togglePlay() {
        mp?.let { if (it.isPlaying) pausePlayback() else startPlayback() }
    }


    private fun syncIsland() {
        mp?.let {
            AudioService.onSeekAction={ pos ->
                runOnUiThread{
                    mp?.seekTo(pos.toInt())
                    sb.progress=pos.toInt()
                    tvcur.text=fmt(pos.toInt())
                    syncIsland()
                }
            }
            IslandHelper.updateOriginIsland(this, songTitle, it.isPlaying, it.duration.toLong(), it.currentPosition.toLong(),
                { runOnUiThread { togglePlay() } },
                { runOnUiThread { clean() } }
            )
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(q: Int, r: Int, d: Intent?) { super.onActivityResult(q, r, d); if (q == 101 && r == RESULT_OK) d?.data?.let { runConv(it) } }

    private fun runConv(u: Uri) {
        cancel = false; songTitle = IslandHelper.getSongName(this, u); tvSong.text = "   $songTitle (360° 8D)   "; tvSong.isSelected = true
        tvSt.text = "●  Status: Converting..."; tvSub.text = "Processing 360 spatial audio"
        bConv.isEnabled = false; bConv.alpha = 0.42f; bStop.isEnabled = true; bStop.alpha = 1f
        fIn = File(cacheDir, "in.wav"); fOut = File(cacheDir, "out.wav")
        Thread {
            val ok = !cancel && toWav(u, fIn!!) && !cancel && convertTo360(fIn!!.absolutePath, fOut!!.absolutePath)
            fIn?.delete()
            runOnUiThread {
                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
                if (ok && !cancel) {
                    tvSt.text = "●  Status: Ready"; tvSub.text = "Put on headphones & press Play"
                    mp?.release(); mp = MediaPlayer().apply {
                        setDataSource(fOut!!.absolutePath); prepare(); isLooping = false; val v = if (mute) 0f else 1f; setVolume(v, v)
                                                setOnCompletionListener {
                            if (rep) {
                                seekTo(0)
                                sb.progress = 0
                                tvCur.text = "00:00"
                                start()
                                syncIsland()
                            } else {
                                hnd.removeCallbacks(tick)
                                bPlay.act = false; bPlay.invalidate()
                                sb.progress = 0; tvCur.text = "00:00"
                                syncIsland()
                            }
                        }

                    sb.max = mp!!.duration; sb.isEnabled = true; tvTot.text = fmt(mp!!.duration); tvCur.text = "00:00"
                    bPlay.act = false; bPlay.isEnabled = true; bPlay.alpha = 1f; bPlay.invalidate()
                    bDel.isEnabled = true; bDel.alpha = 1f; bDwn.isEnabled = true; bDwn.alpha = 1f
                } else { clean(); tvSt.text = "●  Status: Idle"; tvSub.text = if (cancel) "Stopped by user" else "Failed" }
            }
        }.start()
    }

    private fun toWav(u: Uri, out: File): Boolean {
        return try {
            val ex = MediaExtractor().apply { setDataSource(this@MainActivity, u, null) }
            var idx = -1; var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) { val f = ex.getTrackFormat(i); if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; fmt = f; break } }
            ex.selectTrack(idx); var rt = fmt!!.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val cd = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!).apply { configure(fmt, null, null, 0); start() }
            val pcm = ByteArrayOutputStream(); val inf = MediaCodec.BufferInfo(); var eos = false
            while (!cancel) {
                if (!eos) { val i = cd.dequeueInputBuffer(10000); if (i >= 0) { val sz = ex.readSampleData(cd.getInputBuffer(i)!!, 0); if (sz < 0) { cd.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); eos = true } else { cd.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() } } }
                val o = cd.dequeueOutputBuffer(inf, 10000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { rt = cd.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = cd.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
                else if (o >= 0) {
                    val b = cd.getOutputBuffer(o)!!; val ck = ByteArray(inf.size); b.get(ck); b.clear()
                    if (ch == 1) { val m = ShortArray(ck.size / 2); ByteBuffer.wrap(ck).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m); val s = ByteBuffer.allocate(m.size * 4).order(ByteOrder.LITTLE_ENDIAN); for (x in m) { s.putShort(x); s.putShort(x) }; pcm.write(s.array()) } else pcm.write(ck)
                    cd.releaseOutputBuffer(o, false); if ((inf.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            cd.stop(); cd.release(); ex.release(); if (cancel) return false
            val dt = pcm.toByteArray()
            val hd = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(dt.size + 36); put("WAVEfmt ".toByteArray()); putInt(16)
                putShort(1); putShort(2); putInt(rt); putInt(rt * 4); putShort(4); putShort(16)
                put("data".toByteArray()); putInt(dt.size)
            }
            FileOutputStream(out).use { it.write(hd.array()); it.write(dt) }; true
        } catch (e: Exception) { false }
    }

    private fun fmt(ms: Int): String = String.format("%02d:%02d", (ms / 1000) / 60, (ms / 1000) % 60)

    private fun clean() {
        hnd.removeCallbacks(tick); IslandHelper.clearIsland(this)
        mp?.stop(); mp?.release(); mp = null
        fIn?.delete(); fOut?.delete(); fIn = null; fOut = null
        sb.progress = 0; sb.isEnabled = false; tvCur.text = "00:00"; tvTot.text = "00:00"; tvSong.text = "No song selected"
        bPlay.act = false; bPlay.isEnabled = false; bPlay.alpha = 0.42f; bPlay.invalidate()
        bDel.isEnabled = false; bDel.alpha = 0.42f; bDwn.isEnabled = false; bDwn.alpha = 0.42f
    }

    override fun onDestroy() { super.onDestroy(); clean(); cacheDir.listFiles()?.forEach { it.delete() } }

    class GlowBtn(c: Context, val lbl: String, fHex: String, sHex: String, val ic: Int) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 44f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        var rb = -1f
        init { layoutParams = LinearLayout.LayoutParams(-1, 148).apply { bottomMargin = 26 }; isClickable = true }
        override fun performClick(): Boolean { if (isEnabled) ValueAnimator.ofFloat(0f, 1f).apply { duration = 111L; addUpdateListener { rb = it.animatedValue as Float; invalidate() }; start() }; return super.performClick() }
        override fun onDraw(cv: Canvas) {
            val r = RectF(4f, 4f, width - 4f, height - 4f); p.shader = null; p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, 32f, 32f, p)
            p.color = Color.argb(42, 255, 255, 255); cv.drawRoundRect(RectF(6f, 6f, width - 6f, height * 0.48f), 28f, 28f, p)
            p.color = Color.argb(65, 255, 255, 255); p.strokeWidth = 4f
            for (x in (width * 0.58f).toInt() until (width - 38) step 11) { val h = (14f + 28f * sin(x * 0.08)).toFloat(); cv.drawLine(x.toFloat(), height / 2f - h, x.toFloat(), height / 2f + h, p) }
            if (rb in 0.01f..0.99f) { val sx = width * rb; p.shader = LinearGradient(sx - 180f, 0f, sx + 180f, height.toFloat(), intArrayOf(Color.TRANSPARENT, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.GREEN, Color.TRANSPARENT), null, Shader.TileMode.CLAMP); p.alpha = 190; cv.drawRoundRect(r, 32f, 32f, p); p.shader = null; p.alpha = 255 }
            p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = sc; cv.drawRoundRect(r, 32f, 32f, p)
            val ix = 85f; val iy = height / 2f; p.color = Color.WHITE; p.strokeWidth = 5f
            if (ic == 1) { cv.drawArc(RectF(ix - 24f, iy - 24f, ix + 24f, iy + 24f), 200f, 140f, false, p); cv.drawArc(RectF(ix - 24f, iy - 24f, ix + 24f, iy + 24f), 20f, 140f, false, p); cv.drawLine(ix - 10f, iy, ix - 4f, iy - 12f, p); cv.drawLine(ix - 4f, iy - 12f, ix + 4f, iy + 12f, p); cv.drawLine(ix + 4f, iy + 12f, ix + 10f, iy, p) }
            else if (ic == 2) { cv.drawCircle(ix, iy, 22f, p); p.style = Paint.Style.FILL; cv.drawRoundRect(RectF(ix - 9f, iy - 9f, ix + 9f, iy + 9f), 3f, 3f, p) }
            else { cv.drawLine(ix - 18f, iy - 14f, ix + 18f, iy - 14f, p); cv.drawRect(RectF(ix - 13f, iy - 14f, ix + 13f, iy + 18f), p); cv.drawLine(ix - 5f, iy - 6f, ix - 5f, iy + 10f, p); cv.drawLine(ix + 5f, iy - 6f, ix + 5f, iy + 10f, p) }
            cv.drawText(lbl, 145f, iy + 15f, tp)
        }
    }

    class MiniBtn(c: Context, val tp: Int, fHex: String, sHex: String, w: Int, h: Int) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var rb = -1f; var act = (tp == 1)
        init { layoutParams = LinearLayout.LayoutParams(w, h).apply { rightMargin = if (tp == 4) 0 else 10 }; isClickable = true }
        override fun performClick(): Boolean { if (isEnabled) ValueAnimator.ofFloat(0f, 1f).apply { duration = 111L; addUpdateListener { rb = it.animatedValue as Float; invalidate() }; start() }; return super.performClick() }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f); val rd = if (tp == 2 || tp == 4) height / 2f else 24f
            p.shader = null; p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, rd, rd, p)
            if (rb in 0.01f..0.99f) { val sx = width * rb; p.shader = LinearGradient(sx - 60f, 0f, sx + 60f, height.toFloat(), intArrayOf(Color.TRANSPARENT, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.TRANSPARENT), null, Shader.TileMode.CLAMP); cv.drawRoundRect(r, rd, rd, p); p.shader = null }
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = sc; cv.drawRoundRect(r, rd, rd, p)
            val cx = width / 2f; val cy = height / 2f; p.color = Color.WHITE; p.strokeWidth = 4.5f
            if (tp == 1) { cv.drawArc(RectF(cx - 16f, cy - 12f, cx + 16f, cy + 12f), 190f, 150f, false, p); cv.drawArc(RectF(cx - 16f, cy - 12f, cx + 16f, cy + 12f), 10f, 150f, false, p); if (act) { p.style = Paint.Style.FILL; p.textSize = 20f; cv.drawText("1", cx - 6f, cy + 7f, p) } }
            else if (tp == 2) { p.style = Paint.Style.FILL; if (act) { cv.drawRect(cx - 12f, cy - 14f, cx - 4f, cy + 14f, p); cv.drawRect(cx + 4f, cy - 14f, cx + 12f, cy + 14f, p) } else cv.drawPath(Path().apply { moveTo(cx - 10f, cy - 15f); lineTo(cx + 15f, cy); lineTo(cx - 10f, cy + 15f); close() }, p) }
            else if (tp == 4) { cv.drawLine(cx, cy - 16f, cx, cy + 10f, p); cv.drawLine(cx - 11f, cy, cx, cy + 11f, p); cv.drawLine(cx + 11f, cy, cx, cy + 11f, p); cv.drawLine(cx - 14f, cy + 17f, cx + 14f, cy + 17f, p) }
            else { p.style = Paint.Style.FILL; cv.drawPath(Path().apply { moveTo(cx - 16f, cy - 7f); lineTo(cx - 8f, cy - 7f); lineTo(cx + 2f, cy - 15f); lineTo(cx + 2f, cy + 15f); lineTo(cx - 8f, cy + 7f); lineTo(cx - 16f, cy + 7f); close() }, p); p.style = Paint.Style.STROKE; if (act) { p.color = Color.parseColor("#F87171"); cv.drawLine(cx + 8f, cy - 8f, cx + 20f, cy + 8f, p); cv.drawLine(cx + 20f, cy - 8f, cx + 8f, cy + 8f, p) } else cv.drawArc(RectF(cx + 2f, cy - 10f, cx + 14f, cy + 10f), -50f, 100f, false, p) }
        }
    }
}
