package org.sonora.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat

/**
 * Android system media session + persistent media notification.
 * The Sonora Rust engine remains the playback owner; callbacks bridge system controls to it.
 */
class SonoraMediaService : Service() {
    private var session: MediaSessionCompat? = null
    private var title: String = "Sonora"
    private var artist: String = "Reproduciendo música"
    private var cover: String? = null
    private var playing: Boolean = false
    private var duration: Long = 0L
    private var position: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createChannel()
        session = MediaSessionCompat(this, "SonoraMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { playing = true; callbacks?.play?.invoke(); refreshNotification() }
                override fun onPause() { playing = false; callbacks?.pause?.invoke(); refreshNotification() }
                override fun onSkipToNext() { callbacks?.next?.invoke() }
                override fun onSkipToPrevious() { callbacks?.previous?.invoke() }
                override fun onStop() { callbacks?.stop?.invoke(); stopPlaybackNotification() }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> { playing = true; callbacks?.play?.invoke() }
            ACTION_PAUSE -> { playing = false; callbacks?.pause?.invoke() }
            ACTION_NEXT -> callbacks?.next?.invoke()
            ACTION_PREVIOUS -> callbacks?.previous?.invoke()
            ACTION_STOP -> { callbacks?.stop?.invoke(); stopPlaybackNotification(); return START_NOT_STICKY }
            ACTION_UPDATE, null -> {
                title = intent?.getStringExtra(EXTRA_TITLE) ?: title
                artist = intent?.getStringExtra(EXTRA_ARTIST) ?: artist
                cover = intent?.getStringExtra(EXTRA_COVER)
                playing = intent?.getBooleanExtra(EXTRA_PLAYING, playing) ?: playing
                duration = intent?.getLongExtra(EXTRA_DURATION, duration) ?: duration
                position = intent?.getLongExtra(EXTRA_POSITION, position) ?: position
            }
        }
        refreshNotification()
        return START_STICKY
    }

    private fun refreshNotification() {
        val mediaSession = session ?: return
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration)
                .build()
        )
        val actions = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP or
            PlaybackStateCompat.ACTION_SEEK_TO
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED, position, 1f)
                .build()
        )
        val openIntent = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(openIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(android.R.drawable.ic_media_previous, "Anterior", actionIntent(ACTION_PREVIOUS, 11))
            .addAction(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "Pausar" else "Reproducir",
                actionIntent(if (playing) ACTION_PAUSE else ACTION_PLAY, 12)
            )
            .addAction(android.R.drawable.ic_media_next, "Siguiente", actionIntent(ACTION_NEXT, 13))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Detener", actionIntent(ACTION_STOP, 14))
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        val notification = builder.build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, notification)
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, SonoraMediaService::class.java).setAction(action)
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopPlaybackNotification() {
        session?.isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Reproducción de Sonora", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Controles de reproducción musical"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "sonora_playback"
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_UPDATE = "org.sonora.android.MEDIA_UPDATE"
        private const val ACTION_PLAY = "org.sonora.android.MEDIA_PLAY"
        private const val ACTION_PAUSE = "org.sonora.android.MEDIA_PAUSE"
        private const val ACTION_NEXT = "org.sonora.android.MEDIA_NEXT"
        private const val ACTION_PREVIOUS = "org.sonora.android.MEDIA_PREVIOUS"
        private const val ACTION_STOP = "org.sonora.android.MEDIA_STOP"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ARTIST = "artist"
        private const val EXTRA_COVER = "cover"
        private const val EXTRA_PLAYING = "playing"
        private const val EXTRA_DURATION = "duration"
        private const val EXTRA_POSITION = "position"

        data class Controls(
            val play: (() -> Unit)? = null,
            val pause: (() -> Unit)? = null,
            val next: (() -> Unit)? = null,
            val previous: (() -> Unit)? = null,
            val stop: (() -> Unit)? = null
        )
        @Volatile var callbacks: Controls? = null

        fun publish(context: Context, title: String, artist: String, cover: String?, playing: Boolean, duration: Long, position: Long) {
            val intent = Intent(context, SonoraMediaService::class.java).setAction(ACTION_UPDATE)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_ARTIST, artist)
                .putExtra(EXTRA_COVER, cover)
                .putExtra(EXTRA_PLAYING, playing)
                .putExtra(EXTRA_DURATION, duration)
                .putExtra(EXTRA_POSITION, position)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, SonoraMediaService::class.java).setAction(ACTION_STOP))
        }
    }
}
