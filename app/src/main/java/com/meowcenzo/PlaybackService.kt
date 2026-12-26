package com.meowcenzo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.support.v4.media.session.MediaSessionCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat as MediaNotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class PlaybackService : Service() {

    companion object {
        const val ACTION_START = "com.meowcenzo.action.START"
        const val ACTION_UPDATE = "com.meowcenzo.action.UPDATE"
        const val ACTION_TOGGLE = "com.meowcenzo.action.TOGGLE"
        const val ACTION_NEXT = "com.meowcenzo.action.NEXT"
        const val ACTION_PREV = "com.meowcenzo.action.PREV"
        const val ACTION_STOP = "com.meowcenzo.action.STOP"
        const val ACTION_PLAY_INDEX = "com.meowcenzo.action.PLAY_INDEX"
        const val EXTRA_INDEX = "extra_index"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_DURATION = "extra_duration"

        private const val CHANNEL_ID = "meowcenzo_playback"
        private const val NOTIFICATION_ID = 1001
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var pollJob: Job? = null

    private var title: String = "meowcenzo"
    private var artist: String = ""
    private var durationMs: Long = 0L

    private lateinit var mediaSession: MediaSession
    private lateinit var routeGuard: AudioRouteGuard

    override fun onCreate() {
        super.onCreate()
        routeGuard = AudioRouteGuard(this)
        routeGuard.start()
        createChannel()
        mediaSession = MediaSession(this, "meowcenzo").apply {
            setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() {
                        NativePlayer.resume()
                        updateNotification()
                    }

                    override fun onPause() {
                        NativePlayer.pause()
                        updateNotification()
                    }

                    override fun onSkipToNext() {
                        NativePlayer.next()
                        updateNotification()
                    }

                    override fun onSkipToPrevious() {
                        NativePlayer.previous()
                        updateNotification()
                    }

                    override fun onSeekTo(pos: Long) {
                        NativePlayer.seekTo(pos)
                        updateNotification()
                    }

                    override fun onStop() {
                        NativePlayer.stop()
                        stopPlaybackService()
                    }
                },
            )
            isActive = true
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        routeGuard.ensureFocus()
        when (intent?.action) {
            ACTION_START -> {
                title = intent.getStringExtra(EXTRA_TITLE) ?: "meowcenzo"
                artist = intent.getStringExtra(EXTRA_ARTIST) ?: ""
                durationMs = intent.getLongExtra(EXTRA_DURATION, 0L)
                startForegroundCompat()
                updateNotification()
                startPolling()
            }
            ACTION_UPDATE -> {
                title = intent.getStringExtra(EXTRA_TITLE) ?: title
                artist = intent.getStringExtra(EXTRA_ARTIST) ?: artist
                durationMs = intent.getLongExtra(EXTRA_DURATION, durationMs)
                updateNotification()
            }
            ACTION_TOGGLE -> {
                if (NativePlayer.isPlaying()) {
                    NativePlayer.pause()
                } else {
                    NativePlayer.resume()
                }
                updateNotification()
            }
            ACTION_NEXT -> {
                NativePlayer.next()
                updateNotification()
            }
            ACTION_PREV -> {
                NativePlayer.previous()
                updateNotification()
            }
            ACTION_PLAY_INDEX -> {
                val index = intent.getIntExtra(EXTRA_INDEX, -1)
                if (index >= 0) {
                    Thread {
                        NativePlayer.playIndex(index, 0L)
                        android.os.Handler(android.os.Looper.getMainLooper()).post { updateNotification() }
                    }.start()
                }
            }
            ACTION_STOP -> {
                NativePlayer.stop()
                stopPlaybackService()
            }
            else -> {
                startForegroundCompat()
                updateNotification()
                startPolling()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        try {
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
        } catch (e: Exception) {
            
            android.util.Log.e("PlaybackService", "startForeground failed", e)
        }
    }

    private fun startPolling() {
        if (pollJob != null) return
        pollJob = scope.launch {
            var lastPath: String? = null
            var lastPlaying: Boolean? = null
            var idleTicks = 0
            var lastPos = 0L
            while (isActive) {
                val active = NativePlayer.isActive()
                if (!active && !NativePlayer.isPlaying()) {
                    
                    
                    
                    idleTicks++
                    if (idleTicks >= 4) {
                        stopPlaybackService()
                        break
                    }
                    delay(500.milliseconds)
                    continue
                }
                idleTicks = 0
                val path = NativePlayer.getCurrentPath()
                val playing = NativePlayer.isPlaying()
                
                val pos = NativePlayer.getPositionMs()
                val jumped = kotlin.math.abs(pos - lastPos) > 2000L
                lastPos = pos
                if ((path != lastPath) || (playing != lastPlaying) || jumped) {
                    if (!path.isNullOrEmpty() && path != lastPath) {
                        val fileName = path.substringAfterLast('/')
                        if (fileName.isNotEmpty()) {
                            title = fileName
                        }
                    }
                    lastPath = path
                    lastPlaying = playing
                    updateNotification()
                }
                delay(500.milliseconds)
            }
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Music Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Playback controls for meowcenzo"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val isPlaying = NativePlayer.isPlaying()

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = servicePendingIntent(ACTION_PREV, 1)
        val toggleIntent = servicePendingIntent(ACTION_TOGGLE, 2)
        val nextIntent = servicePendingIntent(ACTION_NEXT, 3)
        val stopIntent = servicePendingIntent(ACTION_STOP, 4)

        val toggleIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val toggleLabel = if (isPlaying) "Pause" else "Play"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title.ifEmpty { "meowcenzo" })
            .setContentText(artist.ifEmpty { "Offline Music Player" })
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Prev", prevIntent)
            .addAction(toggleIcon, toggleLabel, toggleIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)

        val mediaStyle = MediaNotificationCompat.MediaStyle()
            .setMediaSession(MediaSessionCompat.Token.fromToken(mediaSession.sessionToken))
            .setShowActionsInCompactView(0, 1, 2)
        builder.setStyle(mediaStyle)

        return builder.build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, PlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun updateNotification() {
        val isPlaying = NativePlayer.isPlaying()
        PlayerWidget.update(this, title, artist, isPlaying, NativePlayer.getCurrentPath())
        val state = if (isPlaying) {
            PlaybackState.STATE_PLAYING
        } else {
            PlaybackState.STATE_PAUSED
        }
        val position = NativePlayer.getPositionMs()
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                            PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or
                            PlaybackState.ACTION_SKIP_TO_NEXT or
                            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                            PlaybackState.ACTION_STOP or
                            PlaybackState.ACTION_SEEK_TO
                )
                .setState(state, position, if (isPlaying) 1f else 0f)
                .build()
        )
        mediaSession.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(
                    MediaMetadata.METADATA_KEY_DURATION,
                    NativePlayer.getDurationMs().takeIf { it > 0L } ?: durationMs
                )
                .build()
        )

        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun stopPlaybackService() {
        pollJob?.cancel()
        pollJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        PlayerWidget.clear(this)
        routeGuard.stop()
        pollJob?.cancel()
        scope.cancel()
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }
}