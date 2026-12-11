package com.example.audio360

import android.content.Context
import java.io.File

object PlaylistManager {
    fun getPlaylistDir(ctx: Context): File {
        val dir = File(ctx.filesDir, "Playlist8D")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getAllSongs(ctx: Context): List<File> {
        return getPlaylistDir(ctx).listFiles()?.filter { it.extension == "wav" }?.sortedBy { it.lastModified() } ?: emptyList()
    }

    fun addSongToPlaylist(ctx: Context, tempWav: File, songTitle: String): File {
        val safeName = songTitle.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().ifEmpty { "Spatial_8D" }
        var dest = File(getPlaylistDir(ctx), "${safeName}.wav")
        var count = 1
        while (dest.exists()) {
            dest = File(getPlaylistDir(ctx), "${safeName}_$count.wav")
            count++
        }
        tempWav.copyTo(dest, overwrite = true)
        tempWav.delete()
        return dest
    }

    fun getStorageUsedText(ctx: Context): String {
        val songs = getAllSongs(ctx)
        val totalBytes = songs.sumOf { it.length() }
        val mb = totalBytes / (1024.0 * 1024.0)
        val sizeStr = if (mb >= 1024.0) String.format("%.2f GB", mb / 1024.0) else String.format("%.1f MB", mb)
        return "${songs.size} Songs • $sizeStr"
    }

    fun deleteWholePlaylist(ctx: Context) {
        getAllSongs(ctx).forEach { it.delete() }
    }
}
