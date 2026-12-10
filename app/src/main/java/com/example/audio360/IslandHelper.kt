package com.example.audio360

import android.content.*
import android.media.*
import android.net.Uri
import android.os.*
import android.provider.*
import java.io.*

object IslandHelper {
    private var focusReq: AudioFocusRequest? = null
    private var lastRequestTime = 0L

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

    fun requestFocus(ctx: Context, onExternalPause: () -> Unit): Boolean {
        lastRequestTime = SystemClock.elapsedRealtime()
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            if (SystemClock.elapsedRealtime() - lastRequestTime < 600L) return@OnAudioFocusChangeListener
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                onExternalPause()
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setOnAudioFocusChangeListener(listener).build()
            am.requestAudioFocus(focusReq!!) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    fun updateOriginIsland(ctx: Context, title: String, playing: Boolean, dur: Long, pos: Long, onToggle: () -> Unit, onStop: () -> Unit) {
        AudioService.onToggleAction = onToggle
        AudioService.onStopAction = onStop
        AudioService.startOrUpdate(ctx, title, playing, dur, pos)
    }

    fun clearIsland(ctx: Context) {
        AudioService.stopService(ctx)
    }
}
