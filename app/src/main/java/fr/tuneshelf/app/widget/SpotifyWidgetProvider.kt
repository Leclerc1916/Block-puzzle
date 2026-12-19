package fr.tuneshelf.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import android.widget.Toast
import fr.tuneshelf.app.R
import fr.tuneshelf.app.spotify.SpotifyWebViewActivity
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
            try {
                SpotifyApiClient.controlPlayback(context.applicationContext, command)
                updateOne(context.applicationContext, widgetId)
            } catch (exception: Exception) {
                val message = exception.message ?: "Spotify n'a pas accepté cette commande."
                showMessage(context.applicationContext, widgetId, message)
                Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun updateOne(context: Context, widgetId: Int) {
        if (!SpotifyTokenStore.isConnected(context)) {
            showMessage(context, widgetId, "Connecte ton compte Spotify dans les paramètres du widget.")
            return
        }

        val config = WidgetConfigStore.load(context, widgetId)
        val data = SpotifyApiClient.fetchSnapshot(context, config)
        WidgetPageStore.save(context, widgetId, data.pages)

        val views = RemoteViews(context.packageName, R.layout.widget_spotify)
        val accent = config.accentColor()
        views.setInt(R.id.widget_brand, "setTextColor", accent)
        views.setTextViewText(R.id.widget_account, data.accountName ?: "Spotify")
        views.setTextViewText(R.id.widget_status, data.trackStatus ?: "SPOTIFY")
        views.setTextViewText(R.id.widget_updated, android.text.format.DateFormat.getTimeFormat(context).format(Date()))
        views.setProgressBar(R.id.widget_progress, 1000, data.progress, false)
        views.setTextViewText(R.id.widget_progress_text, data.progressText)
        views.setInt(R.id.widget_progress, "setProgressTintList", accent)
        views.setTextViewText(R.id.widget_play_pause, if (data.isPlaying) "Ⅱ" else "▶")

        attachButtons(context, views, widgetId)
        attachCarousel(context, views, widgetId)
        val manager = AppWidgetManager.getInstance(context)
        manager.updateAppWidget(widgetId, views)
        manager.notifyAppWidgetViewDataChanged(widgetId, R.id.widget_stack)
    }

    private fun showMessage(context: Context, widgetId: Int, message: String) {
        WidgetPageStore.save(
            context,
            widgetId,
            listOf(
                SpotifyWidgetPage(
                    "TUNESHELF",
                    "Connecte ton compte Spotify",
                    message,
                    null,
                    "Ouvre les paramètres du widget pour commencer"
                )
            )
        )
        val views = RemoteViews(context.packageName, R.layout.widget_spotify)
        views.setTextViewText(R.id.widget_brand, "TUNESHELF")
        views.setTextViewText(R.id.widget_account, "Spotify")
        views.setTextViewText(R.id.widget_status, "EN ATTENTE")
        views.setTextViewText(R.id.widget_updated, "")
        views.setProgressBar(R.id.widget_progress, 1000, 0, false)
        views.setTextViewText(R.id.widget_progress_text, "")
        views.setTextViewText(R.id.widget_play_pause, "▶")
        attachButtons(context, views, widgetId)
        attachCarousel(context, views, widgetId)
        val manager = AppWidgetManager.getInstance(context)
        manager.updateAppWidget(widgetId, views)
        manager.notifyAppWidgetViewDataChanged(widgetId, R.id.widget_stack)
    }

    private fun attachCarousel(context: Context, views: RemoteViews, widgetId: Int) {
        val serviceIntent = Intent(context, SpotifyWidgetRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            data = Uri.parse("tuneshelf-widget://carousel/$widgetId")
        }
        views.setRemoteAdapter(R.id.widget_stack, serviceIntent)
        views.setEmptyView(R.id.widget_stack, R.id.widget_empty)

        val openIntent = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
            ?: Intent(context, SpotifyWebViewActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context,
            widgetId * 10 + REQUEST_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setPendingIntentTemplate(R.id.widget_stack, openPending)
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
