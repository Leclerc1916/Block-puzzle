package fr.tuneshelf.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import org.mozilla.geckoview.MediaSession as GeckoMediaSession

class PlaybackKeepAliveService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var platformSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "TuneShelf::BackgroundPlayback"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }

        platformSession = MediaSession(this, "TuneShelf").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    geckoSession?.play()
                    publishState(PlaybackState.STATE_PLAYING)
                }
                override fun onPause() {
                    geckoSession?.pause()
                    publishState(PlaybackState.STATE_PAUSED)
                }
                override fun onStop() {
                    geckoSession?.stop()
                    publishState(PlaybackState.STATE_STOPPED)
                }
                override fun onSkipToNext() { geckoSession?.nextTrack() }
                override fun onSkipToPrevious() { geckoSession?.previousTrack() }
                override fun onSeekTo(pos: Long) { geckoSession?.seekTo(pos / 1000.0, false) }
            })
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                            PlaybackState.ACTION_SEEK_TO
                    )
                    .setState(PlaybackState.STATE_NONE, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                    .build()
            )
            isActive = true
        }
        platformSessionRef = platformSession

        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Lecture musicale", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("TuneShelf")
            .setContentText("Lecture YouTube Music")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setStyle(Notification.MediaStyle().setMediaSession(platformSession?.sessionToken))
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        geckoSession = null
        platformSessionRef = null
        platformSession?.isActive = false
        platformSession?.release()
        platformSession = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun publishState(state: Int) {
        platformSession?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO
                )
                .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
    }

    companion object {
        private const val CHANNEL_ID = "tuneshelf_playback"
        private const val NOTIFICATION_ID = 4102
        @Volatile private var geckoSession: GeckoMediaSession? = null
        @Volatile private var platformSessionRef: MediaSession? = null

        fun attachGeckoSession(session: GeckoMediaSession?) {
            geckoSession = session
            if (session != null) {
                platformSessionRef?.isActive = true
            }
        }

        fun notifyPlaybackPlaying() {
            setPlaybackState(PlaybackState.STATE_PLAYING)
        }

        fun notifyPlaybackPaused() {
            setPlaybackState(PlaybackState.STATE_PAUSED)
        }

        fun notifyPlaybackStopped() {
            setPlaybackState(PlaybackState.STATE_STOPPED)
        }

        private fun setPlaybackState(state: Int) {
            platformSessionRef?.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                            PlaybackState.ACTION_SEEK_TO
                    )
                    .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                    .build()
            )
        }
    }
}
