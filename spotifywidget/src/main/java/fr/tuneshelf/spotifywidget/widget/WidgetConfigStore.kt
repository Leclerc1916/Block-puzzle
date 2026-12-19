package fr.tuneshelf.spotifywidget.widget

import android.content.Context
import android.graphics.Color

data class WidgetConfig(
    val showCurrent: Boolean = true,
    val showRecent: Boolean = true,
    val showTopTrack: Boolean = true,
    val showTopArtist: Boolean = true,
    val showPlaylists: Boolean = false,
    val showProfile: Boolean = false,
    val accent: String = "green"
) {
    fun accentColor(): Int = when (accent) {
        "blue" -> Color.rgb(82, 170, 255)
        "purple" -> Color.rgb(185, 125, 255)
        else -> Color.rgb(30, 215, 96)
    }
}

object WidgetConfigStore {
    private const val PREFS = "spotify_widget_settings"

    fun load(context: Context, widgetId: Int): WidgetConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun bool(name: String, default: Boolean) = prefs.getBoolean(key(widgetId, name), default)
        return WidgetConfig(
            showCurrent = bool("current", true),
            showRecent = bool("recent", true),
            showTopTrack = bool("top_track", true),
            showTopArtist = bool("top_artist", true),
            showPlaylists = bool("playlists", false),
            showProfile = bool("profile", false),
            accent = prefs.getString(key(widgetId, "accent"), "green") ?: "green"
        )
    }

    fun save(context: Context, widgetId: Int, config: WidgetConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(key(widgetId, "current"), config.showCurrent)
            .putBoolean(key(widgetId, "recent"), config.showRecent)
            .putBoolean(key(widgetId, "top_track"), config.showTopTrack)
            .putBoolean(key(widgetId, "top_artist"), config.showTopArtist)
            .putBoolean(key(widgetId, "playlists"), config.showPlaylists)
            .putBoolean(key(widgetId, "profile"), config.showProfile)
            .putString(key(widgetId, "accent"), config.accent)
            .apply()
    }

    private fun key(widgetId: Int, name: String) = "widget_" + widgetId + "_" + name
}
