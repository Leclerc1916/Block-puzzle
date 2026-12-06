package fr.tuneshelf.app

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 15, 11)
        window.navigationBarColor = Color.rgb(8, 15, 11)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 15, 11))
        }

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        header.addView(control("‹", "Retour") {
            if (canGoBack) session.goBack() else finish()
        })
        header.addView(TextView(this).apply {
            text = "Spotify"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        header.addView(control("↻", "Actualiser") { session.reload() })
        root.addView(header)

        val runtime = SpotifyRuntime.get(applicationContext)
        // Request Spotify's desktop site while keeping a mobile-sized viewport.
        // This lets the desktop layout reflow to the Android screen instead of
        // rendering a fixed 980px page that would be unreadably tiny.
        val sessionSettings = GeckoSessionSettings.Builder()
            .allowJavascript(true)
            .suspendMediaWhenInactive(false)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .build()
        session = GeckoSession(sessionSettings)

        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val allowed = isSpotifyResource(request.uri)
                if (!allowed) runOnUiThread {
                    Toast.makeText(
                        this@MusicBrowserActivity,
                        "Site externe bloqué : ${Uri.parse(request.uri).host ?: request.uri}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return if (allowed) GeckoResult.allow() else GeckoResult.deny()
            }

            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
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

        val webView = GeckoView(this)
        webView.setSession(session)
        root.addView(webView, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        session.loadUri(SPOTIFY_HOME)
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

    @Deprecated("Legacy back callback retained for Android compatibility")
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

    private fun isSpotifyResource(value: String): Boolean {
        if (value == "about:blank") return true
        val uri = Uri.parse(value)
        if (uri.scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return ALLOWED_DOMAINS.any { domain -> host == domain || host.endsWith(".$domain") } ||
            host == "audio-ak-spotify-com.akamaized.net" ||
            host.endsWith(".audio-ak-spotify-com.akamaized.net")
    }

    private fun control(symbol: String, description: String, action: () -> Unit) =
        TextView(this).apply {
            text = symbol
            contentDescription = description
            textSize = 24f
            setTextColor(0xFF1ED760.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { action() }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val SPOTIFY_HOME = "https://open.spotify.com/"
        // Spotify sign-in can use Spotify accounts or federated identity providers.
        // Keep this allowlist explicit: do not open arbitrary third-party sites.
        private val ALLOWED_DOMAINS = listOf(
            "spotify.com",
            "scdn.co",
            "spotifycdn.com",
            "spotifycdn.net",
            "spotify.net",
            "google.com",
            "googleapis.com",
            "gstatic.com",
            "googleusercontent.com",
            "apple.com",
            "icloud.com",
            "facebook.com",
            "facebook.net",
            "fbcdn.net"
        )
    }
}

private object SpotifyRuntime {
    @Volatile private var instance: GeckoRuntime? = null

    fun get(context: Context): GeckoRuntime {
        return instance ?: synchronized(this) {
            instance ?: createRuntime(context.applicationContext).also { instance = it }
        }
    }

    private fun createRuntime(context: Context): GeckoRuntime {
        val contentBlocking = ContentBlocking.Settings.Builder()
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
            .build()
        val settings = GeckoRuntimeSettings.Builder()
            .contentBlocking(contentBlocking)
            .build()
        return GeckoRuntime.create(context, settings)
    }
}
