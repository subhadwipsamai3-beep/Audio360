package com.example.audio360

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.*
import android.media.*
import android.media.session.*
import android.os.*

class AudioService : Service() {
    companion object {
        var session: MediaSession? = null
        var onToggleAction: (() -> Unit)? = null
        var onStopAction: (() -> Unit)? = null

        fun startOrUpdate(ctx: Context, title: String, playing: Boolean, dur: Long, pos: Long) {
            val intent = Intent(ctx, AudioService::class.java).apply {
                putExtra("title", title); putExtra("playing", playing); putExtra("dur", dur); putExtra("pos", pos)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(intent) else ctx.startService(intent)
        }

        fun stopService(ctx: Context) { ctx.stopService(Intent(ctx, AudioService::class.java)) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "ACTION_TOGGLE") { onToggleAction?.invoke(); return START_NOT_STICKY }

        val title = intent?.getStringExtra("title") ?: "360° Spatial 8D"
        val playing = intent?.getBooleanExtra("playing", false) ?: false
        val dur = intent?.getLongExtra("dur", 0L) ?: 0L
        val pos = intent?.getLongExtra("pos", 0L) ?: 0L

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel("audio360_live", "8D Spatial Player", NotificationManager.IMPORTANCE_LOW))
        }

        if (session == null) {
            session = MediaSession(this, "Audio360Live").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() { onToggleAction?.invoke() }
                    override fun onPause() { onToggleAction?.invoke() }
                    override fun onStop() { onStopAction?.invoke() }
                })
                isActive = true
            }
        }

        val art = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        session?.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "360° Spatial 8D")
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, dur).build())

        val st = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        session?.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
            .setState(st, pos, 1f).build())

        val togglePi = PendingIntent.getService(this, 1, Intent(this, AudioService::class.java).apply { action = "ACTION_TOGGLE" }, PendingIntent.FLAG_IMMUTABLE)
        val openPi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val iconRes = if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play

        val nb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, "audio360_live") else Notification.Builder(this)
        nb.setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(art)
            .setContentTitle(title)
            .setContentText("360° Spatial 8D Audio")
            .setContentIntent(openPi)
            .addAction(Notification.Action.Builder(iconRes, if (playing) "Pause" else "Play", togglePi).build())
            .setOngoing(playing)
            .setStyle(Notification.MediaStyle().setMediaSession(session!!.sessionToken).setShowActionsInCompactView(0))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(808, nb.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(808, nb.build())
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) { onStopAction?.invoke(); stopSelf(); super.onTaskRemoved(rootIntent) }
    override fun onDestroy() { session?.release(); session = null; super.onDestroy() }
    override fun onBind(intent: Intent?) = null
}
