package com.example.audio360

import android.content.*
import android.os.*
import android.provider.MediaStore
import java.io.*

object PlaylistManager {
    fun getPlaylistDir(ctx: Context): File {
        val dir = File(ctx.filesDir, "Playlist8D")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun installSampleIfFirstLaunch(ctx: Context) {
        val prefs = ctx.getSharedPreferences("audio360_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("sample_v2_installed", false)) return
        try {
            val rawId = ctx.resources.getIdentifier("sample_8d", "raw", ctx.packageName)
            if (rawId != 0) {
                val dest = File(getPlaylistDir(ctx), "Demo_360_8D_Experience.m4a")
                ctx.resources.openRawResource(rawId).use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                prefs.edit().putBoolean("sample_v2_installed", true).apply()
            }
        } catch (_: Exception) {}
    }

    fun getAllSongs(ctx: Context): List<File> {
        return getPlaylistDir(ctx).listFiles()?.filter { it.extension == "m4a" || it.extension == "wav" || it.extension == "mp3" }?.sortedBy { it.lastModified() } ?: emptyList()
    }

    fun saveSongToDownloads(ctx: Context, srcFile: File): Boolean {
        return try {
            val fName = "${srcFile.nameWithoutExtension}_360_8D.${srcFile.extension}"
            val mime = if (srcFile.extension == "m4a") "audio/mp4" else "audio/mpeg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val u = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return false
                ctx.contentResolver.openOutputStream(u)?.use { out -> FileInputStream(srcFile).use { it.copyTo(out) } }
                true
            } else {
                val dest = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fName)
                FileInputStream(srcFile).use { i -> FileOutputStream(dest).use { o -> i.copyTo(o) } }
                true
            }
        } catch (e: Exception) { false }
    }

    fun getStorageUsedText(ctx: Context): String {
        val songs = getAllSongs(ctx)
        val mb = songs.sumOf { it.length() } / (1024.0 * 1024.0)
        val sizeStr = if (mb >= 1024.0) String.format("%.2f GB", mb / 1024.0) else String.format("%.1f MB", mb)
        return "${songs.size} Songs • $sizeStr"
    }

    fun deleteWholePlaylist(ctx: Context) { getAllSongs(ctx).forEach { it.delete() } }
}
