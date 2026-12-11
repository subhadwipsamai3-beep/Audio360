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

    private lateinit var drawerOverlay: FrameLayout
    private lateinit var drawerPanel: LinearLayout
    private lateinit var tvDrawerStorage: TextView

    private var mp: MediaPlayer? = null
    private var playlist: List<File> = emptyList()
    private var curIdx = 0
    private var loaded = false; private var rep = true
    @Volatile private var cancel = false
    private val hnd = Handler(Looper.getMainLooper())

    external fun processPcmInRam(pcmArray: ByteArray):Boolean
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

        val frameRoot = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0B0E1A")); fitsSystemWindows = true }
        val mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 22, 28, 38) }

                val topBar = RelativeLayout(this).apply {
            setPadding(10, 10, 10, 20)
        }
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = RelativeLayout.LayoutParams(-2, -2).apply {
                addRule(RelativeLayout.CENTER_IN_PARENT)
            }
        }
        val t1 = TextView(this).apply {
            text = "8D AUDIO CONVERTER"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        tvSt = TextView(this).apply {
            text = "● Status: Ready"
            textSize = 12.5f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 0)
        }
        titleBox.addView(t1); titleBox.addView(tvSt)

        val btnDots = TextView(this).apply {
            text = "⋮"; textSize = 30f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(24, 6, 20, 6)
            layoutParams = RelativeLayout.LayoutParams(-2, -2).apply {
                addRule(RelativeLayout.ALIGN_PARENT_END)
                addRule(RelativeLayout.CENTER_VERTICAL)
            }
            setOnClickListener { openRightDrawer() }
        }
        topBar.addView(titleBox); topBar.addView(btnDots)

        // আরও লম্বা ও চওড়া Convert ও Stop বাটন (height = 310)
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 6, 0, 16) }
        bConv = SideGlowBtn(this, "Convert Audio", "#BE185D", "#F43F5E").apply {
            layoutParams = LinearLayout.LayoutParams(0, 310, 1f).apply { rightMargin = 10 }
        }
        bStop = SideGlowBtn(this, "Stop Convert", "#1D4ED8", "#60A5FA").apply {
            layoutParams = LinearLayout.LayoutParams(0, 310, 1f).apply { leftMargin = 10 }
            isEnabled = false; alpha = 0.42f
        }
        btnRow.addView(bConv); btnRow.addView(bStop)


        wheelView = WheelPlaylistView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            onPlaySongAt = { idx -> if (idx == curIdx && mp?.isPlaying == true) pausePlayback() else playAtIndex(idx) }
        }

        tvSong = TextView(this).apply {
            text = "Select a song from playlist"; textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.MARQUEE; marqueeRepeatLimit = -1; isSelected = true; gravity = Gravity.CENTER
            setPadding(12, 10, 12, 14)
        }

        val ctrlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(22, 24, 22, 24)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 34f; setStroke(2, Color.parseColor("#334155")) }
        }

        val seekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tvCur = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 11.5f }
        sb = SeekBar(this).apply { isEnabled = false; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        tvTot = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 11.5f }
        seekRow.addView(tvCur); seekRow.addView(sb); seekRow.addView(tvTot)

        val btnBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 16, 0, 0) }
        bRep = MiniBtn(this, 1, "#1E293B", "#475569", 98, 94)
        bPrev = MiniBtn(this, 5, "#1E293B", "#475569", 102, 94)
        bPlay = MiniBtn(this, 2, "#4F46E5", "#A5B4FC", 118, 118)
        bNext = MiniBtn(this, 6, "#1E293B", "#475569", 102, 94)
        bList = MiniBtn(this, 7, "#1E293B", "#38BDF8", 98, 94)
        btnBar.addView(bRep); btnBar.addView(bPrev); btnBar.addView(bPlay); btnBar.addView(bNext); btnBar.addView(bList)

        ctrlCard.addView(seekRow); ctrlCard.addView(btnBar)
        mainCol.addView(topBar); mainCol.addView(btnRow); mainCol.addView(wheelView); mainCol.addView(tvSong); mainCol.addView(ctrlCard)

        drawerOverlay = FrameLayout(this).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)); visibility = View.GONE; setOnClickListener { closeRightDrawer() } }
        drawerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#14192D")); setPadding(44, 60, 44, 44); isClickable = true
            layoutParams = FrameLayout.LayoutParams(620, -1, Gravity.END)
        }
        val dTitle = TextView(this).apply { text = "Settings & Storage"; textSize = 19f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) }
        tvDrawerStorage = TextView(this).apply { text = "Storage: 0 Songs"; textSize = 13.5f; setTextColor(Color.parseColor("#38BDF8")); setPadding(0, 14, 0, 40) }
        val dBtnOpen = Button(this).apply {
            text = "Open Playlist"; setTextColor(Color.WHITE); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 24f }
            setOnClickListener { closeRightDrawer(); PlaylistSheetHelper.showPlaylistSheet(this@MainActivity, true, { idx -> playAtIndex(idx) }, { refreshPlaylist() }) }
        }
        val dBtnDel = Button(this).apply {
            text = "Delete Whole Playlist"; setTextColor(Color.WHITE); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#991B1B")); cornerRadius = 24f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
            setOnClickListener { closeRightDrawer(); PlaylistSheetHelper.confirmDeleteWholePlaylist(this@MainActivity) { refreshPlaylist() } }
        }
        drawerPanel.addView(dTitle); drawerPanel.addView(tvDrawerStorage); drawerPanel.addView(dBtnOpen); drawerPanel.addView(dBtnDel)
        drawerOverlay.addView(drawerPanel)

        frameRoot.addView(mainCol); frameRoot.addView(drawerOverlay)
        setContentView(frameRoot)

        try { System.loadLibrary("audio360"); loaded = true } catch (e: Throwable) { tvSt.text = "● Engine Error"; bConv.isEnabled = false }

        bConv.setOnClickListener {
            if (loaded) {
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }
                startActivityForResult(Intent.createChooser(intent, "Select Audio(s)"), 101)
            }
        }
        bStop.setOnClickListener { cancel = true; requestStop(); tvSt.text = "● Stopping..."; bStop.isEnabled = false; bStop.alpha = 0.42f }
        bPlay.setOnClickListener { togglePlay() }
        bPrev.setOnClickListener { playPrevSong() }
        bNext.setOnClickListener { playNextSong() }
        bRep.setOnClickListener { rep = !rep; bRep.act = rep; bRep.invalidate(); Toast.makeText(this, if (rep) "Loop Playlist: ON" else "Play Once", Toast.LENGTH_SHORT).show() }
        bList.setOnClickListener { PlaylistSheetHelper.showPlaylistSheet(this, false, { idx -> playAtIndex(idx) }, { refreshPlaylist() }) }

        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) { mp?.seekTo(p); tvCur.text = fmt(p); syncIsland() } }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        refreshPlaylist()
    }

    private fun openRightDrawer() {
        tvDrawerStorage.text = "Storage Used: ${PlaylistManager.getStorageUsedText(this)}"
        drawerOverlay.visibility = View.VISIBLE; drawerPanel.translationX = 620f
        drawerPanel.animate().translationX(0f).setDuration(220).start()
    }

    private fun closeRightDrawer() {
        drawerPanel.animate().translationX(620f).setDuration(180).withEndAction { drawerOverlay.visibility = View.GONE }.start()
    }
    private fun playPrevSong() {
        if (playlist.isNotEmpty()) playAtIndex(if (curIdx - 1 < 0) playlist.size - 1 else curIdx - 1)
    }

    private fun playNextSong() {
        if (playlist.isNotEmpty()) playAtIndex((curIdx + 1) % playlist.size)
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
        if (idx !in playlist.indices) return
        curIdx = idx
        val file = playlist[idx]
        wheelView.playingIndex = idx
        wheelView.focusIndex(idx)
        tvSong.text = "   ${file.nameWithoutExtension} (360° 8D)   "
        tvSong.isSelected = true

        hnd.removeCallbacks(tick)
        val oldMp = mp
        mp = null
        try { oldMp?.stop() } catch (_: Exception) {}
        try { oldMp?.release() } catch (_: Exception) {}

        try {
            val newMp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                isLooping = false
                setOnCompletionListener {
                    if (playlist.size > 1) {
                        val next = (curIdx + 1) % playlist.size
                        if (next == 0 && !rep) pausePlayback() else playAtIndex(next)
                    } else if (rep) {
                        try { seekTo(0); sb.progress = 0; tvCur.text = "00:00"; start(); syncIsland() } catch (_: Exception) {}
                    } else {
                        pausePlayback()
                    }
                }
            }
            mp = newMp
            sb.max = newMp.duration; sb.isEnabled = true; sb.progress = 0
            tvTot.text = fmt(newMp.duration); tvCur.text = "00:00"
            if (autoStart) startPlayback() else pausePlayback()
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot play this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startPlayback() {
        try {
            mp?.let {
                if (!it.isPlaying) {
                    IslandHelper.requestFocus(this) { runOnUiThread { pausePlayback() } }
                    it.start()
                }
                bPlay.act = true; bPlay.invalidate()
                wheelView.playingIndex = curIdx; wheelView.isPlayingCurrent = true; wheelView.invalidate()
                hnd.post(tick); syncIsland()
            }
        } catch (_: Exception) {}
    }

    private fun pausePlayback() {
        try {
            mp?.let { if (it.isPlaying) it.pause() }
            bPlay.act = false; bPlay.invalidate()
            wheelView.isPlayingCurrent = false; wheelView.invalidate()
            hnd.removeCallbacks(tick); syncIsland()
        } catch (_: Exception) {}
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
            AudioService.onToggleAction = { runOnUiThread { togglePlay() } }
            AudioService.onNextAction = { runOnUiThread { playNextSong() } }
            AudioService.onPrevAction = { runOnUiThread { playPrevSong() } }
            AudioService.onStopAction = { runOnUiThread { pausePlayback() } }
            AudioService.onSeekAction = { pos -> runOnUiThread { mp?.seekTo(pos.toInt()); sb.progress = pos.toInt(); tvCur.text = fmt(pos.toInt()); syncIsland() } }
            AudioService.startOrUpdate(this, title, it.isPlaying, it.duration.toLong(), it.currentPosition.toLong())
        }
    }

    private fun stopAndClearPlayer() {
        hnd.removeCallbacks(tick); IslandHelper.clearIsland(this)
        mp?.stop(); mp?.release(); mp = null
        sb.progress = 0; sb.isEnabled = false; tvCur.text = "00:00"; tvTot.text = "00:00"; tvSong.text = "Select a song from playlist"
        bPlay.act = false; bPlay.invalidate(); wheelView.playingIndex = -1; wheelView.isPlayingCurrent = false; wheelView.invalidate()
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
        val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
        val doneCount = java.util.concurrent.atomic.AtomicInteger(0)
        val firstPlayed = java.util.concurrent.atomic.AtomicBoolean(false)

        for (i in uris.indices) {
            pool.execute {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                if (cancel) return@execute
                val u = uris[i]
                val name = IslandHelper.getSongName(this, u)
                runOnUiThread { tvSt.text = "● Fast 8D (${doneCount.get() + 1}/${uris.size}): $name" }

                val decoded = decodeToPcmRam(u)
                if (decoded != null && !cancel && processPcmInRam(decoded.first) && !cancel) {
                    val safeName = name.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().ifEmpty { "Spatial_8D" }
                    var dest = File(PlaylistManager.getPlaylistDir(this), "${safeName}.m4a")
                    var c = 1
                    synchronized(this) { while (dest.exists()) { dest = File(PlaylistManager.getPlaylistDir(this), "${safeName}_$c.m4a"); c++ } }

                    if (AudioCompressor.pcmToM4a(decoded.first, decoded.second, dest) { cancel }) {
                        val finished = doneCount.incrementAndGet()
                        runOnUiThread {
                            refreshPlaylist()
                            if (firstPlayed.compareAndSet(false, true)) playAtIndex(playlist.size - 1)
                            if (finished == uris.size) {
                                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
                                Toast.makeText(this, "$finished song(s) ready!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else dest.delete()
                }
                if (cancel || doneCount.get() == uris.size) {
                    runOnUiThread {
                        bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
                        if (cancel) tvSt.text = "● Conversion stopped"
                    }
                }
            }
        }
        pool.shutdown()
    }

    private fun decodeToPcmRam(u: Uri): Pair<ByteArray, Int>? {
        return try {
            val ex = MediaExtractor().apply { setDataSource(this@MainActivity, u, null) }
            var idx = -1; var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) { val f = ex.getTrackFormat(i); if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; fmt = f; break } }
            ex.selectTrack(idx); var rt = fmt!!.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val cd = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!).apply { configure(fmt, null, null, 0); start() }
            val pcm = ByteArrayOutputStream(4 * 1024 * 1024); val inf = MediaCodec.BufferInfo(); var eos = false
            while (!cancel) {
                if (!eos) { val i = cd.dequeueInputBuffer(1000); if (i >= 0) { val sz = ex.readSampleData(cd.getInputBuffer(i)!!, 0); if (sz < 0) { cd.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); eos = true } else { cd.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() } } }
                val o = cd.dequeueOutputBuffer(inf, 1000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { rt = cd.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = cd.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
                else if (o >= 0) {
                    val b = cd.getOutputBuffer(o)!!; val ck = ByteArray(inf.size); b.get(ck); b.clear()
                    if (ch == 1) { val m = ShortArray(ck.size / 2); ByteBuffer.wrap(ck).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m); val s = ByteBuffer.allocate(m.size * 4).order(ByteOrder.LITTLE_ENDIAN); for (x in m) { s.putShort(x); s.putShort(x) }; pcm.write(s.array()) } else pcm.write(ck)
                    cd.releaseOutputBuffer(o, false); if ((inf.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            cd.stop(); cd.release(); ex.release()
            if (cancel) null else Pair(pcm.toByteArray(), rt)
        } catch (e: Exception) { null }
    }


    private fun fmt(ms: Int): String = String.format("%02d:%02d", (ms / 1000) / 60, (ms / 1000) % 60)
    override fun onDestroy() { super.onDestroy(); stopAndClearPlayer(); cacheDir.listFiles()?.forEach { it.delete() } }

    class SideGlowBtn(c: Context, val lbl: String, fHex: String, sHex: String) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 40f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        var rb = -1f
        init { isClickable = true }
        override fun performClick(): Boolean { if (isEnabled) ValueAnimator.ofFloat(0f, 1f).apply { duration = 111L; addUpdateListener { rb = it.animatedValue as Float; invalidate() }; start() }; return super.performClick() }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f); p.shader = null; p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, 32f, 32f, p)
            p.color = Color.argb(40, 255, 255, 255); cv.drawRoundRect(RectF(5f, 5f, width - 5f, height * 0.48f), 28f, 28f, p)
            p.color = Color.argb(55, 255, 255, 255); p.strokeWidth = 3.5f
            for (x in 20 until (width - 20) step 12) { val h = (16f + 30f * sin(x * 0.1)).toFloat(); cv.drawLine(x.toFloat(), height / 2f - h, x.toFloat(), height / 2f + h, p) }
            if (rb in 0.01f..0.99f) { val sx = width * rb; p.shader = LinearGradient(sx - 120f, 0f, sx + 120f, height.toFloat(), intArrayOf(Color.TRANSPARENT, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.GREEN, Color.TRANSPARENT), null, Shader.TileMode.CLAMP); p.alpha = 190; cv.drawRoundRect(r, 32f, 32f, p); p.shader = null; p.alpha = 255 }
            p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f; p.color = sc; cv.drawRoundRect(r, 32f, 32f, p)
            cv.drawText(lbl, width / 2f, height / 2f + 14f, tp)
        }
    }

    class MiniBtn(c: Context, val tp: Int, fHex: String, sHex: String, w: Int, h: Int) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var rb = -1f; var act = (tp == 1)
        init { layoutParams = LinearLayout.LayoutParams(w, h).apply { rightMargin = if (tp == 7) 0 else 12 }; isClickable = true }
        override fun performClick(): Boolean { if (isEnabled) ValueAnimator.ofFloat(0f, 1f).apply { duration = 111L; addUpdateListener { rb = it.animatedValue as Float; invalidate() }; start() }; return super.performClick() }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f); val rd = if (tp == 2) height / 2f else 24f
            p.shader = null; p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, rd, rd, p)
            if (rb in 0.01f..0.99f) { val sx = width * rb; p.shader = LinearGradient(sx - 60f, 0f, sx + 60f, height.toFloat(), intArrayOf(Color.TRANSPARENT, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.TRANSPARENT), null, Shader.TileMode.CLAMP); cv.drawRoundRect(r, rd, rd, p); p.shader = null }
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = sc; cv.drawRoundRect(r, rd, rd, p)
            val cx = width / 2f; val cy = height / 2f; p.color = Color.WHITE; p.strokeWidth = 4f
            when (tp) {
                1 -> {
                    p.color = if (act) Color.parseColor("#38BDF8") else Color.parseColor("#94A3B8")
                    cv.drawArc(RectF(cx - 16f, cy - 11f, cx + 16f, cy + 11f), 190f, 150f, false, p)
                    cv.drawArc(RectF(cx - 16f, cy - 11f, cx + 16f, cy + 11f), 10f, 150f, false, p)
                    p.style = Paint.Style.FILL
                    cv.drawPath(Path().apply { moveTo(cx + 12f, cy - 15f); lineTo(cx + 20f, cy - 8f); lineTo(cx + 10f, cy - 6f); close() }, p)
                    cv.drawPath(Path().apply { moveTo(cx - 12f, cy + 15f); lineTo(cx - 20f, cy + 8f); lineTo(cx - 10f, cy + 6f); close() }, p)
                }
                2 -> { p.style = Paint.Style.FILL; if (act) { cv.drawRect(cx - 13f, cy - 15f, cx - 4f, cy + 15f, p); cv.drawRect(cx + 4f, cy - 15f, cx + 13f, cy + 15f, p) } else cv.drawPath(Path().apply { moveTo(cx - 10f, cy - 16f); lineTo(cx + 16f, cy); lineTo(cx - 10f, cy + 16f); close() }, p) }
                5 -> { p.style = Paint.Style.FILL; cv.drawRect(cx - 15f, cy - 12f, cx - 10f, cy + 12f, p); cv.drawPath(Path().apply { moveTo(cx + 13f, cy - 12f); lineTo(cx - 6f, cy); lineTo(cx + 13f, cy + 12f); close() }, p) }
                6 -> { p.style = Paint.Style.FILL; cv.drawRect(cx + 10f, cy - 12f, cx + 15f, cy + 12f, p); cv.drawPath(Path().apply { moveTo(cx - 13f, cy - 12f); lineTo(cx + 6f, cy); lineTo(cx - 13f, cy + 12f); close() }, p) }
                7 -> { cv.drawLine(cx - 15f, cy - 10f, cx + 15f, cy - 10f, p); cv.drawLine(cx - 15f, cy, cx + 15f, cy, p); cv.drawLine(cx - 15f, cy + 10f, cx + 7f, cy + 10f, p) }
            }
        }
    }
}
