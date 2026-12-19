package fr.tuneshelf.spotifywidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import fr.tuneshelf.spotifywidget.R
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
                    } catch (_: Exception) {
                        showMessage(context.applicationContext, id, "Impossible d'actualiser les données Spotify.")
                    }
                }
            } finally {
                pending.finish()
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
        views.setProgressBar(R.id.widget_progress, 1000, data.progress, false)
        views.setTextViewText(R.id.widget_progress_text, data.progressText)
        views.setTextViewText(
            R.id.widget_details,
            if (data.details.isEmpty()) "Active des sections dans les paramètres du widget."
            else data.details.joinToString("\n")
        )
        views.setTextViewText(R.id.widget_updated, "Mis à jour à " + android.text.format.DateFormat.getTimeFormat(context).format(Date()))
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
        views.setTextViewText(R.id.widget_track_title, "Spotify Widget")
        views.setTextViewText(R.id.widget_track_artist, message)
        views.setTextViewText(R.id.widget_status, "EN ATTENTE")
        views.setTextViewText(R.id.widget_details, "Appuie sur Paramètres pour connecter ton compte et choisir les données affichées.")
        views.setTextViewText(R.id.widget_updated, "")
        views.setProgressBar(R.id.widget_progress, 1000, 0, false)
        views.setTextViewText(R.id.widget_progress_text, "")
        views.setImageViewResource(R.id.widget_cover, android.R.drawable.ic_media_play)
        attachButtons(context, views, widgetId)
        AppWidgetManager.getInstance(context).updateAppWidget(widgetId, views)
    }

    private fun attachButtons(context: Context, views: RemoteViews, widgetId: Int) {
        val refreshIntent = Intent(context, SpotifyWidgetProvider::class.java)
            .setAction(ACTION_REFRESH_ONE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        val refreshPending = PendingIntent.getBroadcast(
            context, widgetId * 10 + 1, refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_refresh, refreshPending)

        val settingsIntent = Intent(context, SpotifyWidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        val settingsPending = PendingIntent.getActivity(
            context, widgetId * 10 + 2, settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_settings, settingsPending)

        val openIntent = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/"))
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val openPending = PendingIntent.getActivity(
            context, widgetId * 10 + 3, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_open, openPending)
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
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
        private const val ACTION_REFRESH_ONE = "fr.tuneshelf.spotifywidget.widget.REFRESH_ONE"
        private const val ACTION_REFRESH_ALL = "fr.tuneshelf.spotifywidget.widget.REFRESH_ALL"

        fun requestRefresh(context: Context) {
            context.sendBroadcast(Intent(context, SpotifyWidgetProvider::class.java).setAction(ACTION_REFRESH_ALL))
        }
    }
}
