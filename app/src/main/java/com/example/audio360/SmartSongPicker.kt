package com.example.audio360

import android.app.Activity
import android.app.Dialog
import android.content.ContentUris
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.*
import android.widget.*
import java.io.File

object SmartSongPicker {
    data class AudioItem(
        val uri: Uri,
        val title: String,
        val folderTag: String,
        val durationMs: Long,
        val sizeBytes: Long,
        var selected: Boolean = false
    )

    fun show(act: Activity, onSongsChosen: (List<Uri>) -> Unit) {
        val dlg = Dialog(act)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val dm = act.resources.displayMetrics
        val dlgW = (dm.widthPixels * 0.95).toInt()
        val dlgH = (dm.heightPixels * 0.78).toInt()

        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 36, 34, 32)
            background = GradientDrawable().apply {
                setColor(Color.argb(236, 13, 19, 36))
                cornerRadius = 46f
                setStroke(2, Color.argb(150, 56, 189, 248))
            }
        }

        val topRow = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tvTitle = TextView(act).apply {
            text = "Select Songs"
            textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        var hideShort = true
        val btnFilter = TextView(act).apply {
            text = "Filter Short: ON"
            textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            setPadding(22, 12, 22, 12)
            background = GradientDrawable().apply { setColor(Color.argb(70, 56, 189, 248)); cornerRadius = 32f; setStroke(1, Color.parseColor("#38BDF8")) }
        }
        topRow.addView(tvTitle); topRow.addView(btnFilter)

        val searchBox = EditText(act).apply {
            hint = "Search song in Downloads & Music..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14.5f; isSingleLine = true
            setPadding(30, 22, 30, 22)
            background = GradientDrawable().apply { setColor(Color.argb(145, 30, 41, 59)); cornerRadius = 36f; setStroke(1, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 22; bottomMargin = 18 }
        }

        val tvCountInfo = TextView(act).apply {
            text = "Scanning Downloads & Music..."
            textSize = 12f; setTextColor(Color.parseColor("#94A3B8"))
            setPadding(8, 0, 8, 10)
        }

        val listView = ListView(act).apply {
            divider = ColorDrawable(Color.argb(80, 148, 163, 184))
            dividerHeight = 2
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }

        val btnConvert = Button(act).apply {
            text = "Convert Selected (0)"
            setTextColor(Color.WHITE); textSize = 15.5f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#BE185D")); cornerRadius = 54f; setStroke(2, Color.parseColor("#F43F5E")) }
            layoutParams = LinearLayout.LayoutParams(-1, 124).apply { topMargin = 20 }
        }

        val allItems = mutableListOf<AudioItem>()
        val filteredItems = mutableListOf<AudioItem>()

        fun updateBtnCount() {
            val count = allItems.count { it.selected }
            btnConvert.text = "Convert Selected ($count)"
        }

        val adapter = object : BaseAdapter() {
            override fun getCount() = filteredItems.size
            override fun getItem(p: Int) = filteredItems[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
                val item = filteredItems[pos]
                val row = LinearLayout(act).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(14, 24, 14, 24)
                    setBackgroundColor(if (item.selected) Color.argb(60, 56, 189, 248) else Color.TRANSPARENT)
                }
                val infoCol = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                val tName = TextView(act).apply {
                    text = item.title; textSize = 15f; setTypeface(null, Typeface.BOLD)
                    setTextColor(if (item.selected) Color.parseColor("#38BDF8") else Color.WHITE)
                    isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
                }
                val mins = (item.durationMs / 1000) / 60
                val secs = (item.durationMs / 1000) % 60
                val mb = String.format("%.1f MB", item.sizeBytes / (1024.0 * 1024.0))
                val durStr = if (item.durationMs > 0) String.format("%02d:%02d • ", mins, secs) else ""
                val tSub = TextView(act).apply {
                    text = "$durStr$mb • ${item.folderTag}"
                    textSize = 12f; setTextColor(Color.parseColor("#94A3B8"))
                    isSingleLine = true; ellipsize = TextUtils.TruncateAt.END; setPadding(0, 6, 0, 0)
                }
                infoCol.addView(tName); infoCol.addView(tSub)

                val checkDot = TextView(act).apply {
                    text = if (item.selected) "✓" else ""
                    gravity = Gravity.CENTER; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(60, 60).apply { leftMargin = 16 }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (item.selected) Color.parseColor("#38BDF8") else Color.argb(65, 51, 65, 85))
                        setStroke(2, if (item.selected) Color.parseColor("#38BDF8") else Color.parseColor("#64748B"))
                    }
                }

                row.addView(infoCol); row.addView(checkDot)
                row.setOnClickListener {
                    item.selected = !item.selected
                    notifyDataSetChanged()
                    updateBtnCount()
                }
                return row
            }
        }
        listView.adapter = adapter

        fun applyFilter() {
            val q = searchBox.text.toString().trim().lowercase()
            filteredItems.clear()
            for (it in allItems) {
                if (hideShort) {
                    if (it.durationMs in 1..44999L) continue
                    if (it.sizeBytes < 700_000L) continue
                }
                if (q.isNotEmpty() && !it.title.lowercase().contains(q)) continue
                filteredItems.add(it)
            }
            tvCountInfo.text = "Showing ${filteredItems.size} songs"
            adapter.notifyDataSetChanged()
        }

        btnFilter.setOnClickListener {
            hideShort = !hideShort
            btnFilter.text = if (hideShort) "Filter Short: ON" else "Filter Short: OFF"
            applyFilter()
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { applyFilter() }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnConvert.setOnClickListener {
            val chosen = allItems.filter { it.selected }.map { it.uri }
            if (chosen.isEmpty()) Toast.makeText(act, "Select at least 1 song", Toast.LENGTH_SHORT).show()
            else { dlg.dismiss(); onSongsChosen(chosen) }
        }

        root.addView(topRow); root.addView(searchBox); root.addView(tvCountInfo); root.addView(listView); root.addView(btnConvert)
        dlg.setContentView(root)
        dlg.window?.setLayout(dlgW, dlgH)
        dlg.show()

        Thread {
            val temp = mutableListOf<AudioItem>()
            val seenNames = HashSet<String>()
            val audioExts = setOf("mp3", "m4a", "wav", "aac", "flac", "ogg")

            // 1. Scan Direct Downloads Folder first (where user's songs live)
            try {
                val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (dlDir != null && dlDir.exists()) {
                    dlDir.walkTopDown().maxDepth(3).forEach { f ->
                        if (f.isFile && audioExts.contains(f.extension.lowercase())) {
                            val cleanName = f.nameWithoutExtension
                            if (seenNames.add(cleanName.lowercase())) {
                                temp.add(AudioItem(Uri.fromFile(f), cleanName, "Downloads", 0L, f.length()))
                            }
                        }
                    }
                }
            } catch (_: Exception) {}

            // 2. Scan MediaStore.Downloads (Android 10+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val dlCols = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.SIZE)
                    act.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, dlCols, null, null, "${MediaStore.Downloads.DATE_ADDED} DESC")?.use { cur ->
                        val idCol = cur.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                        val dispCol = cur.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                        val szCol = cur.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                        while (cur.moveToNext()) {
                            val disp = cur.getString(dispCol) ?: continue
                            val ext = disp.substringAfterLast(".", "").lowercase()
                            if (!audioExts.contains(ext)) continue
                            val cleanName = disp.substringBeforeLast(".")
                            if (seenNames.add(cleanName.lowercase())) {
                                val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(idCol))
                                temp.add(AudioItem(uri, cleanName, "Downloads", 0L, cur.getLong(szCol)))
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            // 3. Scan MediaStore.Audio.Media (Music & other folders)
            try {
                val cols = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE
                )
                act.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, null, null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { cur ->
                    val idCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val dispCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val titleCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val durCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    while (cur.moveToNext()) {
                        val disp = cur.getString(dispCol) ?: ""
                        val rawTitle = cur.getString(titleCol) ?: ""
                        val cleanName = if (disp.isNotEmpty()) disp.substringBeforeLast(".") else rawTitle.ifEmpty { "Unknown Audio" }
                        if (seenNames.add(cleanName.lowercase())) {
                            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cur.getLong(idCol))
                            temp.add(AudioItem(uri, cleanName, "Music Library", cur.getLong(durCol), cur.getLong(sizeCol)))
                        }
                    }
                }
            } catch (_: Exception) {}

            act.runOnUiThread {
                allItems.clear()
                allItems.addAll(temp)
                applyFilter()
            }
        }.start()
    }
}
