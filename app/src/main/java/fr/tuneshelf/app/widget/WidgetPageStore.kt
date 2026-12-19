package fr.tuneshelf.app.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SpotifyWidgetPage(
    val section: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String? = null,
    val footnote: String = ""
)

object WidgetPageStore {
    private const val PREFS = "spotify_widget_pages"

    fun save(context: Context, widgetId: Int, pages: List<SpotifyWidgetPage>) {
        val array = JSONArray()
        pages.forEach { page ->
            array.put(JSONObject().apply {
                put("section", page.section)
                put("title", page.title)
                put("subtitle", page.subtitle)
                put("imageUrl", page.imageUrl ?: JSONObject.NULL)
                put("footnote", page.footnote)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key(widgetId), array.toString())
            .apply()
    }

    fun load(context: Context, widgetId: Int): List<SpotifyWidgetPage> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(widgetId), null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                SpotifyWidgetPage(
                    section = item.optString("section", "SPOTIFY"),
                    title = title,
                    subtitle = item.optString("subtitle", ""),
                    imageUrl = item.optString("imageUrl").takeIf {
                        it.startsWith("https://")
                    },
                    footnote = item.optString("footnote", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear(context: Context, widgetId: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(key(widgetId))
            .apply()
    }

    private fun key(widgetId: Int) = "pages_" + widgetId
}
