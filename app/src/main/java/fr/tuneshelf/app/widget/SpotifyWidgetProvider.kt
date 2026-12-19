package fr.tuneshelf.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import android.widget.Toast
import fr.tuneshelf.app.R
import fr.tuneshelf.app.spotify.SpotifyWebViewActivity
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date

class SpotifyWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        updateAsync(context, ids)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH_ONE -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) updateAsync(context, intArrayOf(id))
            }
            ACTION_REFRESH_ALL -> {
                val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(
                    ComponentName(context, SpotifyWidgetProvider::class.java)
                )
                updateAsync(context, ids)
            }
            ACTION_CONTROL -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val command = intent.getStringExtra(EXTRA_CONTROL).orEmpty()
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID && command.isNotBlank()) {
                    controlAsync(context, id, command)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    private fun updateAsync(context: Context, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        Thread {
            try {
                ids.forEach { id ->
                    try {
                        updateOne(context.applicationContext, id)
                    } catch (exception: Exception) {
                        showMessage(
                            context.applicationContext,
                            id,
                            exception.message ?: "Impossible d'actualiser les données Spotify."
                        )
                    }
                }
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun controlAsync(context: Context, widgetId: Int, command: String) {
        val pending = goAsync()
        Thread {
            var refreshAfterCommand = false
            try {
                SpotifyApiClient.controlPlayback(context.applicationContext, command)
                refreshAfterCommand = true
            } catch (exception: Exception) {
                val message = exception.message ?: "Spotify n'a pas accepté cette commande."
                showMessage(context.applicationContext, widgetId, message)
                Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
            } finally {
                pending.finish()
                if (refreshAfterCommand) updateAsync(context.applicationContext, intArrayOf(widgetId))
            }
        }.start()
    }

    private fun updateOne(context: Context, widgetId: Int) {
        val config = WidgetConfigStore.load(context, widgetId)
        if (!SpotifyTokenStore.isConnected(context)) {
            showMessage(context, widgetId, "Connecte ton compte Spotify dans les paramètres du widget.")
            return
        }

        val data = SpotifyApiClient.fetchSnapshot(context, config)
        val views = RemoteViews(context.packageName, R.layout.widget_spotify)
        val accent = config.accentColor()
        views.setInt(R.id.widget_brand, "setTextColor", accent)
        views.setInt(R.id.widget_status, "setTextColor", accent)
        views.setInt(R.id.widget_accent, "setBackgroundColor", accent)
        views.setTextViewText(R.id.widget_account, data.accountName ?: "Spotify")
        views.setTextViewText(R.id.widget_track_title, data.trackTitle ?: "Données Spotify")
        views.setTextViewText(R.id.widget_track_artist, data.trackArtist ?: "Actualise pour récupérer les informations")
        views.setTextViewText(R.id.widget_status, data.trackStatus ?: "SYNCHRONISÉ")
        views.setTextViewText(R.id.widget_play_pause, if (data.isPlaying) "Ⅱ" else "▶")
        views.setProgressBar(R.id.widget_progress, 1000, data.progress, false)
        views.setTextViewText(R.id.widget_progress_text, data.progressText)
        views.setTextViewText(
            R.id.widget_details,
            if (data.details.isEmpty()) "Active des sections dans les paramètres du widget."
            else data.details.joinToString("  •  ")
        )
        views.setTextViewText(
            R.id.widget_updated,
            "Mis à jour à " + android.text.format.DateFormat.getTimeFormat(context).format(Date())
        )
        views.setImageViewResource(R.id.widget_cover, android.R.drawable.ic_media_play)
        val cover = downloadCover(data.coverUrl)
        if (cover != null) views.setImageViewBitmap(R.id.widget_cover, cover)
        attachButtons(context, views, widgetId)
        AppWidgetManager.getInstance(context).updateAppWidget(widgetId, views)
    }

    private fun showMessage(context: Context, widgetId: Int, message: String) {
        val config = WidgetConfigStore.load(context, widgetId)
        val views = RemoteViews(context.packageName, R.layout.widget_spotify)
        views.setInt(R.id.widget_brand, "setTextColor", config.accentColor())
        views.setInt(R.id.widget_status, "setTextColor", config.accentColor())
        views.setInt(R.id.widget_accent, "setBackgroundColor", config.accentColor())
        views.setTextViewText(R.id.widget_account, "Spotify")
        views.setTextViewText(R.id.widget_track_title, "TuneShelf")
        views.setTextViewText(R.id.widget_track_artist, message)
        views.setTextViewText(R.id.widget_status, "EN ATTENTE")
        views.setTextViewText(R.id.widget_play_pause, "▶")
        views.setTextViewText(R.id.widget_details, "Ouvre les paramètres pour connecter ton compte.")
        views.setTextViewText(R.id.widget_updated, "")
        views.setProgressBar(R.id.widget_progress, 1000, 0, false)
        views.setTextViewText(R.id.widget_progress_text, "")
        views.setImageViewResource(R.id.widget_cover, android.R.drawable.ic_media_play)
        attachButtons(context, views, widgetId)
        AppWidgetManager.getInstance(context).updateAppWidget(widgetId, views)
    }

    private fun attachButtons(context: Context, views: RemoteViews, widgetId: Int) {
        views.setOnClickPendingIntent(
            R.id.widget_refresh,
            broadcastPending(context, widgetId, REQUEST_REFRESH, ACTION_REFRESH_ONE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_previous,
            controlPending(context, widgetId, REQUEST_PREVIOUS, "previous")
        )
        views.setOnClickPendingIntent(
            R.id.widget_play_pause,
            controlPending(context, widgetId, REQUEST_TOGGLE, "toggle")
        )
        views.setOnClickPendingIntent(
            R.id.widget_next,
            controlPending(context, widgetId, REQUEST_NEXT, "next")
        )

        val settingsIntent = Intent(context, SpotifyWidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        val settingsPending = PendingIntent.getActivity(
            context, widgetId * 10 + REQUEST_SETTINGS, settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_settings, settingsPending)

        val openIntent = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
            ?: Intent(context, SpotifyWebViewActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context, widgetId * 10 + REQUEST_OPEN, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_open, openPending)
        views.setOnClickPendingIntent(R.id.widget_cover, openPending)
        views.setOnClickPendingIntent(R.id.widget_track_title, openPending)
    }

    private fun broadcastPending(
        context: Context,
        widgetId: Int,
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, SpotifyWidgetProvider::class.java)
            .setAction(action)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        return PendingIntent.getBroadcast(
            context, widgetId * 10 + requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun controlPending(
        context: Context,
        widgetId: Int,
        requestCode: Int,
        command: String
    ): PendingIntent {
        val intent = Intent(context, SpotifyWidgetProvider::class.java)
            .setAction(ACTION_CONTROL)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .putExtra(EXTRA_CONTROL, command)
        return PendingIntent.getBroadcast(
            context, widgetId * 10 + requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun downloadCover(url: String?): android.graphics.Bitmap? {
        if (url.isNullOrBlank() || !url.startsWith("https://")) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        private const val ACTION_REFRESH_ONE = "fr.tuneshelf.app.widget.REFRESH_ONE"
        private const val ACTION_REFRESH_ALL = "fr.tuneshelf.app.widget.REFRESH_ALL"
        private const val ACTION_CONTROL = "fr.tuneshelf.app.widget.CONTROL"
        private const val EXTRA_CONTROL = "widget_control"

        private const val REQUEST_REFRESH = 1
        private const val REQUEST_PREVIOUS = 2
        private const val REQUEST_TOGGLE = 3
        private const val REQUEST_NEXT = 4
        private const val REQUEST_SETTINGS = 5
        private const val REQUEST_OPEN = 6

        fun requestRefresh(context: Context) {
            context.sendBroadcast(
                Intent(context, SpotifyWidgetProvider::class.java).setAction(ACTION_REFRESH_ALL)
            )
        }
    }
}
