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

class GeckoBrowserPlaybackService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var platform: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TuneShelf::SpotifyPlayback")
            .apply { setReferenceCounted(false); acquire() }

        platform = MediaSession(this, "TuneShelf Spotify").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { gecko?.play(); setPlaying(true) }
                override fun onPause() { gecko?.pause(); setPlaying(false) }
                override fun onStop() { gecko?.stop(); setPlaying(false) }
                override fun onSkipToNext() { gecko?.nextTrack() }
                override fun onSkipToPrevious() { gecko?.previousTrack() }
                override fun onSeekTo(pos: Long) { gecko?.seekTo(pos / 1000.0, false) }
            })
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            isActive = true
        }
        platformRef = platform

        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Lecture Spotify", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 7, Intent(this, MusicBrowserActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        val notification = builder.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("TuneShelf")
            .setContentText("Lecteur Spotify prêt")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setStyle(Notification.MediaStyle().setMediaSession(platform?.sessionToken))
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        gecko = null
        platformRef = null
        platform?.isActive = false
        platform?.release()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "tuneshelf_spotify_playback"
        private const val ID = 4103
        @Volatile private var gecko: GeckoMediaSession? = null
        @Volatile private var platformRef: MediaSession? = null

        fun attach(value: GeckoMediaSession?) {
            gecko = value
            if (value != null) platformRef?.isActive = true
        }

        fun setPlaying(playing: Boolean) {
            val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            platformRef?.setPlaybackState(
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

        private fun immutableFlag() =
            if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
    }
}
