package com.example.audio360

import android.app.Activity
import android.app.Dialog
import android.content.ContentUris
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.MediaStore
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.*
import android.widget.*

object SmartSongPicker {
    data class AudioItem(val uri: Uri, val title: String, val artist: String, val durationMs: Long, var selected: Boolean = false)

    fun show(act: Activity, onSongsChosen: (List<Uri>) -> Unit) {
        val dlg = Dialog(act)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 34, 32, 30)
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 15, 22, 41))
                cornerRadius = 44f
                setStroke(2, Color.argb(140, 56, 189, 248))
            }
        }

        val topRow = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tvTitle = TextView(act).apply {
            text = "Select Songs"
            textSize = 18.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        var hideShort = true
        val btnFilter = TextView(act).apply {
            text = "Hide <45s: ON"
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#38BDF8"))
            setPadding(20, 10, 20, 10)
            background = GradientDrawable().apply { setColor(Color.argb(70, 56, 189, 248)); cornerRadius = 30f; setStroke(1, Color.parseColor("#38BDF8")) }
        }
        topRow.addView(tvTitle); topRow.addView(btnFilter)

        val searchBox = EditText(act).apply {
            hint = "Search song name..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14f; isSingleLine = true
            setPadding(28, 20, 28, 20)
            background = GradientDrawable().apply { setColor(Color.argb(140, 30, 41, 59)); cornerRadius = 32f; setStroke(1, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 20; bottomMargin = 16 }
        }

        val listView = ListView(act).apply {
            divider = ColorDrawable(Color.argb(75, 148, 163, 184))
            dividerHeight = 2
            layoutParams = LinearLayout.LayoutParams(-1, 680)
        }

        val btnConvert = Button(act).apply {
            text = "Convert Selected (0)"
            setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#BE185D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#F43F5E")) }
            layoutParams = LinearLayout.LayoutParams(-1, 120).apply { topMargin = 20 }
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
                    setPadding(12, 22, 12, 22)
                    setBackgroundColor(if (item.selected) Color.argb(55, 56, 189, 248) else Color.TRANSPARENT)
                }
                val infoCol = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                val tName = TextView(act).apply {
                    text = item.title; textSize = 14.5f; setTypeface(null, Typeface.BOLD)
                    setTextColor(if (item.selected) Color.parseColor("#38BDF8") else Color.WHITE)
                    isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
                }
                val mins = (item.durationMs / 1000) / 60
                val secs = (item.durationMs / 1000) % 60
                val tSub = TextView(act).apply {
                    text = String.format("%02d:%02d • %s", mins, secs, item.artist)
                    textSize = 11.5f; setTextColor(Color.parseColor("#94A3B8"))
                    isSingleLine = true; ellipsize = TextUtils.TruncateAt.END; setPadding(0, 4, 0, 0)
                }
                infoCol.addView(tName); infoCol.addView(tSub)

                val checkDot = TextView(act).apply {
                    text = if (item.selected) "✓" else ""
                    gravity = Gravity.CENTER; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(56, 56).apply { leftMargin = 16 }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (item.selected) Color.parseColor("#38BDF8") else Color.argb(60, 51, 65, 85))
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
                if (hideShort && it.durationMs < 45000L) continue
                if (q.isNotEmpty() && !it.title.lowercase().contains(q)) continue
                filteredItems.add(it)
            }
            adapter.notifyDataSetChanged()
        }

        btnFilter.setOnClickListener {
            hideShort = !hideShort
            btnFilter.text = if (hideShort) "Hide <45s: ON" else "Hide <45s: OFF"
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

        root.addView(topRow); root.addView(searchBox); root.addView(listView); root.addView(btnConvert)
        dlg.setContentView(root)
        dlg.window?.setLayout((act.resources.displayMetrics.widthPixels * 0.92).toInt(), -2)
        dlg.show()

        Thread {
            val temp = mutableListOf<AudioItem>()
            try {
                val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION)
                act.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, null, null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { cur ->
                    val idCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val durCol = cur.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    while (cur.moveToNext()) {
                        val id = cur.getLong(idCol)
                        val title = cur.getString(titleCol) ?: "Unknown Audio"
                        val artist = cur.getString(artCol) ?: "Unknown"
                        val dur = cur.getLong(durCol)
                        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        temp.add(AudioItem(uri, title, artist, dur))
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
