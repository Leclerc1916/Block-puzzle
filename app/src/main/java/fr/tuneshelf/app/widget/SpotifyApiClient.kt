package fr.tuneshelf.app.widget

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class SpotifyWidgetSnapshot(
    val accountName: String? = null,
    val trackTitle: String? = null,
    val trackArtist: String? = null,
    val trackStatus: String? = null,
    val isPlaying: Boolean = false,
    val coverUrl: String? = null,
    val progress: Int = 0,
    val progressText: String = "",
    val details: List<String> = emptyList(),
    val pages: List<SpotifyWidgetPage> = emptyList()
)

object SpotifyApiClient {
    const val REDIRECT_URI = "tuneshelf://spotify-callback"
    private const val API_BASE = "https://api.spotify.com/v1"
    private const val TOKEN_URL = "https://accounts.spotify.com/api/token"

    fun exchangeAuthorizationCode(context: Context, code: String, verifier: String, clientId: String) {
        val response = postForm(mapOf(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to REDIRECT_URI,
            "client_id" to clientId,
            "code_verifier" to verifier
        ))
        val access = response.optString("access_token")
        if (access.isBlank()) throw IOException("Spotify n'a pas renvoyé de jeton d'accès.")
        SpotifyTokenStore.saveTokens(
            context, access,
            response.optString("refresh_token").takeIf { it.isNotBlank() },
            response.optLong("expires_in", 3600L)
        )
    }

    fun fetchSnapshot(context: Context, config: WidgetConfig): SpotifyWidgetSnapshot {
        val clientId = SpotifyTokenStore.clientId(context)
        if (clientId.isBlank()) throw IOException("Ajoute ton Client ID Spotify dans les paramètres du widget.")
        ensureFreshToken(context, clientId)

        var account: String? = null
        var title: String? = null
        var artist: String? = null
        var status: String? = null
        var isPlaying = false
        var cover: String? = null
        var progress = 0
        var progressText = ""
        val details = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val pages = mutableListOf<SpotifyWidgetPage>()

        if (config.showCurrent) {
            try {
                val response = getJson(context, "/me/player/currently-playing", clientId)
                val item = response.optJSONObject("item")
                if (item != null && item.length() > 0) {
                    title = item.optString("name", "Lecture en cours")
                    artist = artistNames(item)
                    isPlaying = response.optBoolean("is_playing", false)
                    status = if (isPlaying) "EN COURS" else "EN PAUSE"
                    cover = firstImage(item.optJSONObject("album"))
                    val duration = item.optLong("duration_ms", 0L)
                    val elapsed = response.optLong("progress_ms", 0L)
                    if (duration > 0L) {
                        progress = ((elapsed.coerceAtLeast(0L).toDouble() / duration.toDouble()) * 1000.0)
                            .toInt().coerceIn(0, 1000)
                        progressText = formatTime(elapsed) + " / " + formatTime(duration)
                    }
                    pages.add(
                        SpotifyWidgetPage(
                            "LECTURE EN COURS",
                            title ?: "Morceau en cours",
                            artist ?: "",
                            cover,
                            "Lecture actuelle sur ton compte Spotify"
                        )
                    )
                } else {
                    status = "AUCUNE LECTURE"
                    title = "Rien en lecture pour le moment"
                    artist = "Ouvre Spotify pour commencer"
                    pages.add(
                        SpotifyWidgetPage(
                            "LECTURE EN COURS",
                            title ?: "Aucune lecture",
                            artist ?: "",
                            null,
                            "Lance un titre pour voir sa pochette ici"
                        )
                    )
                }
            } catch (_: Exception) {
                errors.add("lecture")
            }
        }

        if (config.showProfile) {
            try {
                val profile = getJson(context, "/me", clientId)
                account = profile.optString("display_name", "").takeIf { it.isNotBlank() }
                if (!account.isNullOrBlank()) details.add("Compte : " + account)
            } catch (_: Exception) {
                errors.add("profil")
            }
        }

        if (config.showTopTrack) {
            try {
                val top = getJson(context, "/me/top/tracks?limit=5&time_range=medium_term", clientId)
                val items = top.optJSONArray("items")
                if (items == null || items.length() == 0) {
                    pages.add(
                        SpotifyWidgetPage(
                            "TON TOP TITRE",
                            "Pas encore de titre préféré",
                            "Spotify n'a pas assez de données pour établir ce classement.",
                            null,
                            "Classement calculé sur environ six mois"
                        )
                    )
                } else {
                    for (index in 0 until items.length()) {
                        val item = items.optJSONObject(index) ?: continue
                        val trackName = item.optString("name", "Titre inconnu")
                        val trackArtist = artistNames(item)
                        val albumCover = firstImage(item.optJSONObject("album"))
                        if (index == 0 && cover.isNullOrBlank()) cover = albumCover
                        pages.add(
                            SpotifyWidgetPage(
                                if (index == 0) "TON TITRE PRÉFÉRÉ" else "TON TOP TITRES · #${index + 1}",
                                trackName,
                                trackArtist,
                                albumCover,
                                "Tes titres les plus écoutés sur environ six mois"
                            )
                        )
                    }
                    val first = items.optJSONObject(0)
                    if (first != null) {
                        details.add(
                            "Titre préféré : " + first.optString("name", "Inconnu") +
                                if (artistNames(first).isBlank()) "" else " — " + artistNames(first)
                        )
                    }
                }
            } catch (_: Exception) {
                errors.add("tops titres")
            }
        }

        if (config.showTopArtist) {
            try {
                val top = getJson(context, "/me/top/artists?limit=5&time_range=medium_term", clientId)
                val items = top.optJSONArray("items")
                if (items == null || items.length() == 0) {
                    pages.add(
                        SpotifyWidgetPage(
                            "TON ARTISTE PRÉFÉRÉ",
                            "Pas encore de classement",
                            "Spotify n'a pas assez de données pour établir ce classement.",
                            null,
                            "Classement calculé sur environ six mois"
                        )
                    )
                } else {
                    for (index in 0 until items.length()) {
                        val item = items.optJSONObject(index) ?: continue
                        val name = item.optString("name", "Artiste inconnu")
                        val image = firstImage(item)
                        val genres = item.optJSONArray("genres")
                        val genreText = if (genres != null && genres.length() > 0) {
                            genres.optString(0)
                        } else {
                            "Artiste le plus écouté"
                        }
                        if (index == 0 && cover.isNullOrBlank()) cover = image
                        pages.add(
                            SpotifyWidgetPage(
                                if (index == 0) "TON ARTISTE PRÉFÉRÉ" else "TON TOP ARTISTES · #${index + 1}",
                                name,
                                genreText,
                                image,
                                "Tes artistes les plus écoutés sur environ six mois"
                            )
                        )
                    }
                    val first = items.optJSONObject(0)
                    if (first != null) details.add("Artiste préféré : " + first.optString("name", "Inconnu"))
                }
            } catch (_: Exception) {
                errors.add("tops artistes")
            }
        }

        if (config.showRecent) {
            try {
                val recent = getJson(context, "/me/player/recently-played?limit=5", clientId)
                val items = recent.optJSONArray("items")
                if (items == null || items.length() == 0) {
                    pages.add(
                        SpotifyWidgetPage(
                            "DERNIÈRES ÉCOUTES",
                            "Aucune écoute récente",
                            "Ton historique Spotify apparaîtra ici.",
                            null,
                            "Historique de lecture"
                        )
                    )
                } else {
                    for (index in 0 until items.length()) {
                        val entry = items.optJSONObject(index) ?: continue
                        val track = entry.optJSONObject("track") ?: continue
                        val trackName = track.optString("name", "Titre récent")
                        val trackArtist = artistNames(track)
                        val albumCover = firstImage(track.optJSONObject("album"))
                        if (index == 0 && cover.isNullOrBlank()) cover = albumCover
                        pages.add(
                            SpotifyWidgetPage(
                                "DERNIÈRE ÉCOUTE · #${index + 1}",
                                trackName,
                                trackArtist,
                                albumCover,
                                "Écouté récemment"
                            )
                        )
                    }
                    val first = items.optJSONObject(0)?.optJSONObject("track")
                    if (first != null) {
                        details.add(
                            "Dernière écoute : " + first.optString("name", "Titre récent") +
                                if (artistNames(first).isBlank()) "" else " — " + artistNames(first)
                        )
                    }
                }
            } catch (_: Exception) {
                errors.add("historique")
            }
        }

        if (config.showPlaylists) {
            try {
                val playlistResponse = getJson(context, "/me/playlists?limit=10", clientId)
                val items = playlistResponse.optJSONArray("items")
                val total = playlistResponse.optInt("total", 0)
                if (items == null || items.length() == 0) {
                    pages.add(
                        SpotifyWidgetPage(
                            "TES PLAYLISTS",
                            "Aucune playlist trouvée",
                            "Tes playlists Spotify apparaîtront ici.",
                            null,
                            "Bibliothèque Spotify"
                        )
                    )
                } else {
                    for (index in 0 until items.length()) {
                        val playlist = items.optJSONObject(index) ?: continue
                        val name = playlist.optString("name", "Playlist")
                        val owner = playlist.optJSONObject("owner")?.optString("display_name", "")
                        val trackCount = playlist.optJSONObject("tracks")?.optInt("total", 0) ?: 0
                        val image = firstImage(playlist)
                        if (cover.isNullOrBlank()) cover = image
                        pages.add(
                            SpotifyWidgetPage(
                                if (index == 0) "TES PLAYLISTS · ${total} AU TOTAL" else "PLAYLIST · #${index + 1}",
                                name,
                                if (owner.isNullOrBlank()) "$trackCount titres" else "$trackCount titres · $owner",
                                image,
                                "Ta bibliothèque Spotify"
                            )
                        )
                    }
                    details.add("Playlists : $total")
                }
            } catch (_: Exception) {
                errors.add("playlists")
            }
        }

        if (pages.isEmpty()) {
            pages.add(
                SpotifyWidgetPage(
                    "TUNESHELF",
                    "Aucune carte à afficher",
                    "Active au moins une section dans les paramètres du widget.",
                    null,
                    ""
                )
            )
        }
        if (errors.isNotEmpty()) {
            pages.add(
                SpotifyWidgetPage(
                    "DONNÉES PARTIELLES",
                    "Certaines données sont indisponibles",
                    "Vérifie les autorisations Spotify et actualise le widget.",
                    null,
                    errors.joinToString(" · ")
                )
            )
        }

        return SpotifyWidgetSnapshot(
            account, title, artist, status, isPlaying, cover, progress,
            progressText, details.take(5), pages.take(20)
        )
    }

    /**
     * Controls the Spotify app/device already playing on the user's account.
     * Spotify requires Premium for these player-control endpoints.
     */
    fun controlPlayback(context: Context, command: String) {
        val clientId = SpotifyTokenStore.clientId(context)
        if (clientId.isBlank()) throw IOException("Ajoute ton Client ID Spotify dans les paramètres du widget.")
        ensureFreshToken(context, clientId)

        when (command) {
            "previous" -> sendPlayerCommand(context, "POST", "/me/player/previous", clientId)
            "next" -> sendPlayerCommand(context, "POST", "/me/player/next", clientId)
            "toggle" -> {
                val state = getJson(context, "/me/player", clientId)
                val isPlaying = state.optBoolean("is_playing", false)
                val endpoint = if (isPlaying) "/me/player/pause" else "/me/player/play"
                sendPlayerCommand(context, "PUT", endpoint, clientId)
            }
            else -> throw IOException("Commande Spotify inconnue.")
        }
    }

    private fun sendPlayerCommand(
        context: Context,
        method: String,
        path: String,
        clientId: String,
        retry: Boolean = true
    ) {
        val token = SpotifyTokenStore.accessToken(context) ?: throw IOException("Compte Spotify non connecté.")
        val connection = (URL(API_BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer " + token)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code == 401 && retry) {
                connection.disconnect()
                refreshAccessToken(context, clientId)
                return sendPlayerCommand(context, method, path, clientId, false)
            }
            if (code !in 200..299 && code != 204) {
                val body = connection.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                val reason = when (code) {
                    403 -> "Spotify refuse la commande. Vérifie que le compte dispose de Premium."
                    404 -> "Aucun appareil Spotify actif. Lance Spotify sur un appareil, puis réessaie."
                    429 -> "Limite temporaire Spotify atteinte. Réessaie plus tard."
                    else -> "Commande Spotify refusée (" + code + "). " + errorMessage(body)
                }
                throw IOException(reason)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun ensureFreshToken(context: Context, clientId: String) {
        val token = SpotifyTokenStore.accessToken(context)
        if (token.isNullOrBlank() || SpotifyTokenStore.expiresAt(context) <= System.currentTimeMillis() + 60_000L) {
            refreshAccessToken(context, clientId)
        }
    }

    private fun refreshAccessToken(context: Context, clientId: String) {
        val refresh = SpotifyTokenStore.refreshToken(context)
            ?: throw IOException("Reconnecte ton compte Spotify pour continuer.")
        val response = try {
            postForm(mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refresh,
                "client_id" to clientId
            ))
        } catch (exception: IOException) {
            if (exception.message?.contains("invalid_grant", ignoreCase = true) == true) {
                SpotifyTokenStore.clearTokens(context)
                throw IOException(
                    "La connexion Spotify a expiré. Reconnecte ton compte dans les paramètres du widget."
                )
            }
            throw exception
        }
        val access = response.optString("access_token")
        if (access.isBlank()) throw IOException("Impossible de renouveler la connexion Spotify.")
        SpotifyTokenStore.saveTokens(
            context, access,
            response.optString("refresh_token").takeIf { it.isNotBlank() } ?: refresh,
            response.optLong("expires_in", 3600L)
        )
    }

    private fun getJson(context: Context, path: String, clientId: String, retry: Boolean = true): JSONObject {
        val token = SpotifyTokenStore.accessToken(context) ?: throw IOException("Compte Spotify non connecté.")
        val connection = (URL(API_BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer " + token)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code == 401 && retry) {
                connection.disconnect()
                refreshAccessToken(context, clientId)
                return getJson(context, path, clientId, false)
            }
            if (code == 204) return JSONObject()
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Spotify API (" + code + "). " + errorMessage(body))
            return if (body.isBlank()) JSONObject() else JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun postForm(values: Map<String, String>): JSONObject {
        val body = values.entries.joinToString("&") { encode(it.key) + "=" + encode(it.value) }
        val connection = (URL(TOKEN_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Connexion Spotify refusée (" + code + "). " + errorMessage(response))
            return JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun errorMessage(body: String): String = try {
        val json = JSONObject(body)
        val errorObject = json.optJSONObject("error")
        val errorCode = json.optString("error").takeIf {
            errorObject == null && it.isNotBlank() && it != "null"
        }
        val description = json.optString("error_description")
        when {
            errorObject != null -> errorObject.optString(
                "message", "Vérifie les autorisations de l'application Spotify."
            )
            !errorCode.isNullOrBlank() && description.isNotBlank() -> "$errorCode: $description"
            !errorCode.isNullOrBlank() -> errorCode
            description.isNotBlank() -> description
            else -> "Vérifie les autorisations de l'application Spotify."
        }
    } catch (_: Exception) {
        "Vérifie les autorisations de l'application Spotify."
    }

    private fun encode(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun artistNames(item: JSONObject): String {
        val artists = item.optJSONArray("artists") ?: return ""
        val names = (0 until artists.length()).mapNotNull { index ->
            artists.optJSONObject(index)?.optString("name")?.takeIf { it.isNotBlank() }
        }
        return names.joinToString(", ")
    }

    private fun firstImage(item: JSONObject?): String? {
        val images = item?.optJSONArray("images") ?: return null
        return images.optJSONObject(0)?.optString("url")?.takeIf { it.startsWith("https://") }
    }

    private fun formatTime(milliseconds: Long): String {
        val seconds = (milliseconds / 1000L).coerceAtLeast(0L)
        return (seconds / 60L).toString() + ":" + (seconds % 60L).toString().padStart(2, '0')
    }
}
