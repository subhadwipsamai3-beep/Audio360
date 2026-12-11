package com.example.audio360

import android.app.*
import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.view.*
import android.widget.*
import java.io.File

object PlaylistSheetHelper {
    fun confirmDeleteWholePlaylist(ctx: Context, onDeleted: () -> Unit) {
        AlertDialog.Builder(ctx)
            .setTitle("Delete Whole Playlist?")
            .setMessage("Are you sure you want to delete all converted 8D songs?")
            .setPositiveButton("Yes, Delete") { _, _ ->
                PlaylistManager.deleteWholePlaylist(ctx)
                onDeleted()
                Toast.makeText(ctx, "Whole playlist deleted!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null).show()
    }

    fun showPlaylistSheet(ctx: Context, allowMultiSelect: Boolean, onPlaySong: (Int) -> Unit, onPlaylistChanged: () -> Unit) {
        val songs = PlaylistManager.getAllSongs(ctx)
        val selected = mutableSetOf<File>()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#14192D"))
                cornerRadii = floatArrayOf(44f, 44f, 44f, 44f, 0f, 0f, 0f, 0f)
                setStroke(2, Color.parseColor("#334155"))
            }
            setPadding(42, 30, 42, 42)
        }
        val handle = View(ctx).apply {
            background = GradientDrawable().apply { setColor(Color.parseColor("#475569")); cornerRadius = 8f }
            layoutParams = LinearLayout.LayoutParams(90, 10).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 20 }
        }
        val header = TextView(ctx).apply {
            text = if (allowMultiSelect) "Manage Playlist (${PlaylistManager.getStorageUsedText(ctx)})" else "Quick Play (${songs.size} Songs)"
            textSize = 16.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, 16)
        }
        val scroll = ScrollView(ctx).apply { layoutParams = LinearLayout.LayoutParams(-1, 560) }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        val actionRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE; setPadding(0, 20, 0, 0) }
        val btnDownSel = Button(ctx).apply {
            text = "Download Selected"; setTextColor(Color.WHITE); isAllCaps = false; textSize = 13f
            background = GradientDrawable().apply { setColor(Color.parseColor("#065F46")); cornerRadius = 22f }
            layoutParams = LinearLayout.LayoutParams(0, 115, 1f).apply { rightMargin = 14 }
        }
        val btnDelSel = Button(ctx).apply {
            text = "Delete Selected"; setTextColor(Color.WHITE); isAllCaps = false; textSize = 13f
            background = GradientDrawable().apply { setColor(Color.parseColor("#991B1B")); cornerRadius = 22f }
            layoutParams = LinearLayout.LayoutParams(0, 115, 1f)
        }
        actionRow.addView(btnDownSel); actionRow.addView(btnDelSel)

        val dlg = Dialog(ctx).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE); setContentView(root)
            window?.apply { setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setGravity(Gravity.BOTTOM); setLayout(-1, -2) }
        }

        if (songs.isEmpty()) {
            listCol.addView(TextView(ctx).apply { text = "Playlist is empty"; setTextColor(Color.GRAY); setPadding(0, 40, 0, 40) })
        } else {
            songs.forEachIndexed { index, file ->
                val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(12, 18, 12, 18) }
                if (allowMultiSelect) {
                    val cb = CheckBox(ctx).apply {
                        setOnCheckedChangeListener { _, chk ->
                            if (chk) selected.add(file) else selected.remove(file)
                            actionRow.visibility = if (selected.isNotEmpty()) View.VISIBLE else View.GONE
                        }
                    }
                    row.addView(cb)
                }
                val tv = TextView(ctx).apply {
                    text = if (allowMultiSelect) file.nameWithoutExtension else "${index + 1}.  ${file.nameWithoutExtension}"
                    textSize = 14.5f; setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = if (allowMultiSelect) 14 else 6 }
                    setOnClickListener { dlg.dismiss(); onPlaySong(index) }
                }
                row.addView(tv); listCol.addView(row)
            }
        }

        btnDownSel.setOnClickListener {
            var c = 0; selected.forEach { if (PlaylistManager.saveSongToDownloads(ctx, it)) c++ }
            Toast.makeText(ctx, "$c songs saved to Downloads!", Toast.LENGTH_SHORT).show(); dlg.dismiss()
        }
        btnDelSel.setOnClickListener {
            selected.forEach { it.delete() }; onPlaylistChanged()
            Toast.makeText(ctx, "${selected.size} songs deleted!", Toast.LENGTH_SHORT).show(); dlg.dismiss()
        }

        scroll.addView(listCol); root.addView(handle); root.addView(header); root.addView(scroll)
        if (allowMultiSelect) root.addView(actionRow)
        dlg.show()
    }
}
