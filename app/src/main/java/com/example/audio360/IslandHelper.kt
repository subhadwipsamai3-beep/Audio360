package com.example.audio360

import android.app.*
import android.content.*
import android.media.*
import android.media.session.*
import android.net.Uri
import android.os.*
import android.provider.*
import java.io.*

object IslandHelper {
    private var mediaSession: MediaSession? = null

    fun getSongName(ctx: Context, uri: Uri): String {
        var name = "Spatial_8D_Audio"
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) name = c.getString(idx).substringBeforeLast(".")
        }
        return name
    }

    fun saveToDownloads(ctx: Context, wav: File, title: String): Boolean {
        return try {
            val fName = "${title}_360_8D.wav"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fName)
                    put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val u = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return false
                ctx.contentResolver.openOutputStream(u)?.use { out -> FileInputStream(wav).use { it.copyTo(out) } }
                true
            } else {
                val dest = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), fName)
                FileInputStream(wav).use { i -> FileOutputStream(dest).use { o -> i.copyTo(o) } }
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    fun updateOriginIsland(ctx: Context, title: String, playing: Boolean, dur: Long, pos: Long, onToggle: () -> Unit) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel("audio360_ch", "8D Playback", NotificationManager.IMPORTANCE_LOW))
        }
        if (mediaSession == null) {
            mediaSession = MediaSession(ctx, "Audio360Session").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() { onToggle() }
                    override fun onPause() { onToggle() }
                })
                isActive = true
            }
        }
        mediaSession?.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, "360° Spatial 8D").putLong(MediaMetadata.METADATA_KEY_DURATION, dur).build())
        val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        mediaSession?.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE).setState(state, pos, 1f).build())

        val nb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(ctx, "audio360_ch") else Notification.Builder(ctx)
        nb.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText("360° Spatial 8D Audio").setOngoing(playing)
            .setStyle(Notification.MediaStyle().setMediaSession(mediaSession!!.sessionToken))
        nm.notify(808, nb.build())
    }

    fun clearIsland(ctx: Context) {
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(808)
        mediaSession?.release(); mediaSession = null
    }
}
