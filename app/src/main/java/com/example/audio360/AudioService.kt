package com.example.audio360

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.os.*
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle

class AudioService : Service() {
    companion object {
        var session: MediaSessionCompat? = null
        var onToggleAction: (() -> Unit)? = null
        var onNextAction: (() -> Unit)? = null
        var onPrevAction: (() -> Unit)? = null
        var onStopAction: (() -> Unit)? = null
        var onSeekAction: ((Long) -> Unit)? = null

        fun startOrUpdate(ctx: Context, title: String, playing: Boolean, dur: Long, pos: Long) {
            val intent = Intent(ctx, AudioService::class.java).apply {
                putExtra("title", title); putExtra("playing", playing); putExtra("dur", dur); putExtra("pos", pos)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(intent) else ctx.startService(intent)
        }

        fun stopService(ctx: Context) { ctx.stopService(Intent(ctx, AudioService::class.java)) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ACT_TOGGLE" -> { onToggleAction?.invoke(); return START_NOT_STICKY }
            "ACT_NEXT" -> { onNextAction?.invoke(); return START_NOT_STICKY }
            "ACT_PREV" -> { onPrevAction?.invoke(); return START_NOT_STICKY }
        }

        val title = intent?.getStringExtra("title") ?: "360° Spatial 8D"
        val playing = intent?.getBooleanExtra("playing", false) ?: false
        val dur = intent?.getLongExtra("dur", 0L) ?: 0L
        val pos = intent?.getLongExtra("pos", 0L) ?: 0L

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel("audio360_live", "8D Spatial Player", NotificationManager.IMPORTANCE_LOW))
        }

        if (session == null) {
            session = MediaSessionCompat(this, "Audio360Live").apply {
                setCallback(object : MediaSessionCompat.Callback() {
                    override fun onPlay() { onToggleAction?.invoke() }
                    override fun onPause() { onToggleAction?.invoke() }
                    override fun onSkipToNext() { onNextAction?.invoke() }
                    override fun onSkipToPrevious() { onPrevAction?.invoke() }
                    override fun onStop() { onStopAction?.invoke() }
                    override fun onSeekTo(p: Long) { onSeekAction?.invoke(p) }
                })
                isActive = true
            }
        }

        val art = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        session?.setMetadata(MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "360° Spatial 8D")
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur).build())

        val st = if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        session?.setPlaybackState(PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP or PlaybackStateCompat.ACTION_SEEK_TO)
            .setState(st, pos, 1f).build())

        val prevPi = PendingIntent.getService(this, 1, Intent(this, AudioService::class.java).apply { action = "ACT_PREV" }, PendingIntent.FLAG_IMMUTABLE)
        val togPi = PendingIntent.getService(this, 2, Intent(this, AudioService::class.java).apply { action = "ACT_TOGGLE" }, PendingIntent.FLAG_IMMUTABLE)
        val nextPi = PendingIntent.getService(this, 3, Intent(this, AudioService::class.java).apply { action = "ACT_NEXT" }, PendingIntent.FLAG_IMMUTABLE)
        val openPi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val iconRes = if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play

        val notif = NotificationCompat.Builder(this, "audio360_live")
            .setSmallIcon(R.mipmap.ic_launcher).setLargeIcon(art)
            .setContentTitle(title).setContentText("360° Spatial 8D Audio")
            .setContentIntent(openPi).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Prev", prevPi)
            .addAction(iconRes, if (playing) "Pause" else "Play", togPi)
            .addAction(android.R.drawable.ic_media_next, "Next", nextPi)
            .setOngoing(playing)
            .setStyle(MediaStyle().setMediaSession(session!!.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(808, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(808, notif)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) { onStopAction?.invoke(); stopSelf(); super.onTaskRemoved(rootIntent) }
    override fun onDestroy() { session?.release(); session = null; super.onDestroy() }
    override fun onBind(intent: Intent?) = null
}
