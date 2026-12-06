package fr.tuneshelf.app

import android.app.Activity
import android.graphics.Color
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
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
        header.addView(control("Télécharger") { copyCurrentLink() })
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
                currentPageUrl = request.uri
                val allowed = allowed(request.uri)
                if (!allowed) runOnUiThread {
                    Toast.makeText(this@MusicBrowserActivity, "Navigation bloquée : ${Uri.parse(request.uri).host ?: request.uri}", Toast.LENGTH_LONG).show()
                }
                return if (allowed) GeckoResult.allow() else GeckoResult.deny()
            }
            override fun onCanGoBack(session: GeckoSession, value: Boolean) { canGoBack = value }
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
        session.loadUri(currentPageUrl)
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
        super.onDestroy()
    }

    private fun copyCurrentLink() {
        val link = currentPageUrl
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Lien du morceau", link))
        Toast.makeText(this, "Lien copié. Ouverture de NoTube…", Toast.LENGTH_SHORT).show()
        session.loadUri("https://notube.io/")
    }

    private fun allowed(value: String): Boolean = try {
        val uri = Uri.parse(value)
        val host = uri.host?.lowercase() ?: ""
        uri.scheme == "https" && (
            host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "notube.io" || host.endsWith(".notube.io") ||
            host == "notube.net" || host.endsWith(".notube.net") ||
            host == "accounts.google.com" || host == "consent.google.com" ||
            host == "myaccount.google.com"
        )
    } catch (_: Exception) { false }

    private fun control(value: String, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 13f; setTextColor(Color.WHITE)
        gravity = Gravity.CENTER; setPadding(10, 10, 10, 10)
        setOnClickListener { action() }
    }

    companion object {
        const val EXTRA_URL = "music_url"
    }
}
