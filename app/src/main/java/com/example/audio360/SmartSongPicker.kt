package com.example.audio360

import android.app.Activity
import android.app.Dialog
import android.content.ContentUris
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.*
import android.widget.*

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
        val dlgH = (dm.heightPixels * 0.80).toInt()

        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 34, 34, 30)
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 13, 19, 36))
                cornerRadius = 46f
                setStroke(2, Color.argb(150, 56, 189, 248))
            }
        }

        val topRow = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tvTitle = TextView(act).apply {
            text = "Select Songs"
            textSize = 19.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        var strictFilter = true
        val btnFilter = TextView(act).apply {
            text = "Filter Memes: ON"
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            setPadding(20, 11, 20, 11)
            background = GradientDrawable().apply { setColor(Color.argb(70, 56, 189, 248)); cornerRadius = 32f; setStroke(1, Color.parseColor("#38BDF8")) }
        }
        val btnBrowseSys = TextView(act).apply {
            text = "Folder"
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            setPadding(20, 11, 20, 11)
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 32f }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = 10 }
            setOnClickListener {
                dlg.dismiss()
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }
                act.startActivityForResult(Intent.createChooser(intent, "Select Audio(s)"), 101)
            }
        }
        topRow.addView(tvTitle); topRow.addView(btnFilter); topRow.addView(btnBrowseSys)

        val searchBox = EditText(act).apply {
            hint = "Search song in Downloads & Music..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14.5f; isSingleLine = true
            setPadding(30, 20, 30, 20)
            background = GradientDrawable().apply { setColor(Color.argb(145, 30, 41, 59)); cornerRadius = 36f; setStroke(1, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20; bottomMargin = 14 }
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
            layoutParams = LinearLayout.LayoutParams(-1, 122).apply { topMargin = 18 }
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
                    setPadding(14, 22, 14, 22)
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
                if (strictFilter) {
                    val fLow = it.folderTag.lowercase()
                    if (fLow.contains("notification") || fLow.contains("ringtone") || fLow.contains("alarm") || fLow.contains("voice")) continue
                    if (it.durationMs in 1..59999L) continue
                    if (it.sizeBytes in 1..1_200_000L) continue
                }
                if (q.isNotEmpty() && !it.title.lowercase().contains(q)) continue
                filteredItems.add(it)
            }
            tvCountInfo.text = "Showing ${filteredItems.size} songs"
            adapter.notifyDataSetChanged()
        }

        btnFilter.setOnClickListener {
            strictFilter = !strictFilter
            btnFilter.text = if (strictFilter) "Filter Memes: ON" else "Filter Memes: OFF"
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

            // 1. Scan MediaStore.Files (Finds downloaded .mp3/.m4a in Downloads folder on Vivo/Android 11+)
            try {
                val filesUri = MediaStore.Files.getContentUri("external")
                val cols = mutableListOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.TITLE,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.MIME_TYPE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cols.add(MediaStore.Files.FileColumns.RELATIVE_PATH)
                    cols.add(MediaStore.Audio.Media.DURATION)
                }

                val selection = "${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'audio/%'"
                act.contentResolver.query(
                    filesUri,
                    cols.toTypedArray(),
                    selection,
                    null,
                    "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                )?.use { cur ->
                    val idCol = cur.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val dispCol = cur.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val titleCol = cur.getColumnIndex(MediaStore.Files.FileColumns.TITLE)
                    val sizeCol = cur.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                    val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cur.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH) else -1
                    val durCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cur.getColumnIndex(MediaStore.Audio.Media.DURATION) else -1

                    while (cur.moveToNext()) {
                        val id = cur.getLong(idCol)
                        val disp = if (dispCol >= 0) (cur.getString(dispCol) ?: "") else ""
                        val rawTitle = if (titleCol >= 0) (cur.getString(titleCol) ?: "") else ""
                        val cleanName = if (disp.isNotEmpty()) disp.substringBeforeLast(".") else rawTitle.ifEmpty { "Unknown Audio" }
                        if (!seenNames.add(cleanName.lowercase())) continue
                        val sz = if (sizeCol >= 0) cur.getLong(sizeCol) else 0L
                        val dur = if (durCol >= 0) cur.getLong(durCol) else 0L
                        val relPath = if (pathCol >= 0) (cur.getString(pathCol) ?: "") else ""
                        val folderName = relPath.trimEnd('/').substringAfterLast('/').ifEmpty { "Downloads" }
                        val itemUri = ContentUris.withAppendedId(filesUri, id)
                        temp.add(AudioItem(itemUri, cleanName, folderName, dur, sz))
                    }
                }
            } catch (_: Exception) {}

            // 2. Also Scan MediaStore.Audio.Media as backup
            try {
                val cols = mutableListOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cols.add(MediaStore.Audio.Media.RELATIVE_PATH)
                act.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    cols.toTypedArray(),
                    null,
                    null,
                    "${MediaStore.Audio.Media.DATE_ADDED} DESC"
                )?.use { cur ->
                    val idCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val dispCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val titleCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val durCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val sizeCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cur.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH) else -1

                    while (cur.moveToNext()) {
                        val id = cur.getLong(idCol)
                        val disp = cur.getString(dispCol) ?: ""
                        val rawTitle = cur.getString(titleCol) ?: ""
                        val cleanName = if (disp.isNotEmpty()) disp.substringBeforeLast(".") else rawTitle.ifEmpty { "Unknown Audio" }
                        if (!seenNames.add(cleanName.lowercase())) continue
                        val dur = cur.getLong(durCol)
                        val sz = cur.getLong(sizeCol)
                        val relPath = if (pathCol >= 0) (cur.getString(pathCol) ?: "") else ""
                        val folderName = relPath.trimEnd('/').substringAfterLast('/').ifEmpty { "Music" }
                        val itemUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        temp.add(AudioItem(itemUri, cleanName, folderName, dur, sz))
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
