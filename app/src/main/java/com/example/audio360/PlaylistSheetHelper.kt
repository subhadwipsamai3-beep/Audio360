package com.example.audio360

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import java.io.File

object PlaylistSheetHelper {
    fun showSettingsDialog(ctx: Context, onOpenPlaylist: () -> Unit, onPlaylistChanged: () -> Unit) {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 45, 50, 45)
            setBackgroundColor(Color.parseColor("#14192D"))
        }
        val title = TextView(ctx).apply {
            text = "8D Playlist & Storage"
            textSize = 19f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
        }
        val storageInfo = TextView(ctx).apply {
            text = "Storage Used: ${PlaylistManager.getStorageUsedText(ctx)}"
            textSize = 14f; setTextColor(Color.parseColor("#38BDF8")); setPadding(0, 14, 0, 34)
        }
        val btnOpen = Button(ctx).apply {
            text = "Open Playlist"
            setTextColor(Color.WHITE); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 24f }
        }
        val btnClearAll = Button(ctx).apply {
            text = "Delete Whole Playlist"
            setTextColor(Color.WHITE); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#991B1B")); cornerRadius = 24f }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 22 }
        }

        box.addView(title); box.addView(storageInfo); box.addView(btnOpen); box.addView(btnClearAll)
        val dlg = AlertDialog.Builder(ctx).setView(box).create()

        btnOpen.setOnClickListener { dlg.dismiss(); onOpenPlaylist() }
        btnClearAll.setOnClickListener {
            PlaylistManager.deleteWholePlaylist(ctx)
            onPlaylistChanged()
            Toast.makeText(ctx, "Whole playlist deleted!", Toast.LENGTH_SHORT).show()
            dlg.dismiss()
        }
        dlg.show()
    }

    fun showMiniPlaylistDialog(ctx: Context, onPlaySong: (Int) -> Unit, onPlaylistChanged: () -> Unit) {
        val songs = PlaylistManager.getAllSongs(ctx)
        val selected = mutableSetOf<File>()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#14192D"))
            setPadding(40, 36, 40, 36)
        }
        val header = TextView(ctx).apply {
            text = "Playlist (${PlaylistManager.getStorageUsedText(ctx)})"
            textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, 20)
        }
        val scroll = ScrollView(ctx).apply { layoutParams = LinearLayout.LayoutParams(-1, 520) }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        val actionRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; visibility = View.GONE; setPadding(0, 20, 0, 0)
        }
        val btnDownSel = Button(ctx).apply {
            text = "Download Selected"; setTextColor(Color.WHITE); isAllCaps = false; textSize = 12.5f
            background = GradientDrawable().apply { setColor(Color.parseColor("#065F46")); cornerRadius = 20f }
            layoutParams = LinearLayout.LayoutParams(0, 110, 1f).apply { rightMargin = 12 }
        }
        val btnDelSel = Button(ctx).apply {
            text = "Delete Selected"; setTextColor(Color.WHITE); isAllCaps = false; textSize = 12.5f
            background = GradientDrawable().apply { setColor(Color.parseColor("#991B1B")); cornerRadius = 20f }
            layoutParams = LinearLayout.LayoutParams(0, 110, 1f)
        }
        actionRow.addView(btnDownSel); actionRow.addView(btnDelSel)

        val dlg = AlertDialog.Builder(ctx).setView(root).create()

        if (songs.isEmpty()) {
            listCol.addView(TextView(ctx).apply { text = "Playlist is empty"; setTextColor(Color.GRAY); setPadding(0, 40, 0, 40) })
        } else {
            songs.forEachIndexed { index, file ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(16, 18, 16, 18)
                }
                val cb = CheckBox(ctx).apply {
                    setOnCheckedChangeListener { _, isChecked ->
                        if (isChecked) selected.add(file) else selected.remove(file)
                        actionRow.visibility = if (selected.isNotEmpty()) View.VISIBLE else View.GONE
                    }
                }
                val tv = TextView(ctx).apply {
                    text = file.nameWithoutExtension
                    textSize = 14f; setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 14 }
                    setOnClickListener { dlg.dismiss(); onPlaySong(index) }
                }
                row.addView(cb); row.addView(tv)
                listCol.addView(row)
            }
        }

        btnDownSel.setOnClickListener {
            var count = 0
            selected.forEach { f -> if (IslandHelper.saveToDownloads(ctx, f, f.nameWithoutExtension)) count++ }
            Toast.makeText(ctx, "$count songs saved to Downloads!", Toast.LENGTH_SHORT).show()
            dlg.dismiss()
        }
        btnDelSel.setOnClickListener {
            selected.forEach { it.delete() }
            onPlaylistChanged()
            Toast.makeText(ctx, "${selected.size} songs deleted!", Toast.LENGTH_SHORT).show()
            dlg.dismiss()
        }

        scroll.addView(listCol)
        root.addView(header); root.addView(scroll); root.addView(actionRow)
        dlg.show()
    }
}
