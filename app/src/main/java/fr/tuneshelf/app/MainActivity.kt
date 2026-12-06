package fr.tuneshelf.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.net.http.SslError
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

private data class MusicLink(val title: String, val url: String)

class MainActivity : Activity() {
    private val playlists = linkedMapOf<String, MutableList<MusicLink>>()
    private var selected = "À écouter"
    private lateinit var playlistBar: LinearLayout
    private lateinit var tracksView: LinearLayout
    private lateinit var search: EditText
    private var browserView: GeckoView? = null
    private var browserSession: GeckoSession? = null
    private var canBrowserGoBack = false
    private var browserAddress: TextView? = null
    private var browserVisible = false
    private val prefs by lazy { getSharedPreferences("library", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 16, 20)
        window.navigationBarColor = Color.rgb(15, 16, 20)
        load()
        if (playlists.isEmpty()) playlists["À écouter"] = mutableListOf()
        if (!playlists.containsKey(selected)) selected = playlists.keys.first()
        drawScreen()
        receiveShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShare(intent)
    }

    // GeckoView désactive normalement une session lorsque sa vue n'est plus visible.
    // On la réactive après le passage de l'activité en arrière-plan pour laisser
    // le moteur web poursuivre une lecture déjà démarrée.
    override fun onStop() {
        super.onStop()
        if (browserVisible) {
            browserSession?.setActive(true)
            browserSession?.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        }
    }

    override fun onStart() {
        super.onStart()
        if (browserVisible) {
            browserSession?.setActive(true)
            browserSession?.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        }
    }

    private fun drawScreen() {
        browserVisible = false
        browserView?.releaseSession()
        browserView = null
        stopService(Intent(this, PlaybackKeepAliveService::class.java))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(12))
            setBackgroundColor(Color.rgb(15, 16, 20))
        }
        root.addView(label("TUNESHELF", 12, Color.rgb(44, 211, 125), true))
        root.addView(label("Ta musique.\nTes playlists.", 30, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(label("Retrouve tes liens YouTube Music au même endroit.", 14, 0xFFA4A8B2.toInt()))

        search = EditText(this).apply {
            hint = "Rechercher un titre ou un artiste"
            setHintTextColor(0xFF9195A0.toInt())
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(14), 0, dp(14), 0)
            background = rounded(0xFF22242B.toInt(), 14)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEARCH) { searchMusic(); true } else false
            }
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(22) })
        root.addView(actionButton("Rechercher sur YouTube Music") { searchMusic() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(actionButton("Ouvrir YouTube Music") { showBrowser(MUSIC_HOME) },
            LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })

        val playlistHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(24), 0, dp(10))
        }
        playlistHeader.addView(label("MES PLAYLISTS", 12, 0xFFA4A8B2.toInt(), true),
            LinearLayout.LayoutParams(0, -2, 1f))
        playlistHeader.addView(chip("+ Créer") { createPlaylist() })
        root.addView(playlistHeader)
        playlistBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(playlistBar)

        val songsHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(22), 0, dp(10))
        }
        songsHeader.addView(label("MORCEAUX ENREGISTRÉS", 12, 0xFFA4A8B2.toInt(), true),
            LinearLayout.LayoutParams(0, -2, 1f))
        songsHeader.addView(chip("+ Ajouter") { addTrackDialog(null, null) })
        root.addView(songsHeader)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        tracksView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(18))
        }
        scroll.addView(tracksView)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(label("La lecture et les téléchargements restent gérés par YouTube Music.",
            11, 0xFF7B7F8A.toInt()).apply { setPadding(0, dp(8), 0, 0) })
        setContentView(root)
        renderPlaylists()
        renderTracks()
    }

    private fun showBrowser(url: String) {
        if (!isAllowedNavigation(url)) {
            Toast.makeText(this, "Ce navigateur est réservé à YouTube Music.", Toast.LENGTH_SHORT).show()
            return
        }
        browserVisible = true
        val serviceIntent = Intent(this, PlaybackKeepAliveService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
        else startService(serviceIntent)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(8))
            setBackgroundColor(Color.rgb(15, 16, 20))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(chip("‹") {
            if (canBrowserGoBack) browserSession?.goBack() else drawScreen()
        })
        header.addView(chip("↻") { browserSession?.reload() }.apply {
            setPadding(dp(14), dp(9), dp(14), dp(9))
            contentDescription = "Actualiser"
        }, LinearLayout.LayoutParams(-2, dp(42)).apply { leftMargin = dp(8) })
        header.addView(label("YouTube Music", 16, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(chip("Accueil") { drawScreen() })
        root.addView(header)
        browserAddress = label("music.youtube.com", 11, 0xFF8F949E.toInt()).apply {
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        root.addView(browserAddress)

        val runtime = geckoRuntime ?: run {
            // Protection intégrée de GeckoView : bloque les catégories connues
            // de traqueurs publicitaires, analytiques et sociaux.
            // On évite le mode strict pour limiter les risques de casser YouTube Music.
            val contentBlocking = ContentBlocking.Settings.Builder()
                .antiTracking(ContentBlocking.AntiTracking.DEFAULT)
                .build()
            val runtimeSettings = GeckoRuntimeSettings.Builder()
                .contentBlocking(contentBlocking)
                .build()
            GeckoRuntime.create(applicationContext, runtimeSettings).also {
                geckoRuntime = it
                // Extension intégrée à l'APK : listes EasyList / EasyPrivacy
                // actualisées automatiquement lorsque le réseau est disponible.
                it.getWebExtensionController()
                    .ensureBuiltIn(
                        "resource://android/assets/tuneshelf-adblock/",
                        "adblock@tuneshelf.app"
                    )
                    .accept(
                        {
                            android.util.Log.i("TuneShelf", "AdBlock intégré activé")
                            adBlockReady = true
                            pendingAdBlockUrl?.let { pending ->
                                browserSession?.loadUri(pending)
                                pendingAdBlockUrl = null
                            }
                        },
                        { error ->
                            android.util.Log.e("TuneShelf", "Échec de l'installation AdBlock", error)
                            pendingAdBlockUrl?.let { pending ->
                                browserSession?.loadUri(pending)
                                pendingAdBlockUrl = null
                            }
                        }
                    )
            }
        }
        if (browserSession == null) {
            val sessionSettings = GeckoSessionSettings.Builder()
                .allowJavascript(true)
                // Ne pas suspendre les médias lorsque la session passe en arrière-plan.
                .suspendMediaWhenInactive(false)
                .build()
            val session = GeckoSession(sessionSettings)
            browserSession = session
            session.setContentDelegate(object : GeckoSession.ContentDelegate {})
            session.setMediaSessionDelegate(object : org.mozilla.geckoview.MediaSession.Delegate {
                override fun onActivated(
                    session: GeckoSession,
                    mediaSession: org.mozilla.geckoview.MediaSession
                ) {
                    PlaybackKeepAliveService.attachGeckoSession(mediaSession)
                }

                override fun onPlay(
                    session: GeckoSession,
                    mediaSession: org.mozilla.geckoview.MediaSession
                ) {
                    PlaybackKeepAliveService.attachGeckoSession(mediaSession)
                    PlaybackKeepAliveService.notifyPlaybackPlaying()
                }

                override fun onPause(
                    session: GeckoSession,
                    mediaSession: org.mozilla.geckoview.MediaSession
                ) {
                    PlaybackKeepAliveService.notifyPlaybackPaused()
                }

                override fun onStop(
                    session: GeckoSession,
                    mediaSession: org.mozilla.geckoview.MediaSession
                ) {
                    PlaybackKeepAliveService.notifyPlaybackStopped()
                }
            })
            session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest
                ): GeckoResult<AllowOrDeny> {
                    return if (isAllowedNavigation(request.uri)) {
                        GeckoResult.allow()
                    } else {
                        runOnUiThread {
                            Toast.makeText(
                                this@MainActivity,
                                "Site bloqué : TuneShelf reste sur YouTube Music.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        GeckoResult.deny()
                    }
                }

                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean
                ) {
                    runOnUiThread {
                        browserAddress?.text = url?.let {
                            Uri.parse(it).host ?: "YouTube Music"
                        } ?: "YouTube Music"
                    }
                }

                override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                    canBrowserGoBack = canGoBack
                }
            })
            session.open(runtime)
            session.setActive(true)
            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        }

        browserView?.releaseSession()
        val geckoView = GeckoView(this)
        browserView = geckoView
        geckoView.setSession(browserSession!!)
        root.addView(geckoView, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        browserSession?.setActive(true)
        browserSession?.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        if (adBlockReady) {
            browserSession?.loadUri(url)
        } else {
            pendingAdBlockUrl = url
        }
    }

    private fun isAllowedNavigation(value: String): Boolean {
        return try {
            val uri = Uri.parse(value)
            if (uri.scheme != "https") return false
            val host = uri.host?.lowercase() ?: return false

            // YouTube Music effectue des redirections internes vers plusieurs
            // sous-domaines YouTube (connexion, lecteur et pages de musique).
            // On autorise uniquement la famille youtube.com, jamais un site tiers.
            val isYouTubeDomain =
                host == "youtube.com" || host.endsWith(".youtube.com")

            // Hôtes Google strictement nécessaires aux écrans de connexion.
            val isGoogleSignIn =
                host == "accounts.google.com" ||
                host == "consent.google.com" ||
                host == "myaccount.google.com"

            isYouTubeDomain || isGoogleSignIn
        } catch (_: Exception) { false }
    }

    override fun onBackPressed() {
        if (browserVisible) {
            if (canBrowserGoBack) browserSession?.goBack() else drawScreen()
        } else {
            super.onBackPressed()
        }
    }

    private fun renderPlaylists() {
        playlistBar.removeAllViews()
        playlists.keys.forEach { name ->
            val active = name == selected
            val tab = TextView(this).apply {
                text = name
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(10), dp(14), dp(10))
                setTextColor(if (active) 0xFF0F1014.toInt() else 0xFFDCE0E8.toInt())
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = rounded(if (active) 0xFF2CD37D.toInt() else 0xFF22242B.toInt(), 24)
                setOnClickListener { selected = name; renderPlaylists(); renderTracks() }
                setOnLongClickListener {
                    if (playlists.size > 1) deletePlaylist(name)
                    else Toast.makeText(this@MainActivity, "Garde au moins une playlist.", Toast.LENGTH_SHORT).show()
                    true
                }
            }
            playlistBar.addView(tab, LinearLayout.LayoutParams(-2, dp(40)).apply { rightMargin = dp(8) })
        }
    }

    private fun renderTracks() {
        tracksView.removeAllViews()
        val list = playlists[selected].orEmpty()
        if (list.isEmpty()) {
            tracksView.addView(label("Cette playlist est vide.\nAjoute un lien YouTube Music pour commencer.",
                14, 0xFF979BA5.toInt()).apply {
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(34), dp(18), dp(34))
                background = rounded(0xFF1B1D23.toInt(), 16)
            })
            return
        }
        list.forEachIndexed { index, song ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(10), dp(12))
                background = rounded(0xFF1B1D23.toInt(), 14)
            }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(label(song.title, 15, Color.WHITE, true))
            info.addView(label("YouTube Music", 12, 0xFF8F949E.toInt()).apply { setPadding(0, dp(4), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(chip("Ouvrir") { openMusic(song.url) })
            row.addView(TextView(this).apply {
                text = "×"; textSize = 23f; gravity = Gravity.CENTER
                setTextColor(0xFFBEC2CB.toInt()); setPadding(dp(12), 0, dp(4), 0)
                setOnClickListener { playlists[selected]?.removeAt(index); save(); renderTracks() }
            })
            tracksView.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
    }

    private fun searchMusic() {
        val query = search.text.toString().trim()
        if (query.isEmpty()) { search.error = "Saisis un titre ou un artiste"; return }
        showBrowser("https://music.youtube.com/search?q=" + URLEncoder.encode(query, "UTF-8"))
    }

    private fun createPlaylist() {
        val input = EditText(this).apply { hint = "Nom de la playlist" }
        AlertDialog.Builder(this).setTitle("Nouvelle playlist").setView(input)
            .setNegativeButton("Annuler", null).setPositiveButton("Créer") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty() && !playlists.containsKey(name)) {
                    playlists[name] = mutableListOf(); selected = name
                    save(); renderPlaylists(); renderTracks()
                } else Toast.makeText(this, "Nom vide ou déjà utilisé.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun deletePlaylist(name: String) {
        AlertDialog.Builder(this).setTitle("Supprimer cette playlist ?")
            .setMessage("La playlist « $name » et ses liens seront supprimés.")
            .setNegativeButton("Annuler", null).setPositiveButton("Supprimer") { _, _ ->
                playlists.remove(name); selected = playlists.keys.first()
                save(); renderPlaylists(); renderTracks()
            }.show()
    }

    private fun addTrackDialog(prefillTitle: String?, prefillUrl: String?) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val title = EditText(this).apply { hint = "Titre du morceau"; setText(prefillTitle.orEmpty()); setSingleLine(true) }
        val link = EditText(this).apply {
            hint = "https://music.youtube.com/watch?v=..."
            setText(prefillUrl.orEmpty())
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        form.addView(title); form.addView(link)
        AlertDialog.Builder(this).setTitle("Ajouter un morceau")
            .setMessage("Partage un lien depuis YouTube Music vers TuneShelf, ou colle-le ici.")
            .setView(form).setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer") { _, _ ->
                val name = title.text.toString().trim()
                val url = link.text.toString().trim()
                if (name.isEmpty() || !validMusicUrl(url)) {
                    Toast.makeText(this, "Ajoute un titre et un lien music.youtube.com valide.", Toast.LENGTH_LONG).show()
                } else {
                    playlists[selected]?.add(0, MusicLink(name, url)); save(); renderTracks()
                }
            }.show()
    }

    private fun receiveShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
        val url = Regex("https?://\\S+").find(text)?.value?.trimEnd('.', ',', ')', ']') ?: return
        if (!validMusicUrl(url)) {
            Toast.makeText(this, "Seuls les liens music.youtube.com sont acceptés.", Toast.LENGTH_LONG).show()
            return
        }
        addTrackDialog(intent.getStringExtra(Intent.EXTRA_SUBJECT), url)
    }

    private fun validMusicUrl(value: String): Boolean = try {
        val uri = Uri.parse(value)
        uri.scheme == "https" && uri.host.equals("music.youtube.com", true)
    } catch (_: Exception) { false }

    private fun openMusic(url: String) {
        if (!validMusicUrl(url)) {
            Toast.makeText(this, "Lien YouTube Music invalide.", Toast.LENGTH_SHORT).show()
            return
        }
        showBrowser(url)
    }

    private fun save() {
        val all = JSONArray()
        playlists.forEach { (name, songs) ->
            val items = JSONArray()
            songs.forEach { items.put(JSONObject().put("title", it.title).put("url", it.url)) }
            all.put(JSONObject().put("name", name).put("tracks", items))
        }
        prefs.edit().putString("playlists", all.toString()).putString("selected", selected).apply()
    }

    private fun load() {
        try {
            val all = JSONArray(prefs.getString("playlists", "[]"))
            for (i in 0 until all.length()) {
                val p = all.getJSONObject(i); val songs = mutableListOf<MusicLink>()
                val items = p.optJSONArray("tracks") ?: JSONArray()
                for (j in 0 until items.length()) {
                    val item = items.getJSONObject(j); val url = item.optString("url")
                    if (validMusicUrl(url)) songs.add(MusicLink(item.optString("title"), url))
                }
                playlists[p.getString("name")] = songs
            }
            selected = prefs.getString("selected", "À écouter") ?: "À écouter"
        } catch (_: Exception) { playlists.clear() }
    }

    private fun label(textValue: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = textValue; textSize = size.toFloat(); setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun actionButton(textValue: String, action: () -> Unit) = Button(this).apply {
        text = textValue; isAllCaps = false; textSize = 14f
        typeface = Typeface.DEFAULT_BOLD; setTextColor(0xFF0C130F.toInt())
        background = rounded(0xFF2CD37D.toInt(), 14)
        setOnClickListener { action() }
    }

    private fun chip(textValue: String, action: () -> Unit) = TextView(this).apply {
        text = textValue; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; setTextColor(0xFFE1E4E9.toInt())
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = rounded(0xFF2D3039.toInt(), 20)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val MUSIC_HOME = "https://music.youtube.com/"
        private var geckoRuntime: GeckoRuntime? = null
        private var adBlockReady = false
        private var pendingAdBlockUrl: String? = null
    }
}
