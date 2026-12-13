package com.example.audio360

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.*
import android.text.TextUtils
import android.view.*
import android.widget.*
import java.io.File
import kotlin.math.sin

class MainActivity : Activity() {
    private lateinit var tvSt: TextView; private lateinit var tvSong: TextView
    private lateinit var progBox: LinearLayout; private lateinit var progBar: ProgressBar; private lateinit var tvProgPct: TextView
    private lateinit var bConv: SideGlowBtn; private lateinit var bStop: SideGlowBtn
    private lateinit var wheelView: WheelPlaylistView
    private lateinit var bPrev: MiniBtn; private lateinit var bPlay: MiniBtn; private lateinit var bNext: MiniBtn
    private lateinit var bRep: MiniBtn; private lateinit var bList: MiniBtn
    private lateinit var sb: SeekBar; private lateinit var tvCur: TextView; private lateinit var tvTot: TextView

    private lateinit var homeContent: LinearLayout
    private lateinit var onlineView: OnlineSectionView
    private lateinit var navHomeBtn: NavTabBtn
    private lateinit var navOnlineBtn: NavTabBtn

    private lateinit var drawerOverlay: FrameLayout
    private lateinit var drawerPanel: LinearLayout
    private lateinit var tvDrawerStorage: TextView
    private lateinit var auroraView: AuroraOverlayView

    private var mp: MediaPlayer? = null
    private var playlist: List<File> = emptyList()
    private var curIdx = 0
    private var loaded = false; private var repeatOne = false
    @Volatile private var cancel = false
    private val hnd = Handler(Looper.getMainLooper())

    external fun requestStop()
    external fun reset8DEngine()
    external fun processChunkInRam(chunkArr: ByteArray, byteLen: Int): Boolean

    private val tick = object : Runnable {
        override fun run() {
            try {
                mp?.let { if (it.isPlaying) { sb.progress = it.currentPosition; tvCur.text = fmt(it.currentPosition) } }
            } catch (_: Exception) {}
            hnd.postDelayed(this, 250)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN && ::auroraView.isInitialized) {
            auroraView.spawnBurst(ev.rawX, ev.rawY)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        cacheDir.listFiles()?.forEach { it.delete() }
        PlaylistManager.installSampleIfFirstLaunch(this)

        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) perms.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (perms.isNotEmpty()) requestPermissions(perms.toTypedArray(), 202)

        val frameRoot = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0B0E1A")); fitsSystemWindows = true }
        val mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 16, 28, 22) }

        val topBar = RelativeLayout(this).apply { setPadding(10, 4, 10, 10) }
        val headerCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = RelativeLayout.LayoutParams(-2, -2).apply { addRule(RelativeLayout.CENTER_IN_PARENT) }
        }
        val logoView = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val cx = width / 2f; val cy = height / 2f + 8f
                p.style = Paint.Style.STROKE; p.strokeWidth = 5.5f; p.color = Color.parseColor("#38BDF8")
                c.drawArc(RectF(cx - 28f, cy - 28f, cx + 28f, cy + 28f), 180f, 180f, false, p)
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#818CF8")
                c.drawRoundRect(RectF(cx - 35f, cy - 3f, cx - 23f, cy + 18f), 6f, 6f, p)
                c.drawRoundRect(RectF(cx + 23f, cy - 3f, cx + 35f, cy + 18f), 6f, 6f, p)
                p.strokeWidth = 3.5f; val ha = floatArrayOf(8f, 18f, 12f, 22f, 10f)
                for (i in ha.indices) {
                    val o = 46f + i * 10f
                    p.color = if (i % 2 == 0) Color.parseColor("#38BDF8") else Color.parseColor("#F472B6")
                    c.drawLine(cx - o, cy - ha[i] / 2, cx - o, cy + ha[i] / 2, p)
                    c.drawLine(cx + o, cy - ha[i] / 2, cx + o, cy + ha[i] / 2, p)
                }
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(280, 82) }

        val t1 = TextView(this).apply { text = "8D AUDIO CONVERTER"; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        tvSt = TextView(this).apply { text = "● Status: Ready"; textSize = 12f; setTextColor(Color.parseColor("#38BDF8")); gravity = Gravity.CENTER; setPadding(0, 2, 0, 0) }
        headerCol.addView(logoView); headerCol.addView(t1); headerCol.addView(tvSt)

        val btnDots = TextView(this).apply {
            text = "⋮"; textSize = 30f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(24, 6, 20, 6)
            layoutParams = RelativeLayout.LayoutParams(-2, -2).apply { addRule(RelativeLayout.ALIGN_PARENT_END); addRule(RelativeLayout.CENTER_VERTICAL) }
            setOnClickListener { openRightDrawer() }
        }
        topBar.addView(headerCol); topBar.addView(btnDots)

        progBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(20, 12, 20, 14)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 36f; setStroke(2, Color.parseColor("#38BDF8")) }
            layoutParams = LinearLayout.LayoutParams(-1, 112).apply { bottomMargin = 12 }
        }
        tvProgPct = TextView(this).apply {
            text = "Preparing 8D Engine... 0%"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.END; setPadding(0, 0, 0, 6)
        }
        progBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0; layoutParams = LinearLayout.LayoutParams(-1, 22)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#F43F5E"))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#334155"))
        }
        progBox.addView(tvProgPct); progBox.addView(progBar)

        // Home Section Content
        homeContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 4, 0, 10) }
        bConv = SideGlowBtn(this, "Convert Audio", "#BE185D", "#F43F5E").apply { layoutParams = LinearLayout.LayoutParams(0, 270, 1f).apply { rightMargin = 10 } }
        bStop = SideGlowBtn(this, "Stop Convert", "#1D4ED8", "#60A5FA").apply { layoutParams = LinearLayout.LayoutParams(0, 270, 1f).apply { leftMargin = 10 }; isEnabled = false; alpha = 0.42f }
        btnRow.addView(bConv); btnRow.addView(bStop)

        wheelView = WheelPlaylistView(this).apply {
         layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
         onPlaySongAt = { idx ->
             if (idx == curIdx && mp != null) togglePlay()
             else playAtIndex(idx)
         }
     }


        tvSong = TextView(this).apply {
            text = "Select a song from playlist"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.MARQUEE; marqueeRepeatLimit = -1; isSelected = true; gravity = Gravity.CENTER
            setPadding(12, 6, 12, 10)
        }

        val ctrlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(22, 20, 22, 20)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 46f; setStroke(2, Color.parseColor("#334155")) }
        }
        val seekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tvCur = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 11.5f }
        sb = SeekBar(this).apply { isEnabled = false; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        tvTot = TextView(this).apply { text = "00:00"; setTextColor(Color.parseColor("#94A3B8")); textSize = 11.5f }
        seekRow.addView(tvCur); seekRow.addView(sb); seekRow.addView(tvTot)

        val btnBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, 14, 0, 0) }
        bRep = MiniBtn(this, 1, "#1E293B", "#475569", 94, 90)
        bPrev = MiniBtn(this, 5, "#1E293B", "#475569", 98, 90)
        bPlay = MiniBtn(this, 2, "#4F46E5", "#A5B4FC", 112, 112)
        bNext = MiniBtn(this, 6, "#1E293B", "#475569", 98, 90)
        bList = MiniBtn(this, 7, "#1E293B", "#38BDF8", 94, 90)
        btnBar.addView(bRep); btnBar.addView(bPrev); btnBar.addView(bPlay); btnBar.addView(bNext); btnBar.addView(bList)

        ctrlCard.addView(seekRow); ctrlCard.addView(btnBar)
        homeContent.addView(btnRow); homeContent.addView(wheelView); homeContent.addView(tvSong); homeContent.addView(ctrlCard)

        // Online Section Content
        onlineView = OnlineSectionView(this) { songTitle, streamUrl ->
            switchTab(isOnlineTab = false)
            convertOnlineStream(songTitle, streamUrl)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            visibility = View.GONE
        }

        // Bottom Navigation Bar (Home & Earth/Online)
        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(24, 12, 24, 12)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 60f; setStroke(2, Color.parseColor("#25304A")) }
            layoutParams = LinearLayout.LayoutParams(-1, 126).apply { topMargin = 14 }
        }
        navHomeBtn = NavTabBtn(this, isHome = true).apply {
            isSelectedTab = true
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { rightMargin = 12 }
            setOnClickListener { switchTab(isOnlineTab = false) }
        }
        navOnlineBtn = NavTabBtn(this, isHome = false).apply {
            isSelectedTab = false
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = 12 }
            setOnClickListener { switchTab(isOnlineTab = true) }
        }
        bottomNav.addView(navHomeBtn); bottomNav.addView(navOnlineBtn)

        mainCol.addView(topBar); mainCol.addView(progBox); mainCol.addView(homeContent); mainCol.addView(onlineView); mainCol.addView(bottomNav)

        drawerOverlay = FrameLayout(this).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)); visibility = View.GONE; setOnClickListener { closeRightDrawer() } }
        drawerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#14192D")); setPadding(44, 60, 44, 44); isClickable = true
            layoutParams = FrameLayout.LayoutParams(620, -1, Gravity.END)
        }
        val dTitle = TextView(this).apply { text = "Settings & Storage"; textSize = 19f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE) }
        tvDrawerStorage = TextView(this).apply { text = "Storage: 0 Songs"; textSize = 13.5f; setTextColor(Color.parseColor("#38BDF8")); setPadding(0, 14, 0, 40) }
        val dBtnOpen = Button(this).apply {
            text = "Open Playlist"; setTextColor(Color.WHITE); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 40f }
            setOnClickListener { closeRightDrawer(); PlaylistSheetHelper.showPlaylistSheet(this@MainActivity, true, { idx -> playAtIndex(idx) }, { refreshPlaylist() }) }
        }
        val dBtnDel = Button(this).apply {
            text = "Delete Whole Playlist"; setTextColor(Color.WHITE); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#991B1B")); cornerRadius = 40f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
            setOnClickListener { closeRightDrawer(); PlaylistSheetHelper.confirmDeleteWholePlaylist(this@MainActivity) { refreshPlaylist() } }
        }
        drawerPanel.addView(dTitle); drawerPanel.addView(tvDrawerStorage); drawerPanel.addView(dBtnOpen); drawerPanel.addView(dBtnDel)
        drawerOverlay.addView(drawerPanel)

        auroraView = AuroraOverlayView(this)
        frameRoot.addView(mainCol); frameRoot.addView(drawerOverlay); frameRoot.addView(auroraView)
        setContentView(frameRoot)

        try { System.loadLibrary("audio360"); loaded = true } catch (e: Throwable) { tvSt.text = "● Engine Error"; bConv.isEnabled = false }

        bConv.setOnClickListener {
            if (loaded) {
                SmartSongPicker.show(this) { uris -> convertBatch(uris) }
            }
        }
        bStop.setOnClickListener { cancel = true; requestStop(); tvSt.text = "● Stopping..."; bStop.isEnabled = false; bStop.alpha = 0.42f }
        bPlay.setOnClickListener { togglePlay() }
        bPrev.setOnClickListener { playPrevSong() }
        bNext.setOnClickListener { playNextSong() }
        bRep.setOnClickListener {
            repeatOne = !repeatOne; bRep.act = repeatOne; bRep.invalidate()
            Toast.makeText(this, if (repeatOne) "Repeat One Song" else "Loop All Songs", Toast.LENGTH_SHORT).show()
        }
        bList.setOnClickListener { PlaylistSheetHelper.showPlaylistSheet(this, false, { idx -> playAtIndex(idx) }, { refreshPlaylist() }) }

        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) { mp?.seekTo(p); tvCur.text = fmt(p); syncIsland() } }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        refreshPlaylist()
        UpdateChecker.checkForUpdate(this)
    }
    private fun switchTab(isOnlineTab: Boolean) {
        navHomeBtn.isSelectedTab = !isOnlineTab; navHomeBtn.invalidate()
        navOnlineBtn.isSelectedTab = isOnlineTab; navOnlineBtn.invalidate()
        if (isOnlineTab) {
            homeContent.visibility = View.GONE
            onlineView.visibility = View.VISIBLE
            onlineView.checkNetworkAndRefresh()
        } else {
            onlineView.visibility = View.GONE
            homeContent.visibility = View.VISIBLE
        }
    }

    private fun openRightDrawer() {
        tvDrawerStorage.text = "Storage Used: ${PlaylistManager.getStorageUsedText(this)}"
        drawerOverlay.visibility = View.VISIBLE; drawerPanel.translationX = 620f
        drawerPanel.animate().translationX(0f).setDuration(220).start()
    }

    private fun closeRightDrawer() {
        drawerPanel.animate().translationX(620f).setDuration(180).withEndAction { drawerOverlay.visibility = View.GONE }.start()
    }

    private fun playPrevSong() { if (playlist.isNotEmpty()) playAtIndex(if (curIdx - 1 < 0) playlist.size - 1 else curIdx - 1) }
    private fun playNextSong() { if (playlist.isNotEmpty()) playAtIndex((curIdx + 1) % playlist.size) }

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

    private fun playAtIndex(idx: Int) { if (idx in playlist.indices) prepareSongAt(idx, autoStart = true) }

    private fun prepareSongAt(idx: Int, autoStart: Boolean) {
        if (idx !in playlist.indices) return
        curIdx = idx
        val file = playlist[idx]
        wheelView.playingIndex = idx
        wheelView.focusIndex(idx)
        tvSong.text = "   ${file.nameWithoutExtension} (360° 8D)   "
        tvSong.isSelected = true

        hnd.removeCallbacks(tick)
        val oldMp = mp; mp = null
        try { oldMp?.stop() } catch (_: Exception) {}
        try { oldMp?.release() } catch (_: Exception) {}

        try {
            val newMp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                isLooping = false
                setOnCompletionListener {
                    if (repeatOne) {
                        try { seekTo(0); sb.progress = 0; tvCur.text = "00:00"; start(); syncIsland() } catch (_: Exception) {}
                    } else if (playlist.isNotEmpty()) {
                        playAtIndex((curIdx + 1) % playlist.size)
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
     } catch (_: Exception) {}
     bPlay.act = false; bPlay.invalidate()
     wheelView.playingIndex = curIdx
     wheelView.isPlayingCurrent = false; wheelView.invalidate()
     hnd.removeCallbacks(tick); syncIsland()
 }

 private fun togglePlay() {
     val player = mp ?: return
     val playingNow = try { player.isPlaying } catch (_: Exception) { false }
     if (playingNow) pausePlayback() else startPlayback()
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
        try { mp?.stop() } catch (_: Exception) {}
        try { mp?.release() } catch (_: Exception) {}
        mp = null
        sb.progress = 0; sb.isEnabled = false; tvCur.text = "00:00"; tvTot.text = "00:00"; tvSong.text = "Select a song from playlist"
        bPlay.act = false; bPlay.invalidate(); wheelView.playingIndex = -1; wheelView.isPlayingCurrent = false; wheelView.invalidate()
    }

    private fun convertOnlineStream(songTitle: String, streamUrl: String) {
        cancel = false
        bConv.isEnabled = false; bConv.alpha = 0.42f; bStop.isEnabled = true; bStop.alpha = 1f
        progBox.visibility = View.VISIBLE; progBar.progress = 0
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            runOnUiThread {
                tvSt.text = "● Downloading & Converting"
                tvProgPct.text = "Online 8D: $songTitle (0%)"
            }
            reset8DEngine()
            val safeName = songTitle.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().ifEmpty { "Online_8D" }
            val tempOut = File(cacheDir, "temp_online_${System.currentTimeMillis()}.m4a")

            val ok = AudioCompressor.convertUrlDirectToM4a(
                streamUrl, tempOut, { cancel },
                { pct -> runOnUiThread { progBar.progress = pct; tvProgPct.text = "Online 8D: $songTitle ($pct%)" } },
                { chunk, len -> processChunkInRam(chunk, len) }
            )

            var added = false
            if (ok && !cancel && tempOut.exists() && tempOut.length() > 1024) {
                var dest = File(PlaylistManager.getPlaylistDir(this), "${safeName}.m4a")
                var c = 1
                while (dest.exists()) { dest = File(PlaylistManager.getPlaylistDir(this), "${safeName}_$c.m4a"); c++ }
                tempOut.copyTo(dest, overwrite = true)
                added = true
            }
            tempOut.delete()

            runOnUiThread {
                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
                progBox.visibility = View.GONE
                val wasPlaying = try { mp?.isPlaying == true } catch (_: Exception) { false }
                val hadNoSong = (mp == null)
                refreshPlaylist()
                if (added) {
                    Toast.makeText(this, "Online 8D song added!", Toast.LENGTH_SHORT).show()
                    if (!wasPlaying && hadNoSong) playAtIndex(playlist.size - 1)
                } else if (cancel) tvSt.text = "● Stopped"
                else Toast.makeText(this,             else Toast.makeText(this, AudioCompressor.lastError.ifEmpty { "Online conversion failed" }, Toast.LENGTH_LONG).show()
 , Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private fun convertBatch(uris: List<Uri>) {
        cancel = false
        bConv.isEnabled = false; bConv.alpha = 0.42f; bStop.isEnabled = true; bStop.alpha = 1f
        progBox.visibility = View.VISIBLE; progBar.progress = 0
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            var added = 0
            for (i in uris.indices) {
                if (cancel) break
                val u = uris[i]
                val name = IslandHelper.getSongName(this, u)
                runOnUiThread {
                    tvSt.text = "● Processing (${i + 1}/${uris.size})"
                    tvProgPct.text = "Song ${i + 1}/${uris.size}: $name (0%)"
                    progBar.progress = 0
                }

                reset8DEngine()
                val safeName = name.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().ifEmpty { "Spatial_8D" }
                val tempOut = File(cacheDir, "temp_conv_${System.currentTimeMillis()}.m4a")

                val ok = AudioCompressor.convertUriDirectToM4a(
                    this, u, tempOut, { cancel },
                    { pct -> runOnUiThread { progBar.progress = pct; tvProgPct.text = "Song ${i + 1}/${uris.size}: $name ($pct%)" } },
                    { chunk, len -> processChunkInRam(chunk, len) }
                )

                if (ok && !cancel && tempOut.exists() && tempOut.length() > 1024) {
                    var dest = File(PlaylistManager.getPlaylistDir(this), "${safeName}.m4a")
                    var c = 1
                    while (dest.exists()) { dest = File(PlaylistManager.getPlaylistDir(this), "${safeName}_$c.m4a"); c++ }
                    tempOut.copyTo(dest, overwrite = true)
                    added++
                    runOnUiThread {
                        val wasPlaying = try { mp?.isPlaying == true } catch (_: Exception) { false }
                        val hadNoSong = (mp == null)
                        refreshPlaylist()
                        if (!wasPlaying && hadNoSong && added == 1) playAtIndex(playlist.size - 1)
                    }
                }
                tempOut.delete()
            }
            runOnUiThread {
                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
                progBox.visibility = View.GONE
                refreshPlaylist()
                if (added > 0) Toast.makeText(this, "$added song(s) added to playlist!", Toast.LENGTH_SHORT).show()
                else if (cancel) tvSt.text = "● Conversion stopped"
            }
        }.start()
    }

    private fun fmt(ms: Int): String = String.format("%02d:%02d", (ms / 1000) / 60, (ms / 1000) % 60)
    override fun onDestroy() { super.onDestroy(); stopAndClearPlayer(); cacheDir.listFiles()?.forEach { it.delete() } }

    // Smooth Pill/Capsule Button (No Old Rainbow Swipe)
    class SideGlowBtn(c: Context, val lbl: String, fHex: String, sHex: String) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 39f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        init { isClickable = true }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f)
            val rad = 54f
            p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, rad, rad, p)
            p.color = Color.argb(38, 255, 255, 255); cv.drawRoundRect(RectF(6f, 6f, width - 6f, height * 0.48f), rad - 4f, rad - 4f, p)
            p.color = Color.argb(50, 255, 255, 255); p.strokeWidth = 3.5f
            for (x in 28 until (width - 28) step 12) { val h = (14f + 26f * sin(x * 0.1)).toFloat(); cv.drawLine(x.toFloat(), height / 2f - h, x.toFloat(), height / 2f + h, p) }
            p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f; p.color = sc; cv.drawRoundRect(r, rad, rad, p)
            cv.drawText(lbl, width / 2f, height / 2f + 13f, tp)
        }
    }

    class MiniBtn(c: Context, val tp: Int, fHex: String, sHex: String, w: Int, h: Int) : View(c) {
        val fc = Color.parseColor(fHex); val sc = Color.parseColor(sHex); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var act = false
        init { layoutParams = LinearLayout.LayoutParams(w, h).apply { rightMargin = if (tp == 7) 0 else 12 }; isClickable = true }
        override fun onDraw(cv: Canvas) {
            val r = RectF(3f, 3f, width - 3f, height - 3f); val rd = height / 2f
            p.style = Paint.Style.FILL; p.color = fc; cv.drawRoundRect(r, rd, rd, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = sc; cv.drawRoundRect(r, rd, rd, p)
            val cx = width / 2f; val cy = height / 2f; p.color = Color.WHITE; p.strokeWidth = 4f
            when (tp) {
                1 -> {
                    p.color = if (act) Color.parseColor("#38BDF8") else Color.parseColor("#94A3B8")
                    cv.drawArc(RectF(cx - 15f, cy - 10f, cx + 15f, cy + 10f), 190f, 150f, false, p)
                    cv.drawArc(RectF(cx - 15f, cy - 10f, cx + 15f, cy + 10f), 10f, 150f, false, p)
                    p.style = Paint.Style.FILL
                    cv.drawPath(Path().apply { moveTo(cx + 11f, cy - 14f); lineTo(cx + 19f, cy - 7f); lineTo(cx + 9f, cy - 5f); close() }, p)
                    cv.drawPath(Path().apply { moveTo(cx - 11f, cy + 14f); lineTo(cx - 19f, cy + 7f); lineTo(cx - 9f, cy + 5f); close() }, p)
                    if (act) { p.textSize = 17f; cv.drawText("1", cx - 5f, cy + 6f, p) }
                }
                2 -> { p.style = Paint.Style.FILL; if (act) { cv.drawRect(cx - 12f, cy - 14f, cx - 4f, cy + 14f, p); cv.drawRect(cx + 4f, cy - 14f, cx + 12f, cy + 14f, p) } else cv.drawPath(Path().apply { moveTo(cx - 9f, cy - 15f); lineTo(cx + 15f, cy); lineTo(cx - 9f, cy + 15f); close() }, p) }
                5 -> { p.style = Paint.Style.FILL; cv.drawRect(cx - 14f, cy - 11f, cx - 9f, cy + 11f, p); cv.drawPath(Path().apply { moveTo(cx + 12f, cy - 11f); lineTo(cx - 5f, cy); lineTo(cx + 12f, cy + 11f); close() }, p) }
                6 -> { p.style = Paint.Style.FILL; cv.drawRect(cx + 9f, cy - 11f, cx + 14f, cy + 11f, p); cv.drawPath(Path().apply { moveTo(cx - 12f, cy - 11f); lineTo(cx + 5f, cy); lineTo(cx - 12f, cy + 11f); close() }, p) }
                7 -> { cv.drawLine(cx - 14f, cy - 9f, cx + 14f, cy - 9f, p); cv.drawLine(cx - 14f, cy, cx + 14f, cy, p); cv.drawLine(cx - 14f, cy + 9f, cx + 6f, cy + 9f, p) }
            }
        }
    }

    // Bottom Navigation Pill Button (Home Icon & Earth/Online Icon)
    class NavTabBtn(c: Context, val isHome: Boolean) : View(c) {
        var isSelectedTab = false
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 32f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        init { isClickable = true }
        override fun onDraw(cv: Canvas) {
            val r = RectF(2f, 2f, width - 2f, height - 2f); val rad = height / 2f
            p.style = Paint.Style.FILL
            p.color = if (isSelectedTab) Color.parseColor("#1E293B") else Color.TRANSPARENT
            cv.drawRoundRect(r, rad, rad, p)
            if (isSelectedTab) {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.parseColor("#38BDF8")
                cv.drawRoundRect(r, rad, rad, p)
            }

            val cx = width / 2f - 48f; val cy = height / 2f
            val tint = if (isSelectedTab) Color.parseColor("#38BDF8") else Color.parseColor("#64748B")
            p.color = tint; p.strokeWidth = 3.5f

            if (isHome) {
                // Home Icon
                p.style = Paint.Style.STROKE
                val roof = Path().apply { moveTo(cx - 18f, cy); lineTo(cx, cy - 16f); lineTo(cx + 18f, cy) }
                cv.drawPath(roof, p)
                cv.drawRect(RectF(cx - 12f, cy, cx + 12f, cy + 15f), p)
                tp.color = if (isSelectedTab) Color.WHITE else Color.parseColor("#64748B")
                cv.drawText("Home", cx + 32f, cy + 11f, tp)
            } else {
                // Earth / Globe Icon
                p.style = Paint.Style.STROKE
                cv.drawCircle(cx, cy, 16f, p)
                cv.drawOval(RectF(cx - 8f, cy - 16f, cx + 8f, cy + 16f), p)
                cv.drawLine(cx - 16f, cy, cx + 16f, cy, p)
                tp.color = if (isSelectedTab) Color.WHITE else Color.parseColor("#64748B")
                cv.drawText("Online", cx + 30f, cy + 11f, tp)
            }
        }
    }
}
