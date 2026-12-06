package fr.tuneshelf.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.mozilla.geckoview.WebResponse
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.Executors
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView

class MusicBrowserActivity : Activity() {
    private lateinit var session: GeckoSession
    private var canGoBack = false
    private var currentPageUrl = "https://music.youtube.com/"
    private var pendingPageUrl: String? = null
    private var lastRequestedUrl = "Aucune navigation détectée pour le moment."
    private val downloadExecutor = Executors.newSingleThreadExecutor()
    private var pendingDownloadBody: InputStream? = null
    private var pendingDownloadName: String? = null
    private var pendingDownloadMime: String = "application/octet-stream"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 13, 12)
        window.navigationBarColor = Color.rgb(10, 13, 12)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(10, 13, 12))
            setOnApplyWindowInsetsListener { view, insets ->
                val (top, bottom) = if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                    Pair(bars.top, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    Pair(insets.systemWindowInsetTop, insets.systemWindowInsetBottom)
                }
                view.setPadding(0, top, 0, bottom)
                insets
            }
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 8, 12, 8)
        }
        header.addView(control("‹ Retour") { finish() })
        header.addView(control("←") { if (canGoBack) session.goBack() })
        header.addView(control("↻") { session.reload() })
        header.addView(control("Copier URL") { copyCurrentLink() })
        header.addView(control("Télécharger") { openTestPage() })
        header.addView(control("Débug") { showDebugMenu() })
        header.addView(TextView(this).apply {
            text = "YouTube Music"; setTextColor(Color.WHITE); textSize = 15f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)

        val runtime = GeckoRuntime.getDefault(this)
        session = GeckoSession(GeckoSessionSettings.Builder()
            .allowJavascript(true)
            .suspendMediaWhenInactive(false)
            .build())
        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                lastRequestedUrl = request.uri
                val allowed = allowed(request.uri)
                if (!allowed) runOnUiThread {
                    Toast.makeText(this@MusicBrowserActivity, "Navigation bloquée : ${Uri.parse(request.uri).host ?: request.uri}", Toast.LENGTH_LONG).show()
                }
                return if (allowed) GeckoResult.allow() else GeckoResult.deny()
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                permissions: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                // YouTube Music is a single-page app: track URL changes immediately,
                // because it may change the address without a new page-stop event.
                if (!url.isNullOrBlank() && allowed(url)) {
                    currentPageUrl = url
                    pendingPageUrl = url
                }
            }

            override fun onCanGoBack(session: GeckoSession, value: Boolean) { canGoBack = value }
        })
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (allowed(url)) {
                    currentPageUrl = url
                    pendingPageUrl = url
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (success) {
                    pendingPageUrl?.let { if (allowed(it)) currentPageUrl = it }
                }
            }
        })
        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val sourceHost = Uri.parse(currentPageUrl).host?.lowercase().orEmpty()
                val mime = response.headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value
                    ?.substringBefore(";")?.lowercase().orEmpty()
                val rawName = response.headers.entries.firstOrNull { it.key.equals("content-disposition", true) }?.value
                    ?.substringAfter("filename=", "")?.trim()?.trim('"')
                val urlName = Uri.parse(response.uri).lastPathSegment
                val name = (rawName?.takeIf { it.isNotBlank() } ?: urlName ?: "fichier_" + System.currentTimeMillis())
                    .substringAfterLast('/').replace(Regex("[^A-Za-z0-9._ -]"), "_")
                val extension = name.substringAfterLast('.', "").lowercase()
                val isAudio = mime.startsWith("audio/") || extension in setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "wma")

                // Conserve la protection contre l'extraction audio depuis les services protégés.
                val isProtectedAudioSource = sourceHost == "youtube.com" || sourceHost.endsWith(".youtube.com") ||
                    sourceHost == "fr.savemp3.net" || sourceHost.endsWith(".fr.savemp3.net") ||
                    sourceHost == "notube.net" || sourceHost.endsWith(".notube.net") ||
                    sourceHost == "fr.savemp3.net" || sourceHost.endsWith(".fr.savemp3.net")
                if (isAudio && isProtectedAudioSource) {
                    runOnUiThread {
                        Toast.makeText(this@MusicBrowserActivity,
                            "Téléchargement audio indisponible depuis cette source.", Toast.LENGTH_LONG).show()
                    }
                    response.body?.close()
                    return
                }

                val body = response.body
                if (body == null) {
                    runOnUiThread {
                        Toast.makeText(this@MusicBrowserActivity, "Fichier indisponible.", Toast.LENGTH_SHORT).show()
                    }
                    return
                }

                // Android demande à l'utilisateur où enregistrer le fichier.
                runOnUiThread {
                    pendingDownloadBody?.close()
                    pendingDownloadBody = body
                    pendingDownloadName = name
                    pendingDownloadMime = mime.ifBlank { "application/octet-stream" }
                    val create = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = pendingDownloadMime
                        putExtra(Intent.EXTRA_TITLE, name)
                    }
                    try {
                        startActivityForResult(create, REQUEST_SAVE_DOWNLOAD)
                    } catch (_: Exception) {
                        pendingDownloadBody?.close()
                        pendingDownloadBody = null
                        pendingDownloadName = null
                        Toast.makeText(this@MusicBrowserActivity,
                            "Impossible d'ouvrir le gestionnaire de fichiers Android.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
        session.setMediaSessionDelegate(object : org.mozilla.geckoview.MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                GeckoBrowserPlaybackService.attach(mediaSession)
            }
            override fun onPlay(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                GeckoBrowserPlaybackService.attach(mediaSession)
                GeckoBrowserPlaybackService.setPlaying(true)
            }
            override fun onPause(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                GeckoBrowserPlaybackService.setPlaying(false)
            }
            override fun onStop(session: GeckoSession, mediaSession: org.mozilla.geckoview.MediaSession) {
                GeckoBrowserPlaybackService.setPlaying(false)
            }
        })
        session.open(runtime)
        session.setActive(true)
        session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        val view = GeckoView(this)
        view.setSession(session)
        root.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        val url = intent.getStringExtra(EXTRA_URL) ?: "https://music.youtube.com/"
        currentPageUrl = if (allowed(url)) url else "https://music.youtube.com/"
        lastRequestedUrl = currentPageUrl
        session.loadUri(currentPageUrl)
    }

    @Deprecated("Legacy result API used for the Android system save-file picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SAVE_DOWNLOAD) return
        val body = pendingDownloadBody
        val name = pendingDownloadName ?: "download"
        pendingDownloadBody = null
        pendingDownloadName = null
        if (resultCode != RESULT_OK || data?.data == null || body == null) {
            try { body?.close() } catch (_: Exception) {}
            return
        }
        val destination = data.data!!
        val mime = pendingDownloadMime
        downloadExecutor.execute {
            try {
                contentResolver.openOutputStream(destination)?.use { output ->
                    body.use { input -> input.copyTo(output) }
                } ?: throw IllegalStateException("Destination inaccessible")
                runOnUiThread {
                    Toast.makeText(this, "Fichier enregistré : $name", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                try { body.close() } catch (_: Exception) {}
                runOnUiThread {
                    Toast.makeText(this, "Échec de l'enregistrement du fichier.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::session.isInitialized) {
            session.setActive(true)
            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        }
    }

    override fun onStop() {
        if (::session.isInitialized && !isChangingConfigurations) {
            session.setActive(true)
            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        }
        super.onStop()
    }

    override fun onBackPressed() {
        if (::session.isInitialized && canGoBack) session.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::session.isInitialized) {
            session.close()
            GeckoBrowserPlaybackService.attach(null)
        }
        try { pendingDownloadBody?.close() } catch (_: Exception) {}
        pendingDownloadBody = null
        downloadExecutor.shutdown()
        super.onDestroy()
    }

    private fun addAudioToLibrary(file: File, title: String) {
        try {
            val prefs = getSharedPreferences("local_music", MODE_PRIVATE)
            val library = JSONArray(prefs.getString("library", "[]"))
            library.put(JSONObject().put("id", UUID.randomUUID().toString())
                .put("title", title).put("file", file.name))
            prefs.edit().putString("library", library.toString()).apply()
        } catch (_: Exception) {}
    }

    // Copies the address currently displayed. This button never changes the page.
    private fun copyCurrentLink() {
        val link = currentPageUrl
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Adresse de la page", link))
        Toast.makeText(this, "Adresse copiée.", Toast.LENGTH_SHORT).show()
    }

    // Change TEST_PAGE_URL below to configure the destination of the second button.
    private fun openTestPage() {
        pendingPageUrl = null
        lastRequestedUrl = TEST_PAGE_URL
        session.loadUri(TEST_PAGE_URL)
        Toast.makeText(this, "Ouverture de la page configurée…", Toast.LENGTH_SHORT).show()
    }

    // Shows the exact last URL GeckoView attempted to navigate to, including blocked redirects.
    private fun showDebugMenu() {
        val requested = lastRequestedUrl
        val message = "Dernière URL demandée :\n\n$requested\n\nPage actuellement affichée :\n$currentPageUrl"
        AlertDialog.Builder(this)
            .setTitle("Débogage des navigations")
            .setMessage(message)
            .setPositiveButton("Copier l'URL demandée") { _, _ -> copyUrl(requested, "URL demandée") }
            .setNeutralButton("Copier la page actuelle") { _, _ -> copyUrl(currentPageUrl, "Page actuelle") }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun copyUrl(url: String, label: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, url))
        Toast.makeText(this, "URL copiée.", Toast.LENGTH_SHORT).show()
    }

    private fun allowed(value: String): Boolean = try {
    val uri = Uri.parse(value)
    val host = uri.host?.lowercase() ?: ""

    uri.scheme == "https" && (
        host == "music.youtube.com" ||
        host == "consent.youtube.com" ||
        host == "accounts.google.com" ||
        host == "consent.google.com" ||
        host == "myaccount.google.com" ||
        host == "fr.savemp3.net" ||
        host.endsWith("fr.savemp3.net")
    )
} catch (_: Exception) {
    false
}

    private fun isConfiguredTestPage(host: String): Boolean {
        val testHost = Uri.parse(TEST_PAGE_URL).host?.lowercase() ?: return false
        return host == testHost || host.endsWith(".$testHost")
    }

    private fun control(value: String, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 13f; setTextColor(Color.WHITE)
        gravity = Gravity.CENTER; setPadding(10, 10, 10, 10)
        setOnClickListener { action() }
    }

    companion object {
        const val EXTRA_URL = "music_url"
        private const val REQUEST_SAVE_DOWNLOAD = 710

        // Modifie cette adresse pour changer la destination du bouton "Page test".
        private const val TEST_PAGE_URL = "https://fr.savemp3.net/fr"
    }
}
