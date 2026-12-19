package fr.tuneshelf.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import fr.tuneshelf.app.R
import java.net.HttpURLConnection
import java.net.URL
import java.util.LinkedHashMap

class SpotifyWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        return SpotifyWidgetRemoteViewsFactory(applicationContext, widgetId)
    }
}

private class SpotifyWidgetRemoteViewsFactory(
    private val context: android.content.Context,
    private val widgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var pages: List<SpotifyWidgetPage> = emptyList()
    private val imageCache = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > 10
    }

    override fun onCreate() {
        pages = WidgetPageStore.load(context, widgetId)
    }

    override fun onDataSetChanged() {
        pages = WidgetPageStore.load(context, widgetId)
    }

    override fun onDestroy() {
        pages = emptyList()
        imageCache.clear()
    }

    override fun getCount(): Int = pages.size

    override fun getViewAt(position: Int): RemoteViews? {
        val page = pages.getOrNull(position) ?: return null
        val views = RemoteViews(context.packageName, R.layout.widget_spotify_page)
        views.setTextViewText(R.id.page_section, page.section)
        views.setTextViewText(R.id.page_title, page.title)
        views.setTextViewText(R.id.page_subtitle, page.subtitle)
        views.setTextViewText(R.id.page_footnote, page.footnote)
        views.setOnClickFillInIntent(R.id.page_card, Intent())
        views.setImageViewResource(R.id.page_cover, android.R.drawable.ic_media_play)

        val imageUrl = page.imageUrl
        if (!imageUrl.isNullOrBlank()) {
            val bitmap = imageCache[imageUrl] ?: downloadImage(imageUrl)?.also {
                imageCache[imageUrl] = it
            }
            if (bitmap != null) views.setImageViewBitmap(R.id.page_cover, bitmap)
        }
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun hasStableIds(): Boolean = false
    override fun getItemId(position: Int): Long = position.toLong()

    private fun downloadImage(imageUrl: String): Bitmap? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                instanceFollowRedirects = true
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
