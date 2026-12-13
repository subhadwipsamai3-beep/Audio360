package com.example.audio360

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.*
import android.widget.*
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : Activity() {
    private external fun reset8DEngine()
    private external fun processChunkInRam(chunk: ByteArray, byteLen: Int): Boolean
    private external fun requestStop()

    companion object { init { System.loadLibrary("audio360") } }

    private var cancel = false
    private lateinit var tvSubInfo: TextView
    private lateinit var tvSt: TextView
    private lateinit var tvPct: TextView
    private lateinit var progBar: ProgressBar
    private lateinit var progBox: LinearLayout
    private lateinit var btnConvertCard: View
    private lateinit var btnStopCard: View

    private var activeTab = 0
    private lateinit var wheelView: WheelPlaylistView
    private lateinit var onlineView: OnlineSectionView
    private lateinit var bottomNavView: View

    private lateinit var tvSongTitle: TextView
    private lateinit var tvTimeCur: TextView
    private lateinit var tvTimeTot: TextView
    private lateinit var seekSong: SeekBar
    private lateinit var btnLoop: TextView
    private lateinit var btnPrev: TextView
    private lateinit var btnPlayPause: TextView
    private lateinit var btnNext: TextView

    private val playlist = mutableListOf<File>()
    private var currentIndex = -1
    private var mp: MediaPlayer? = null
    private var isSeeking = false
    private var isLooping = false
    private var isConverting = false
    private val uiHandler = Handler(Looper.getMainLooper())

    private val progressUpdater = object : Runnable {
        override fun run() {
            val player = mp
            if (player != null) {
                try {
                    if (player.isPlaying && !isSeeking) {
                        val cur = player.currentPosition
                        val tot = player.duration
                        if (tot > 0) {
                            seekSong.max = tot
                            seekSong.progress = cur
                            tvTimeCur.text = formatMs(cur)
                            tvTimeTot.text = formatMs(tot)
                        }
                    }
                } catch (_: Exception) {}
            }
            uiHandler.postDelayed(this, 300)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            val perms = mutableListOf<String>()
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if (perms.isNotEmpty()) requestPermissions(perms.toTypedArray(), 99)
        } else {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 99)
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(38, 36, 38, 24)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B0F1A"), Color.parseColor("#111827"), Color.parseColor("#090D16"))
            )
            // Keep bottom navigation bar safely above Android system buttons
            setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                val topInset = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).top else insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                val botInset = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()).bottom else insets.systemWindowInsetBottom
                v.setPadding(38, maxOf(36, topInset + 12), 38, maxOf(24, botInset + 14))
                insets
            }
        }

        // Top Header with Headphone Waveform Logo + "8D AUDIO CONVERTER" + Menu
        val headerBox = RelativeLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 }
        }

        val centerHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = RelativeLayout.LayoutParams(-2, -2).apply { addRule(RelativeLayout.CENTER_HORIZONTAL) }
        }

        val logoView = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val cx = width / 2f; val cy = height / 2f + 4f
                p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f; p.color = Color.parseColor("#38BDF8")
                c.drawArc(RectF(cx - 28f, cy - 22f, cx + 28f, cy + 24f), 185f, 170f, false, p)
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#EC4899")
                c.drawRoundRect(RectF(cx - 34f, cy - 2f, cx - 22f, cy + 16f), 6f, 6f, p)
                c.drawRoundRect(RectF(cx + 22f, cy - 2f, cx + 34f, cy + 16f), 6f, 6f, p)
                val bars = floatArrayOf(8f, 18f, 12f, 22f, 10f, 16f, 8f)
                p.color = Color.parseColor("#60A5FA")
                for (i in bars.indices) {
                    val bx = cx - 48f + i * 16f
                    c.drawLine(bx, cy + 4f - bars[i] / 2f, bx, cy + 4f + bars[i] / 2f, p)
                }
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(160, 56) }

        val tvMainTitle = TextView(this).apply {
            text = "8D AUDIO\nCONVERTER"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setLineSpacing(2f, 1.0f)
        }

        tvSubInfo = TextView(this).apply {
            text = "• 0 Songs • 0.0 MB"
            textSize = 11.5f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 0)
        }

        centerHeader.addView(logoView); centerHeader.addView(tvMainTitle); centerHeader.addView(tvSubInfo)

        val btnMenu = TextView(this).apply {
            text = "⋮"
            textSize = 24f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = RelativeLayout.LayoutParams(80, 80).apply { addRule(RelativeLayout.ALIGN_PARENT_RIGHT) }
            setOnClickListener { confirmDeleteCurrent() }
        }
        headerBox.addView(centerHeader); headerBox.addView(btnMenu)

        // Big Waveform Action Cards ("Convert Audio" & "Stop Convert")
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, 185).apply { bottomMargin = 10 }
        }

        btnConvertCard = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER; textSize = 33f; color = Color.WHITE
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(0f, 0f, w, h, Color.parseColor("#E11D48"), Color.parseColor("#9D174D"), Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 42f, 42f, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.parseColor("#FB7185")
                c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 42f, 42f, p)
                // Decorative waveform bars
                p.strokeWidth = 3f; p.color = Color.argb(55, 255, 255, 255)
                var x = 24f; var idx = 0
                while (x < w - 24f) {
                    val bh = 16f + ((idx * 19) % 44)
                    c.drawLine(x, h / 2f - bh / 2f, x, h / 2f + bh / 2f, p)
                    x += 12f; idx++
                }
                c.drawText("Convert Audio", w / 2f, h / 2f + 12f, tp)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { rightMargin = 12 }
            setOnClickListener {
                if (!isConverting) {
                    SmartSongPicker.show(this@MainActivity) { chosenUris ->
                        if (chosenUris.isNotEmpty()) convertUris(chosenUris)
                    }
                }
            }
        }

        btnStopCard = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER; textSize = 33f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                p.style = Paint.Style.FILL
                p.color = if (isConverting) Color.parseColor("#1E3A8A") else Color.parseColor("#132043")
                c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 42f, 42f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f
                p.color = if (isConverting) Color.parseColor("#38BDF8") else Color.parseColor("#1E3A8A")
                c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 42f, 42f, p)
                p.strokeWidth = 3f; p.color = Color.argb(35, 148, 163, 184)
                var x = 24f; var idx = 0
                while (x < w - 24f) {
                    val bh = 14f + ((idx * 17) % 38)
                    c.drawLine(x, h / 2f - bh / 2f, x, h / 2f + bh / 2f, p)
                    x += 12f; idx++
                }
                tp.color = if (isConverting) Color.WHITE else Color.parseColor("#64748B")
                c.drawText("Stop Convert", w / 2f, h / 2f + 12f, tp)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = 12 }
            setOnClickListener {
                if (isConverting) {
                    cancel = true; requestStop()
                    tvSt.text = "• Stopping safely..."
                }
            }
        }
        actionRow.addView(btnConvertCard); actionRow.addView(btnStopCard)

        // Progress Bar (Shown during conversion)
        progBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(12, 6, 12, 6)
        }
        val progTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tvSt = TextView(this).apply {
            text = "• Ready"; textSize = 12f; setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        tvPct = TextView(this).apply {
            text = "0%"; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
        }
        progTop.addView(tvSt); progTop.addView(tvPct)
        progBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0
            layoutParams = LinearLayout.LayoutParams(-1, 12).apply { topMargin = 6 }
        }
        progBox.addView(progTop); progBox.addView(progBar)

        // Main Center Area (WheelPlaylistView on Home, OnlineSectionView on Online)
        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 4; bottomMargin = 8 }
        }

        wheelView = WheelPlaylistView(this).apply {
            onPlaySongAt = { idx ->
                if (idx == currentIndex && mp != null) togglePlayPause()
                else playAtIndex(idx)
            }
        }

        onlineView = OnlineSectionView(this) { songTitle, streamUrl ->
            convertOnlineUrl(songTitle, streamUrl)
        }.apply { visibility = View.GONE }

        contentFrame.addView(wheelView)
        contentFrame.addView(onlineView)

        // Song Title + Seekbar + Player Controls (Above Bottom Nav)
        tvSongTitle = TextView(this).apply {
            text = "Demo_360_8D_Experience (360° 8D)"
            textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER; isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
            setPadding(12, 2, 12, 6)
        }

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 6)
        }
        tvTimeCur = TextView(this).apply { text = "00:00"; textSize = 11f; setTextColor(Color.parseColor("#94A3B8")) }
        seekSong = SeekBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 8; rightMargin = 8 }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) tvTimeCur.text = formatMs(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) { isSeeking = true }
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    isSeeking = false
                    try { mp?.seekTo(sb?.progress ?: 0) } catch (_: Exception) {}
                }
            })
        }
        tvTimeTot = TextView(this).apply { text = "00:00"; textSize = 11f; setTextColor(Color.parseColor("#94A3B8")) }
        timeRow.addView(tvTimeCur); timeRow.addView(seekSong); timeRow.addView(tvTimeTot)

        val ctrlCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(16, 12, 16, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111729")); cornerRadius = 46f; setStroke(2, Color.parseColor("#232E4D"))
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 }
        }

        btnLoop = TextView(this).apply {
            text = "↻"; textSize = 19f; setTextColor(Color.parseColor("#94A3B8")); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1E293B")) }
            layoutParams = LinearLayout.LayoutParams(88, 88).apply { rightMargin = 22 }
            setOnClickListener {
                isLooping = !isLooping
                mp?.isLooping = isLooping
                setTextColor(if (isLooping) Color.parseColor("#38BDF8") else Color.parseColor("#94A3B8"))
            }
        }
        btnPrev = TextView(this).apply {
            text = "|◀"; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1E293B")) }
            layoutParams = LinearLayout.LayoutParams(92, 92).apply { rightMargin = 22 }
            setOnClickListener {
                if (playlist.isNotEmpty()) {
                    val prev = if (currentIndex <= 0) playlist.size - 1 else currentIndex - 1
                    playAtIndex(prev)
                }
            }
        }
        btnPlayPause = TextView(this).apply {
            text = "▶"; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Color.parseColor("#4F46E5")); setStroke(2, Color.parseColor("#818CF8"))
            }
            layoutParams = LinearLayout.LayoutParams(112, 112).apply { rightMargin = 22 }
            setOnClickListener { togglePlayPause() }
        }
        btnNext = TextView(this).apply {
            text = "▶|"; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1E293B")) }
            layoutParams = LinearLayout.LayoutParams(92, 92).apply { rightMargin = 22 }
            setOnClickListener {
                if (playlist.isNotEmpty()) {
                    val next = if (currentIndex + 1 >= playlist.size) 0 else currentIndex + 1
                    playAtIndex(next)
                }
            }
        }
        val btnDeleteIcon = TextView(this).apply {
            text = "🗑"; textSize = 17f; setTextColor(Color.parseColor("#FCA5A5")); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#2A1621")) }
            layoutParams = LinearLayout.LayoutParams(88, 88)
            setOnClickListener { confirmDeleteCurrent() }
        }
        ctrlCard.addView(btnLoop); ctrlCard.addView(btnPrev); ctrlCard.addView(btnPlayPause); ctrlCard.addView(btnNext); ctrlCard.addView(btnDeleteIcon)

        // Bottom Tab Bar ("Home" | "Online") safely positioned above system bar
        bottomNavView = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER; textSize = 29f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            override fun onTouchEvent(ev: MotionEvent): Boolean {
                if (ev.action == MotionEvent.ACTION_UP) {
                    switchTab(if (ev.x < width / 2f) 0 else 1)
                    return true
                }
                return true
            }
            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#0F1526")
                c.drawRoundRect(RectF(0f, 0f, w, h), 44f, 44f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.parseColor("#232E4D")
                c.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), 44f, 44f, p)

                val half = w / 2f
                val activeRect = if (activeTab == 0) RectF(8f, 8f, half - 4f, h - 8f) else RectF(half + 4f, 8f, w - 8f, h - 8f)
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#16203A")
                c.drawRoundRect(activeRect, 36f, 36f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.parseColor("#38BDF8")
                c.drawRoundRect(activeRect, 36f, 36f, p)

                tp.color = if (activeTab == 0) Color.WHITE else Color.parseColor("#64748B")
                c.drawText("⌂  Home", half / 2f, h / 2f + 10f, tp)
                tp.color = if (activeTab == 1) Color.WHITE else Color.parseColor("#64748B")
                c.drawText("🌐  Online", half + half / 2f, h / 2f + 10f, tp)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-1, 102)
        }

        root.addView(headerBox); root.addView(actionRow); root.addView(progBox)
        root.addView(contentFrame); root.addView(tvSongTitle); root.addView(timeRow)
        root.addView(ctrlCard); root.addView(bottomNavView)
        setContentView(root)

        recoverAllUserSongsAndDemo()
        refreshPlaylist()
        uiHandler.post(progressUpdater)
    }

    private fun switchTab(tab: Int) {
        if (activeTab == tab) return
        activeTab = tab
        bottomNavView.invalidate()
        if (tab == 0) {
            onlineView.visibility = View.GONE
            wheelView.visibility = View.VISIBLE
        } else {
            wheelView.visibility = View.GONE
            onlineView.checkNetworkAndRefresh()
            onlineView.visibility = View.VISIBLE
        }
    }

    private fun get8DFolder(): File {
        val dir = File(filesDir, "Audio360_8D")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    // Recovers all previous songs from filesDir root, 8D_Songs, and Music/Audio360 + Demo_360_8D_Experience
    private fun recoverAllUserSongsAndDemo() {
        val targetDir = get8DFolder()
        val scanDirs = mutableListOf(
            filesDir,
            File(filesDir, "8D_Songs"),
            File(filesDir, "8D_Output"),
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Audio360")
        )
        for (dir in scanDirs) {
            if (dir.exists() && dir.isDirectory && dir.absolutePath != targetDir.absolutePath) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && (f.name.endsWith(".m4a") || f.name.endsWith(".wav") || f.name.endsWith(".mp3"))) {
                        val dest = File(targetDir, f.name)
                        if (!dest.exists()) {
                            try { f.copyTo(dest, overwrite = false) } catch (_: Exception) {}
                        }
                    }
                }
            }
        }
        // Ensure Demo_360_8D_Experience is always available if raw demo exists
        val demoFile = File(targetDir, "Demo_360_8D_Experience.m4a")
        if (!demoFile.exists()) {
            val rawRes = listOf("demo_360_8d_experience", "demo_song", "demo")
            for (rName in rawRes) {
                val id = resources.getIdentifier(rName, "raw", packageName)
                if (id != 0) {
                    try {
                        resources.openRawResource(id).use { inp ->
                            FileOutputStream(demoFile).use { out -> inp.copyTo(out) }
                        }
                    } catch (_: Exception) {}
                    break
                }
            }
        }
    }

    private fun refreshPlaylist() {
        val files = get8DFolder().listFiles { f ->
            f.isFile && (f.name.endsWith(".m4a") || f.name.endsWith(".wav") || f.name.endsWith(".mp3"))
        }?.sortedWith(compareBy({ !it.name.startsWith("Demo_360") }, { it.lastModified() })) ?: emptyList()

        playlist.clear()
        playlist.addAll(files)
        val totalBytes = playlist.sumOf { it.length() }
        val mb = String.format(Locale.US, "%.1f", totalBytes / (1024.0 * 1024.0))
        tvSubInfo.text = "• ${playlist.size} Songs • $mb MB"

        wheelView.songs = playlist.toList()
        wheelView.playingIndex = currentIndex
        wheelView.isPlayingCurrent = try { mp?.isPlaying == true } catch (_: Exception) { false }
        if (playlist.isNotEmpty() && currentIndex !in playlist.indices) {
            tvSongTitle.text = "${playlist[0].nameWithoutExtension} (360° 8D)"
        }
    }

    private fun playAtIndex(idx: Int) {
        if (idx !in playlist.indices) return
        val file = playlist[idx]
        try { mp?.stop(); mp?.release() } catch (_: Exception) {}
        mp = null

        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                isLooping = this@MainActivity.isLooping
                prepare()
                start()
                setOnCompletionListener {
                    if (!this@MainActivity.isLooping && playlist.isNotEmpty()) {
                        val next = (idx + 1) % playlist.size
                        playAtIndex(next)
                    }
                }
            }
            mp = player
            currentIndex = idx
            tvSongTitle.text = "${file.nameWithoutExtension} (360° 8D)"
            btnPlayPause.text = "❚❚"
            wheelView.playingIndex = idx
            wheelView.isPlayingCurrent = true
            wheelView.focusIndex(idx)
            startBgService(file.nameWithoutExtension)
        } catch (_: Exception) {
            Toast.makeText(this, "Could not play audio", Toast.LENGTH_SHORT).show()
        }
    }

    private fun togglePlayPause() {
        val player = mp
        if (player == null) {
            if (playlist.isNotEmpty()) playAtIndex(if (currentIndex in playlist.indices) currentIndex else 0)
            return
        }
        try {
            if (player.isPlaying) {
                player.pause()
                btnPlayPause.text = "▶"
                wheelView.isPlayingCurrent = false
            } else {
                player.start()
                btnPlayPause.text = "❚❚"
                wheelView.isPlayingCurrent = true
            }
        } catch (_: Exception) {}
    }

    private fun confirmDeleteCurrent() {
        if (currentIndex !in playlist.indices) {
            Toast.makeText(this, "Select a song first", Toast.LENGTH_SHORT).show()
            return
        }
        val target = playlist[currentIndex]
        AlertDialog.Builder(this)
            .setTitle("Delete 8D Song?")
            .setMessage("Remove '${target.nameWithoutExtension}' from playlist?")
            .setPositiveButton("Delete") { _, _ ->
                try { mp?.stop(); mp?.release() } catch (_: Exception) {}
                mp = null
                target.delete()
                currentIndex = -1
                tvTimeCur.text = "00:00"; tvTimeTot.text = "00:00"; seekSong.progress = 0
                btnPlayPause.text = "▶"
                refreshPlaylist()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun formatMs(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
    }

    private fun getCleanSongName(uri: Uri): String {
        var name = ""
        try {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: ""
            }
        } catch (_: Exception) {}
        if (name.isEmpty()) name = uri.lastPathSegment?.substringAfterLast("/") ?: "Song_${System.currentTimeMillis()}"
        return name.substringBeforeLast(".").replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "Song_8D" }
    }

    private fun convertUris(uris: List<Uri>) {
        cancel = false
        isConverting = true
        btnConvertCard.invalidate(); btnStopCard.invalidate()
        progBox.visibility = View.VISIBLE; progBar.progress = 0; tvPct.text = "0%"

        Thread {
            val folder = get8DFolder()
            var addedCount = 0
            for ((idx, uri) in uris.withIndex()) {
                if (cancel) break
                val baseName = getCleanSongName(uri)
                var outFile = File(folder, "$baseName (8D).m4a")
                var copyNum = 2
                while (outFile.exists()) { outFile = File(folder, "$baseName (8D $copyNum).m4a"); copyNum++ }

                reset8DEngine()
                runOnUiThread {
                    tvSt.text = "• Converting (${idx + 1}/${uris.size}): $baseName"
                    progBar.progress = 0; tvPct.text = "0%"
                }

                val ok = AudioCompressor.convertUriDirectToM4a(
                    ctx = this,
                    uri = uri,
                    outM4aFile = outFile,
                    isCancelled = { cancel },
                    onProgress = { pct ->
                        runOnUiThread {
                            progBar.progress = pct
                            tvPct.text = "$pct%"
                        }
                    },
                    onChunkReady = { chunk, len -> processChunkInRam(chunk, len) }
                )

                if (ok && !cancel && outFile.exists() && outFile.length() > 1024) {
                    addedCount++
                    runOnUiThread { refreshPlaylist() }
                } else {
                    outFile.delete()
                }
            }

            runOnUiThread {
                isConverting = false
                btnConvertCard.invalidate(); btnStopCard.invalidate()
                progBox.visibility = View.GONE
                val wasPlaying = try { mp?.isPlaying == true } catch (_: Exception) { false }
                val hadNoSong = (mp == null)
                refreshPlaylist()
                when {
                    cancel -> tvSt.text = "• Stopped"
                    addedCount > 0 -> {
                        Toast.makeText(this@MainActivity, "$addedCount 8D song(s) added!", Toast.LENGTH_SHORT).show()
                        if (!wasPlaying && hadNoSong) playAtIndex(playlist.size - addedCount)
                    }
                    else -> Toast.makeText(this@MainActivity, AudioCompressor.lastError.ifEmpty { "Conversion failed" }, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun convertOnlineUrl(songTitle: String, streamUrl: String) {
        if (isConverting) {
            Toast.makeText(this, "Wait for current conversion to finish", Toast.LENGTH_SHORT).show()
            return
        }
        switchTab(0)
        cancel = false
        isConverting = true
        btnConvertCard.invalidate(); btnStopCard.invalidate()
        progBox.visibility = View.VISIBLE; progBar.progress = 0; tvPct.text = "0%"

        Thread {
            val folder = get8DFolder()
            val baseName = songTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "Online_Song" }
            var outFile = File(folder, "$baseName (8D).m4a")
            var copyNum = 2
            while (outFile.exists()) { outFile = File(folder, "$baseName (8D $copyNum).m4a"); copyNum++ }

            reset8DEngine()
            runOnUiThread {
                tvSt.text = "• Converting Online: $baseName"
                progBar.progress = 0; tvPct.text = "0%"
            }

            val ok = AudioCompressor.convertUrlDirectToM4a(
                streamUrl = streamUrl,
                outM4aFile = outFile,
                isCancelled = { cancel },
                onProgress = { pct ->
                    runOnUiThread {
                        progBar.progress = pct
                        tvPct.text = "$pct%"
                    }
                },
                onChunkReady = { chunk, len -> processChunkInRam(chunk, len) }
            )

            val added = (ok && !cancel && outFile.exists() && outFile.length() > 1024)
            if (!added) outFile.delete()

            runOnUiThread {
                isConverting = false
                btnConvertCard.invalidate(); btnStopCard.invalidate()
                progBox.visibility = View.GONE
                val wasPlaying = try { mp?.isPlaying == true } catch (_: Exception) { false }
                val hadNoSong = (mp == null)
                refreshPlaylist()
                if (added) {
                    Toast.makeText(this@MainActivity, "Online 8D song added!", Toast.LENGTH_SHORT).show()
                    if (!wasPlaying && hadNoSong) playAtIndex(playlist.size - 1)
                } else if (cancel) {
                    tvSt.text = "• Stopped"
                } else {
                    Toast.makeText(this@MainActivity, AudioCompressor.lastError.ifEmpty { "Online conversion failed" }, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun startBgService(songName: String) {
        val i = Intent(this, AudioService::class.java).putExtra("song", songName)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(progressUpdater)
        try { mp?.stop(); mp?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
