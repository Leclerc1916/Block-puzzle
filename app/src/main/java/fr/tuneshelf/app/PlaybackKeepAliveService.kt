package fr.tuneshelf.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import java.io.File

class PlaybackKeepAliveService : Service() {
    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private var paths: Array<String> = emptyArray()
    private var titles: Array<String> = emptyArray()
    private var index = 0
    private var prepared = false
    private var repeatMode = 0 // 0 off, 1 playlist, 2 current track
    private var shuffleEnabled = false
    private val playedIndices = mutableSetOf<Int>()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        session = MediaSession(this, "TuneShelf Local Player").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { if (prepared) player?.start() else playIndex(index); publishUiState() }
                override fun onPause() { player?.pause(); publishState(PlaybackState.STATE_PAUSED); updateNotification(); publishUiState() }
                override fun onSkipToNext() { next() }
                override fun onSkipToPrevious() { previous() }
                override fun onStop() { stopPlayback() }
                override fun onSeekTo(pos: Long) { if (prepared) player?.seekTo(pos.toInt()) }
            })
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            isActive = true
        }
        startForegroundCompat(buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_QUEUE -> {
                paths = intent.getStringArrayExtra(EXTRA_PATHS) ?: emptyArray()
                titles = intent.getStringArrayExtra(EXTRA_TITLES) ?: emptyArray()
                index = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (paths.size - 1).coerceAtLeast(0))
                playedIndices.clear()
                playIndex(index)
            }
            ACTION_TOGGLE -> if (player?.isPlaying == true) {
                player?.pause(); publishState(PlaybackState.STATE_PAUSED); updateNotification(); publishUiState()
            } else if (prepared) {
                player?.start(); publishState(PlaybackState.STATE_PLAYING); updateNotification(); publishUiState()
            } else playIndex(index)
            ACTION_NEXT -> next()
            ACTION_PREVIOUS -> previous()
            ACTION_STOP -> stopPlayback()
            ACTION_CYCLE_REPEAT -> { repeatMode = (repeatMode + 1) % 3; publishUiState() }
            ACTION_TOGGLE_SHUFFLE -> { shuffleEnabled = !shuffleEnabled; publishUiState() }
            ACTION_REQUEST_STATE -> publishUiState()
        }
        return START_NOT_STICKY
    }

    private fun playIndex(position: Int) {
        if (paths.isEmpty()) return
        index = position.coerceIn(0, paths.lastIndex)
        playedIndices.add(index)
        val file = File(paths[index])
        if (!file.exists()) { next(); return }
        player?.release()
        prepared = false
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            setOnPreparedListener {
                prepared = true
                it.start()
                publishState(PlaybackState.STATE_PLAYING)
                updateNotification()
                publishUiState()
            }
            setOnCompletionListener { onTrackCompleted() }
            setOnErrorListener { _, _, _ -> next(); true }
            try {
                setDataSource(file.absolutePath)
                prepareAsync()
                publishState(PlaybackState.STATE_CONNECTING)
                updateNotification()
                publishUiState()
            } catch (_: Exception) {
                next()
            }
        }
    }

    private fun next() {
        if (paths.isEmpty()) return
        val nextIndex = if (shuffleEnabled) {
            var candidates = paths.indices.filter { it !in playedIndices }
            if (candidates.isEmpty() && repeatMode == 1) {
                playedIndices.clear()
                candidates = paths.indices.toList()
            }
            candidates.randomOrNull() ?: -1
        } else if (index + 1 < paths.size) index + 1
        else if (repeatMode == 1) 0 else -1
        if (nextIndex >= 0) playIndex(nextIndex) else stopPlayback()
    }

    private fun onTrackCompleted() {
        if (repeatMode == 2) playIndex(index) else next()
    }

    private fun previous() {
        if (paths.isEmpty()) return
        if (prepared && (player?.currentPosition ?: 0) > 3000) player?.seekTo(0)
        else playIndex((index - 1).coerceAtLeast(0))
    }

    private fun stopPlayback() {
        prepared = false
        player?.stopSafely()
        player?.release()
        player = null
        paths = emptyArray()
        titles = emptyArray()
        index = 0
        playedIndices.clear()
        publishState(PlaybackState.STATE_STOPPED)
        publishUiState()
        stopForegroundCompat()
        stopSelf()
    }

    private fun publishState(state: Int) {
        val duration = if (prepared) player?.duration?.toLong() ?: 0L else 0L
        val position = if (prepared) player?.currentPosition?.toLong() ?: 0L else 0L
        session?.setMetadata(android.media.MediaMetadata.Builder()
            .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, titles.getOrNull(index) ?: "TuneShelf")
            .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, duration).build())
        session?.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_SEEK_TO)
            .setState(state, position, if (state == PlaybackState.STATE_PLAYING) 1f else 0f)
            .build())
    }

    private fun publishUiState() {
        val state = if (player?.isPlaying == true) "Lecture en cours"
            else if (prepared) "En pause" else if (paths.isNotEmpty()) "Chargement…" else "Choisis une musique"
        sendBroadcast(Intent(ACTION_STATE).setPackage(packageName)
            .putExtra(EXTRA_NOW_TITLE, titles.getOrNull(index) ?: "Aucun morceau en cours")
            .putExtra(EXTRA_NOW_STATE, state)
            .putExtra(EXTRA_REPEAT, repeatMode)
            .putExtra(EXTRA_SHUFFLE, shuffleEnabled))
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag())
        val previous = servicePending(ACTION_PREVIOUS, 2)
        val toggle = servicePending(ACTION_TOGGLE, 3)
        val next = servicePending(ACTION_NEXT, 4)
        val playing = player?.isPlaying == true
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(titles.getOrNull(index) ?: "TuneShelf")
            .setContentText(if (playing) "Lecture en cours" else "En pause")
            .setContentIntent(open).setOngoing(playing)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Précédent", previous).build())
            .addAction(Notification.Action.Builder(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "Pause" else "Lire", toggle).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Suivant", next).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken))
            .setCategory(Notification.CATEGORY_TRANSPORT).build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Lecture musicale", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIFICATION_ID, notification)
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
            @Suppress("DEPRECATION") stopForeground(true)
        }
    }

    private fun servicePending(action: String, request: Int) = PendingIntent.getService(this, request,
        Intent(this, PlaybackKeepAliveService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag())

    private fun immutableFlag() = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0

    override fun onDestroy() {
        player?.release(); player = null
        session?.isActive = false; session?.release(); session = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun MediaPlayer.stopSafely() { try { stop() } catch (_: Exception) {} }

    companion object {
        const val ACTION_PLAY_QUEUE = "fr.tuneshelf.PLAY_QUEUE"
        const val ACTION_TOGGLE = "fr.tuneshelf.TOGGLE"
        const val ACTION_NEXT = "fr.tuneshelf.NEXT"
        const val ACTION_PREVIOUS = "fr.tuneshelf.PREVIOUS"
        const val ACTION_STOP = "fr.tuneshelf.STOP"
        const val ACTION_CYCLE_REPEAT = "fr.tuneshelf.CYCLE_REPEAT"
        const val ACTION_TOGGLE_SHUFFLE = "fr.tuneshelf.TOGGLE_SHUFFLE"
        const val ACTION_REQUEST_STATE = "fr.tuneshelf.REQUEST_STATE"
        const val ACTION_STATE = "fr.tuneshelf.PLAYER_STATE"
        const val EXTRA_NOW_TITLE = "now_title"
        const val EXTRA_NOW_STATE = "now_state"
        const val EXTRA_REPEAT = "repeat_mode"
        const val EXTRA_SHUFFLE = "shuffle_enabled"
        const val EXTRA_PATHS = "paths"
        const val EXTRA_TITLES = "titles"
        const val EXTRA_INDEX = "index"
        private const val CHANNEL = "tuneshelf_local_playback"
        private const val NOTIFICATION_ID = 4102
    }
}
