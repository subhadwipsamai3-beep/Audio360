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
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.*
import android.widget.*
import java.io.File
import java.util.Locale

class MainActivity : Activity() {
    private external fun reset8DEngine()
    private external fun processChunkInRam(chunk: ByteArray, byteLen: Int): Boolean
    private external fun requestStop()

    companion object { init { System.loadLibrary("audio360") } }

    private var cancel = false
    private lateinit var tvSt: TextView
    private lateinit var tvPct: TextView
    private lateinit var progBar: ProgressBar
    private lateinit var progBox: LinearLayout
    private lateinit var bConv: Button
    private lateinit var bStop: Button

    private var activeTab = 0
    private lateinit var wheelView: WheelPlaylistView
    private lateinit var onlineView: OnlineSectionView
    private lateinit var tabSliderView: View

    private lateinit var playerCard: LinearLayout
    private lateinit var tvSongTitle: TextView
    private lateinit var tvTimeCur: TextView
    private lateinit var tvTimeTot: TextView
    private lateinit var seekSong: SeekBar
    private lateinit var btnPrev: TextView
    private lateinit var btnPlayPause: TextView
    private lateinit var btnNext: TextView

    private val playlist = mutableListOf<File>()
    private var currentIndex = -1
    private var mp: MediaPlayer? = null
    private var isSeeking = false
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
            setPadding(44, 52, 44, 34)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B0F1A"), Color.parseColor("#111827"), Color.parseColor("#090D16"))
            )
        }

        val title = TextView(this).apply {
            text = "Audio360"
            textSize = 31f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 22)
        }

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        bConv = Button(this).apply {
            text = "Convert Audio"
            setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#0284C7"))).apply {
                cornerRadius = 60f; setStroke(2, Color.parseColor("#38BDF8"))
            }
            layoutParams = LinearLayout.LayoutParams(0, 128, 1.35f).apply { rightMargin = 14 }
            setOnClickListener {
                SmartSongPicker.show(this@MainActivity) { chosenUris ->
                    if (chosenUris.isNotEmpty()) convertUris(chosenUris)
                }
            }
        }

        bStop = Button(this).apply {
            text = "Stop"
            setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            isEnabled = false; alpha = 0.42f
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#DC2626"), Color.parseColor("#991B1B"))).apply {
                cornerRadius = 60f; setStroke(2, Color.parseColor("#F87171"))
            }
            layoutParams = LinearLayout.LayoutParams(0, 128, 0.75f).apply { leftMargin = 14 }
            setOnClickListener {
                cancel = true; requestStop()
                tvSt.text = "• Stopping safely..."
            }
        }
        btnRow.addView(bConv); btnRow.addView(bStop)

        progBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(16, 18, 16, 6)
        }
        val progTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tvSt = TextView(this).apply {
            text = "• Ready"; textSize = 12.5f; setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        tvPct = TextView(this).apply {
            text = "0%"; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
        }
        progTop.addView(tvSt); progTop.addView(tvPct)

        progBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0
            layoutParams = LinearLayout.LayoutParams(-1, 14).apply { topMargin = 8 }
        }
        progBox.addView(progTop); progBox.addView(progBar)

        tabSliderView = object : View(this) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = 31f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            var downX = 0f

            override fun onTouchEvent(ev: MotionEvent): Boolean {
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { downX = ev.x; return true }
                    MotionEvent.ACTION_UP -> {
                        val dx = ev.x - downX
                        if (kotlin.math.abs(dx) > 45f) switchTab(if (dx < 0) 1 else 0)
                        else switchTab(if (ev.x < width / 2f) 0 else 1)
                        return true
                    }
                }
                return super.onTouchEvent(ev)
            }

            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#14192D")
                c.drawRoundRect(RectF(0f, 0f, w, h), h / 2f, h / 2f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.parseColor("#2A3454")
                c.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), h / 2f, h / 2f, p)

                val half = w / 2f
                val pillRect = if (activeTab == 0) RectF(6f, 6f, half - 4f, h - 6f) else RectF(half + 4f, 6f, w - 6f, h - 6f)
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#1D4ED8")
                c.drawRoundRect(pillRect, (h - 12f) / 2f, (h - 12f) / 2f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.parseColor("#60A5FA")
                c.drawRoundRect(pillRect, (h - 12f) / 2f, (h - 12f) / 2f, p)

                tp.color = if (activeTab == 0) Color.WHITE else Color.parseColor("#94A3B8")
                c.drawText("Offline", half / 2f, h / 2f + 11f, tp)
                tp.color = if (activeTab == 1) Color.WHITE else Color.parseColor("#94A3B8")
                c.drawText("Online", half + half / 2f, h / 2f + 11f, tp)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-1, 96).apply { topMargin = 24; bottomMargin = 10 }
        }

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 6; bottomMargin = 12 }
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

        playerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 24, 34, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#14192D"))
                cornerRadius = 52f
                setStroke(2, Color.parseColor("#2A3454"))
            }
        }

        val topPlayerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        tvSongTitle = TextView(this).apply {
            text = "Tap a converted song to play"
            textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val btnDelete = TextView(this).apply {
            text = "Delete"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FCA5A5"))
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply { setColor(Color.parseColor("#3F151D")); cornerRadius = 30f; setStroke(1, Color.parseColor("#F87171")) }
            setOnClickListener { confirmDeleteCurrent() }
        }
        topPlayerRow.addView(tvSongTitle); topPlayerRow.addView(btnDelete)

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 14, 0, 10)
        }
        tvTimeCur = TextView(this).apply { text = "00:00"; textSize = 11.5f; setTextColor(Color.parseColor("#94A3B8")) }
        seekSong = SeekBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 10; rightMargin = 10 }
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
        tvTimeTot = TextView(this).apply { text = "00:00"; textSize = 11.5f; setTextColor(Color.parseColor("#94A3B8")) }
        timeRow.addView(tvTimeCur); timeRow.addView(seekSong); timeRow.addView(tvTimeTot)

        val ctrlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, 6, 0, 2)
        }
        btnPrev = TextView(this).apply {
            text = "|◀"; textSize = 21f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(126, 98)
            setOnClickListener {
                if (playlist.isNotEmpty()) {
                    val prev = if (currentIndex <= 0) playlist.size - 1 else currentIndex - 1
                    playAtIndex(prev)
                }
            }
        }
        btnPlayPause = TextView(this).apply {
            text = "▶"; textSize = 23f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Color.parseColor("#1D4ED8")); setStroke(2, Color.parseColor("#60A5FA"))
            }
            layoutParams = LinearLayout.LayoutParams(114, 114).apply { leftMargin = 34; rightMargin = 34 }
            setOnClickListener { togglePlayPause() }
        }
        btnNext = TextView(this).apply {
            text = "▶|"; textSize = 21f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(126, 98)
            setOnClickListener {
                if (playlist.isNotEmpty()) {
                    val next = if (currentIndex + 1 >= playlist.size) 0 else currentIndex + 1
                    playAtIndex(next)
                }
            }
        }
        ctrlRow.addView(btnPrev); ctrlRow.addView(btnPlayPause); ctrlRow.addView(btnNext)

        playerCard.addView(topPlayerRow); playerCard.addView(timeRow); playerCard.addView(ctrlRow)

        root.addView(title); root.addView(btnRow); root.addView(progBox); root.addView(tabSliderView); root.addView(contentFrame); root.addView(playerCard)
        setContentView(root)

        recoverLegacySongsAndDemo()
        refreshPlaylist()
        uiHandler.post(progressUpdater)
    }

    private fun switchTab(tab: Int) {
        if (activeTab == tab) return
        activeTab = tab
        tabSliderView.invalidate()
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

    // Recover songs from legacy folders ("8D_Songs") + bundled demo song if any
    private fun recoverLegacySongsAndDemo() {
        val targetDir = get8DFolder()
        val legacyDirs = listOf(File(filesDir, "8D_Songs"), File(filesDir, "8D_Output"))
        for (oldDir in legacyDirs) {
            if (oldDir.exists() && oldDir.isDirectory) {
                oldDir.listFiles()?.forEach { f ->
                    if (f.isFile && (f.name.endsWith(".m4a") || f.name.endsWith(".wav") || f.name.endsWith(".mp3"))) {
                        val dest = File(targetDir, f.name)
                        if (!dest.exists()) {
                            try { f.copyTo(dest, overwrite = false) } catch (_: Exception) {}
                        }
                    }
                }
            }
        }
        // Check if a bundled demo raw resource exists
        val rawId = resources.getIdentifier("demo_song", "raw", packageName)
        if (rawId != 0 && (targetDir.listFiles()?.isEmpty() != false)) {
            val demoOut = File(targetDir, "Demo Song (8D).m4a")
            if (!demoOut.exists()) {
                Thread {
                    reset8DEngine()
                    val demoUri = Uri.parse("android.resource://$packageName/$rawId")
                    val ok = AudioCompressor.convertUriDirectToM4a(
                        ctx = this,
                        uri = demoUri,
                        outM4aFile = demoOut,
                        isCancelled = { false },
                        onProgress = {},
                        onChunkReady = { chunk, len -> processChunkInRam(chunk, len) }
                    )
                    if (ok && demoOut.exists()) {
                        runOnUiThread { refreshPlaylist() }
                    } else {
                        demoOut.delete()
                    }
                }.start()
            }
        }
    }

    private fun refreshPlaylist() {
        val files = get8DFolder().listFiles { f ->
            f.isFile && (f.name.endsWith(".m4a") || f.name.endsWith(".wav") || f.name.endsWith(".mp3"))
        }?.sortedBy { it.lastModified() } ?: emptyList()
        playlist.clear()
        playlist.addAll(files)
        wheelView.songs = playlist.toList()
        wheelView.playingIndex = currentIndex
        wheelView.isPlayingCurrent = try { mp?.isPlaying == true } catch (_: Exception) { false }
    }

    private fun playAtIndex(idx: Int) {
        if (idx !in playlist.indices) return
        val file = playlist[idx]
        try { mp?.stop(); mp?.release() } catch (_: Exception) {}
        mp = null

        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
                setOnCompletionListener {
                    if (playlist.isNotEmpty()) {
                        val next = (idx + 1) % playlist.size
                        playAtIndex(next)
                    }
                }
            }
            mp = player
            currentIndex = idx
            tvSongTitle.text = file.nameWithoutExtension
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
            Toast.makeText(this, "No song selected", Toast.LENGTH_SHORT).show()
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
                tvSongTitle.text = "Tap a converted song to play"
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
        bConv.isEnabled = false; bConv.alpha = 0.45f; bStop.isEnabled = true; bStop.alpha = 1f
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
                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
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
        if (!bConv.isEnabled) {
            Toast.makeText(this, "Wait for current conversion to finish", Toast.LENGTH_SHORT).show()
            return
        }
        switchTab(0)
        cancel = false
        bConv.isEnabled = false; bConv.alpha = 0.45f; bStop.isEnabled = true; bStop.alpha = 1f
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
                bConv.isEnabled = true; bConv.alpha = 1f; bStop.isEnabled = false; bStop.alpha = 0.42f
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
