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
    private lateinit var tvSt: TextView; private lateinit var tvSong: TextView
    private lateinit var bConv: SideGlowBtn; private lateinit var bStop: SideGlowBtn
    private lateinit var wheelView: WheelPlaylistView
    private lateinit var bPrev: MiniBtn; private lateinit var bPlay: MiniBtn; private lateinit var bNext: MiniBtn
    private lateinit var bRep: MiniBtn; private lateinit var bList: MiniBtn
    private lateinit var sb: SeekBar; private lateinit var tvCur: TextView; private lateinit var tvTot: TextView

    private var mp: MediaPlayer? = null
    private var playlist: List<File> = emptyList()
    private var curIdx = 0
    private var loaded = false; private var rep = true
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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0E1A"))
            fitsSystemWindows = true
            setPadding(36, 28, 36, 24)
        }

        // Top Bar: App Name + 3 Dots Menu
        val topBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(10, 0, 6, 18) }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val t1 = TextView(this).apply { text = "8D AUDIO CONVERTER"; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) }
        tvSt = TextView(this).apply { text = "● Status: Ready"; textSize = 11.5f; setTextColor(Color.parseColor("#38BDF8")) }
        titleBox.addView(t1); titleBox.addView(tvSt)

        val btnDots = TextView(this).apply {
            text = "⋮"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(24, 6, 24, 6)
            setOnClickListener {
                PlaylistSheetHelper.showSettingsDialog(this@MainActivity, { openMiniSheet() }, { refreshPlaylist() })
            }
        }
        topBar.addView(titleBox); topBar.addView(btnDots)

        // Side-by-Side Convert & Stop Buttons (স্কেচের মতো পাশাপাশি!)
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 14) }
        bConv = SideGlowBtn(this, "Convert Audio", "#BE185D", "#F43F5E", true).apply {
            layoutParams = LinearLayout.LayoutParams(0, 136, 1f).apply { rightMargin = 14 }
        }
        bStop = SideGlowBtn(this, "Stop Convert", "#1D4ED8", "#60A5FA", false).apply {
            layoutParams = LinearLayout.LayoutParams(0, 136, 1f).apply { leftMargin = 14 }
            isEnabled = false; alpha = 0.42f
        }
        btnRow.addView(bConv); btnRow.addView(bStop)

        // Middle 3D Rolling Wheel Playlist (ওপরের বাটনের নিচ দিয়ে স্মুথলি ফেড হবে)
        wheelView = WheelPlaylistView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            onPlaySongAt = { idx -> playAtIndex(idx) }
        }

        // Bottom Controller Bar (স্কেচের মতো চলমান গানের নাম + Previous + Circle Play + Next + SeekBar + Playlist Icon)
        tvSong = TextView(this).apply {
            text = "Select a song from playlist"; textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.MARQUEE; marqueeRepeatLimit = -1; isSelected = true; gravity = Gravity.CENTER
            setPadding(12, 10, 12, 10)
        }

        val ctrlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(18, 16, 18, 16)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 30f; setStroke(2, Color.parseColor("#334155")) }
        }

        val seekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tvCur = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 10.5f }
        sb = SeekBar(this).apply { isEnabled = false; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        tvTot = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 10.5f }
        seekRow.addView(tvCur); seekRow.addView(sb); seekRow.addView(tvTot)

        val btnBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 10, 0, 0) }
        bRep = MiniBtn(this, 1, "#1E293B", "#475569", 88, 84)
        bPrev = MiniBtn(this, 5, "#1E293B", "#475569", 92, 84)
        bPlay = MiniBtn(this, 2, "#4F46E5", "#A5B4FC", 104, 104)
        bNext = MiniBtn(this, 6, "#1E293B", "#475569", 92, 84)
        bList = MiniBtn(this, 7, "#1E293B", "#38BDF8", 88, 84)
        btnBar.addView(bRep); btnBar.addView(bPrev); btnBar.addView(bPlay); btnBar.addView(bNext); btnBar.addView(bList)

        ctrlCard.addView(seekRow); ctrlCard.addView(btnBar)

        root.addView(topBar); root.addView(btnRow); root.addView(wheelView); root.addView(tvSong); root.addView(ctrlCard)
        setContentView(root)

        try { System.loadLibrary("audio360"); loaded = true } catch (e: Throwable) { tvSt.text = "● Engine Error"; bConv.isEnabled = false }

        bConv.setOnClickListener {
            if (loaded) {
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }
                startActivityForResult(Intent.createChooser(intent, "Select Audio(s)"), 101)
            }
        }
        bStop.setOnClickListener { cancel = true; requestStop(); tvSt.text = "● Stopping..."; bStop.isEnabled = false; bStop.alpha = 0.42f }
        bPlay.setOnClickListener { togglePlay() }
        bPrev.setOnClickListener { if (playlist.isNotEmpty()) playAtIndex(if (curIdx - 1 < 0) playlist.size - 1 else curIdx - 1) }
        bNext.setOnClickListener { if (playlist.isNotEmpty()) playAtIndex((curIdx + 1) % playlist.size) }
        bRep.setOnClickListener { rep = !rep; bRep.act = rep; bRep.invalidate(); Toast.makeText(this, if (rep) "Loop Playlist: ON" else "Play Once", Toast.LENGTH_SHORT).show() }
        bList.setOnClickListener { openMiniSheet() }

        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) { mp?.seekTo(p); tvCur.text = fmt(p); syncIsland() } }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        refreshPlaylist()
    }
    private fun openMiniSheet() {
        PlaylistSheetHelper.showMiniPlaylistDialog(this, { idx -> playAtIndex(idx) }, { refreshPlaylist() })
    }

    private fun refreshPlaylist() {
        playlist = PlaylistManager.getAllSongs(this)
        wheelView.songs = playlist
        if (playlist.isEmpty()) {
            stopAndClearPlayer()
            tvSt.text = "● Ready (${PlaylistManager.getStorageUsedText(this)})"
        } else {
            tvSt.text = "● ${PlaylistManager.getStorageUsedText(this)}"
            if (mp == null) prepareSongAt(0, autoStart = false)
        }
    }

    private fun playAtIndex(idx: Int) {
        if (idx in playlist.indices) prepareSongAt(idx, autoStart = true)
    }

    private fun prepareSongAt(idx: Int, autoStart: Boolean) {
        curIdx = idx
        val file = playlist[idx]
        wheelView.focusIndex(idx)
        tvSong.text = "   ${file.nameWithoutExtension} (360° 8D)   "
        tvSong.isSelected = true

        hnd.removeCallbacks(tick)
        mp?.stop(); mp?.release()
        mp = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            prepare()
            isLooping = false
            setOnCompletionListener {
                if (playlist.size > 1) {
                    val next = (curIdx + 1) % playlist.size
                    if (next == 0 && !rep) pausePlayback() else playAtIndex(next)
                } else if (rep) {
                    seekTo(0); sb.progress = 0; tvCur.text = "00:00"; start(); syncIsland()
                } else {
                    pausePlayback()
                }
            }
        }
        sb.max = mp!!.duration; sb.isEnabled = true; sb.progress = 0
        tvTot.text = fmt(mp!!.duration); tvCur.text = "00:00"
        if (autoStart) startPlayback() else pausePlayback()
    }

    private fun startPlayback() {
        mp?.let {
            if (!it.isPlaying) {
                IslandHelper.requestFocus(this) { runOnUiThread { pausePlayback() } }
                it.start()
            }
            bPlay.act = true; bPlay.invalidate()
            wheelView.currentIndex = curIdx; wheelView.isPlayingCurrent = true; wheelView.invalidate()
            hnd.post(tick); syncIsland()
        }
    }

    private fun pausePlayback() {
        mp?.let { if (it.isPlaying) it.pause() }
        bPlay.act = false; bPlay.invalidate()
        wheelView.isPlayingCurrent = false; wheelView.invalidate()
        hnd.removeCallbacks(tick); syncIsland()
    }

    private fun togglePlay() {
        mp?.let { if (it.isPlaying) pausePlayback() else startPlayback() }
    }

    private fun syncIsland() {
        val title = if (curIdx in playlist.indices) playlist[curIdx].nameWithoutExtension else "360° 8D"
        mp?.let {
            AudioService.onSeekAction = { pos -> runOnUiThread { mp?.seekTo(pos.toInt()); sb.progress = pos.toInt(); tvCur.text = fmt(pos.toInt()); syncIsland() } }
            IslandHelper.updateOriginIsland(this, title, it.isPlaying, it.duration.toLong(), it.currentPosition.toLong(),
                { runOnUiThread { togglePlay() } }, { runOnUiThread { pausePlayback() } }
            )
        }
    }

    private fun stopAndClearPlayer() {
        hnd.removeCallbacks(tick); IslandHelper.clearIsland(this)
        mp?.stop(); mp?.release(); mp = null
        sb.progress = 0; sb.isEnabled = false; tvCur.text = "00:00"; tvTot.text = "00:00"; tvSong.text = "Select a song from playlist"
        bPlay.act = false; bPlay.invalidate(); wheelView.isPlayingCurrent = false; wheelView.invalidate()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        super.onActivityResult(q, r, d)
        if (q == 101 && r == RESULT_OK && d != null) {
            val uris = mutableListOf<Uri>()
            d.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
            if (uris.isEmpty()) d.data?.let { uris.add(it) }
            if (uris.isNotEmpty()) convertBatch(uris)
        }
    }

    private fun convertBatch(uris: List<Uri>) {
        cancel = false
        bConv.isEnabled = false; bConv.alpha = 0.42f; bStop.isEnabled = true; bStop.alpha = 1f
        Thread {
            var added = 0
            for (i in uris.indices) {
                if (cancel) break
                val u = uris[i]
                val name = IslandHelper.getSongName(this, u)
                runOnUiThread { tvSt.text = "● Converting (${i + 1}/${uris.size}): $name" }
                val fIn = File(cacheDir, "in.wav"); val fOut = File(cacheDir, "out.wav")
                val ok = !cancel && toWav(u, fIn) && !cancel && convertTo360(fIn.absolutePath, fOut.absolutePath)
                fIn.delete()
                if (ok && !cancel) {
                    PlaylistManager.addSongToPlaylist(this, fOut, name)
                    added++
                } else fOut.delete()
            }
            runOnUiThread {
                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
                refreshPlaylist()
                if (added > 0) {
                    playAtIndex(playlist.size - 1)
                    Toast.makeText(this, "$added song(s) added to 8D Playlist!", Toast.LENGTH_SHORT).show()
                } else if (cancel) tvSt.text = "● Conversion stopped"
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
    override fun onDestroy() { super.onDestroy(); stopAndClearPlayer(); cacheDir.listFiles()?.forEach { it.delete() } }

    class SideGlowBtn(c: Context, val lbl: String, fHex: String, sHex: String, val isConv: Boolean) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 36f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        var rb = -1f
        init { isClickable = true }
        override fun performClick(): Boolean { if (isEnabled) ValueAnimator.ofFloat(0f, 1f).apply { duration = 111L; addUpdateListener { rb = it.animatedValue as Float; invalidate() }; start() }; return super.performClick() }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f); p.shader = null; p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, 28f, 28f, p)
            p.color = Color.argb(40, 255, 255, 255); cv.drawRoundRect(RectF(5f, 5f, width - 5f, height * 0.48f), 24f, 24f, p)
            p.color = Color.argb(55, 255, 255, 255); p.strokeWidth = 3f
            for (x in 24 until (width - 24) step 12) { val h = (10f + 18f * sin(x * 0.1)).toFloat(); cv.drawLine(x.toFloat(), height / 2f - h, x.toFloat(), height / 2f + h, p) }
            if (rb in 0.01f..0.99f) { val sx = width * rb; p.shader = LinearGradient(sx - 120f, 0f, sx + 120f, height.toFloat(), intArrayOf(Color.TRANSPARENT, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.GREEN, Color.TRANSPARENT), null, Shader.TileMode.CLAMP); p.alpha = 190; cv.drawRoundRect(r, 28f, 28f, p); p.shader = null; p.alpha = 255 }
            p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f; p.color = sc; cv.drawRoundRect(r, 28f, 28f, p)
            cv.drawText(lbl, width / 2f, height / 2f + 12f, tp)
        }
    }

    class MiniBtn(c: Context, val tp: Int, fHex: String, sHex: String, w: Int, h: Int) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var rb = -1f; var act = (tp == 1)
        init { layoutParams = LinearLayout.LayoutParams(w, h).apply { rightMargin = if (tp == 7) 0 else 10 }; isClickable = true }
        override fun performClick(): Boolean { if (isEnabled) ValueAnimator.ofFloat(0f, 1f).apply { duration = 111L; addUpdateListener { rb = it.animatedValue as Float; invalidate() }; start() }; return super.performClick() }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f); val rd = if (tp == 2) height / 2f else 22f
            p.shader = null; p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, rd, rd, p)
            if (rb in 0.01f..0.99f) { val sx = width * rb; p.shader = LinearGradient(sx - 60f, 0f, sx + 60f, height.toFloat(), intArrayOf(Color.TRANSPARENT, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.TRANSPARENT), null, Shader.TileMode.CLAMP); cv.drawRoundRect(r, rd, rd, p); p.shader = null }
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = sc; cv.drawRoundRect(r, rd, rd, p)
            val cx = width / 2f; val cy = height / 2f; p.color = Color.WHITE; p.strokeWidth = 4f
            when (tp) {
                1 -> { cv.drawArc(RectF(cx - 14f, cy - 10f, cx + 14f, cy + 10f), 190f, 150f, false, p); cv.drawArc(RectF(cx - 14f, cy - 10f, cx + 14f, cy + 10f), 10f, 150f, false, p); if (act) { p.style = Paint.Style.FILL; p.textSize = 18f; cv.drawText("1", cx - 5f, cy + 6f, p) } }
                2 -> { p.style = Paint.Style.FILL; if (act) { cv.drawRect(cx - 12f, cy - 14f, cx - 4f, cy + 14f, p); cv.drawRect(cx + 4f, cy - 14f, cx + 12f, cy + 14f, p) } else cv.drawPath(Path().apply { moveTo(cx - 9f, cy - 15f); lineTo(cx + 15f, cy); lineTo(cx - 9f, cy + 15f); close() }, p) }
                5 -> { p.style = Paint.Style.FILL; cv.drawRect(cx - 14f, cy - 11f, cx - 10f, cy + 11f, p); cv.drawPath(Path().apply { moveTo(cx + 12f, cy - 11f); lineTo(cx - 6f, cy); lineTo(cx + 12f, cy + 11f); close() }, p) }
                6 -> { p.style = Paint.Style.FILL; cv.drawRect(cx + 10f, cy - 11f, cx + 14f, cy + 11f, p); cv.drawPath(Path().apply { moveTo(cx - 12f, cy - 11f); lineTo(cx + 6f, cy); lineTo(cx - 12f, cy + 11f); close() }, p) }
                7 -> { cv.drawLine(cx - 14f, cy - 9f, cx + 14f, cy - 9f, p); cv.drawLine(cx - 14f, cy, cx + 14f, cy, p); cv.drawLine(cx - 14f, cy + 9f, cx + 6f, cy + 9f, p) }
            }
        }
    }
}
