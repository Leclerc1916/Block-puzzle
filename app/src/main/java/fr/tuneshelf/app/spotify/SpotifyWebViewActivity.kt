package fr.tuneshelf.app.spotify

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.webkit.*
import android.widget.ProgressBar
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import fr.tuneshelf.app.R
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader

/**
 * Affiche le Spotify Web Player dans une WebView avec navigation restreinte
 * et filtrage de domaines publicitaires/traceurs connus.
 *
 * Le filtrage concerne les ressources tierces visuelles et le tracking.
 * Il ne supprime pas les publicités audio intégrées aux flux Spotify.
 */
class SpotifyWebViewActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar

    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val allowedNavigationHosts = setOf(
        "open.spotify.com",
        "www.spotify.com",
        "accounts.spotify.com",
        "login5.spotify.com",
        "spotify.com",
        "accounts.google.com",
        "appleid.apple.com",
        "www.facebook.com",
        "m.facebook.com"
    )

    private val blockedHosts: HashSet<String> by lazy { loadBlockedHosts() }

    private val blockedResponse: WebResourceResponse by lazy {
        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_spotify_webview)

        webView = findViewById(R.id.webview_spotify)
        progressBar = findViewById(R.id.progress_spotify)

        configureWebView()
        webView.loadUrl("https://open.spotify.com")
    }

    @Suppress("SetJavaScriptEnabled")
    private fun configureWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.userAgentString = desktopUserAgent
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.setSupportMultipleWindows(false)

        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }

            override fun onCreateWindow(
                view: WebView?, isDialog: Boolean, isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean = false

            override fun onJsAlert(
                view: WebView?, url: String?, message: String?, result: JsResult?
            ): Boolean {
                result?.cancel()
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?, request: WebResourceRequest?
            ): WebResourceResponse? {
                val host = request?.url?.host?.lowercase()
                    ?: return super.shouldInterceptRequest(view, request)
                return if (isBlockedHost(host)) {
                    Log.d("AdBlock", "Bloqué : $host")
                    blockedResponse
                } else {
                    super.shouldInterceptRequest(view, request)
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?, request: WebResourceRequest?
            ): Boolean {
                val uri: Uri = request?.url ?: return true
                if (uri.scheme != "https") return true
                val host = uri.host?.lowercase() ?: return true

                // Google OAuth is forbidden inside embedded WebViews. Open the
                // original authorization URL in the user's trusted browser.
                if (host == "accounts.google.com") {
                    openGoogleAuthorizationInBrowser(uri)
                    return true
                }

                return !allowedNavigationHosts.any {
                    host == it || host.endsWith(".$it")
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progressBar.visibility = View.VISIBLE
            }
        }
    }

    private fun openGoogleAuthorizationInBrowser(uri: Uri) {
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(this, uri)
            Toast.makeText(
                this,
                "Google s'ouvre dans le navigateur sécurisé. La session Spotify restera dans ce navigateur.",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Impossible d'ouvrir le navigateur sécurisé pour Google.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun isBlockedHost(host: String): Boolean {
        if (blockedHosts.contains(host)) return true
        var current = host
        while (current.contains('.')) {
            current = current.substringAfter('.')
            if (blockedHosts.contains(current)) return true
        }
        return false
    }

    private fun loadBlockedHosts(): HashSet<String> {
        val set = HashSet<String>()
        try {
            assets.open("adblock_hosts.txt").use { input ->
                BufferedReader(InputStreamReader(input)).forEachLine { line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                        set.add(trimmed.lowercase())
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("AdBlock", "Impossible de charger adblock_hosts.txt", e)
        }
        return set
    }

    @Deprecated("Legacy back callback retained for Android compatibility")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            webView.destroy()
        }
        super.onDestroy()
    }
}
