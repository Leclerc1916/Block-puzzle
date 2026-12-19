package fr.tuneshelf.app.widget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import java.security.MessageDigest
import java.security.SecureRandom

class SpotifyAuthActivity : Activity() {
    private lateinit var clientIdInput: EditText
    private val prefs by lazy { getSharedPreferences("spotify_auth", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isSpotifyCallback(intent.data)) handleCallback(intent.data!!) else showForm()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isSpotifyCallback(intent.data)) handleCallback(intent.data!!)
    }

    private fun showForm() {
        window.statusBarColor = Color.rgb(7, 18, 12)
        window.navigationBarColor = Color.rgb(7, 18, 12)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF07150F.toInt(), 0xFF102D20.toInt(), 0xFF07110C.toInt())
            )
        }
        root.addView(TextView(this).apply {
            text = "CONNEXION SPOTIFY"
            textSize = 12f
            letterSpacing = 0.18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF1ED760.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Relie ton compte"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, dp(22), 0, dp(10))
        })
        root.addView(TextView(this).apply {
            text = "Renseigne le Client ID public de ton application Spotify Developer. TuneShelf utilise OAuth avec PKCE : aucun Client Secret n'est demandé ni stocké.\n\nImportant : Spotify exige un compte Premium pour le développeur en accès Personal. Les commandes précédent / lecture-pause / suivant nécessitent aussi Premium pour le compte Spotify connecté."
            textSize = 14f
            setTextColor(0xFFB8C9BE.toInt())
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        clientIdInput = EditText(this).apply {
            hint = "Client ID Spotify"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF81968A.toInt())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(0xFF17271E.toInt())
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), 0xFF3B5745.toInt())
            }
            setText(SpotifyTokenStore.clientId(this@SpotifyAuthActivity))
        }
        root.addView(clientIdInput, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(22) })
        root.addView(TextView(this).apply {
            text = "URI de redirection à enregistrer exactement dans Spotify Developer :\n" + SpotifyApiClient.REDIRECT_URI
            textSize = 12f
            setTextColor(0xFF9FB2A5.toInt())
            setPadding(0, dp(14), 0, dp(10))
        })
        val connect = makeButton("Se connecter à Spotify", true)
        connect.setOnClickListener { startAuthorization() }
        root.addView(connect, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(12) })
        val dashboard = makeButton("Ouvrir Spotify Developer Dashboard", false)
        dashboard.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard")))
        }
        root.addView(dashboard, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        val disconnect = makeButton("Déconnecter ce compte", false)
        disconnect.setOnClickListener {
            SpotifyTokenStore.clearTokens(this)
            SpotifyWidgetProvider.requestRefresh(this)
            Toast.makeText(this, "Compte Spotify déconnecté", Toast.LENGTH_SHORT).show()
        }
        root.addView(disconnect, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(TextView(this).apply {
            text = if (SpotifyTokenStore.isConnected(this@SpotifyAuthActivity))
                "Un compte Spotify est déjà relié sur cet appareil."
            else "Aucun compte Spotify relié."
            textSize = 12f
            setTextColor(0xFF9FB2A5.toInt())
            setPadding(0, dp(18), 0, 0)
        })
        setContentView(root)
    }

    private fun startAuthorization() {
        val clientId = clientIdInput.text.toString().trim()
        if (clientId.length < 10) {
            clientIdInput.error = "Vérifie le Client ID"
            return
        }
        SpotifyTokenStore.setClientId(this, clientId)
        val verifier = randomUrlSafe(64)
        val state = randomUrlSafe(24)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.UTF_8)),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        prefs.edit().putString("pending_verifier", verifier).putString("pending_state", state).apply()
        val authorizationUri = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", SpotifyApiClient.REDIRECT_URI)
            .appendQueryParameter("state", state)
            .appendQueryParameter(
                "scope",
                listOf(
                    "user-read-currently-playing",
                    "user-read-playback-state",
                    "user-modify-playback-state",
                    "user-read-recently-played",
                    "user-top-read",
                    "playlist-read-private",
                    "user-read-private"
                ).joinToString(" ")
            )
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .build()
        try {
            // Use the real browser engine, not the app's embedded WebView.
            // Google blocks OAuth inside embedded user agents.
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(this, authorizationUri)
        } catch (_: Exception) {
            Toast.makeText(this, "Aucun navigateur n'a pu ouvrir Spotify.", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleCallback(uri: Uri) {
        val expected = prefs.getString("pending_state", null)
        val received = uri.getQueryParameter("state")
        val verifier = prefs.getString("pending_verifier", null)
        val clientId = SpotifyTokenStore.clientId(this)
        prefs.edit().remove("pending_state").remove("pending_verifier").apply()
        if (expected.isNullOrBlank() || expected != received || verifier.isNullOrBlank()) {
            finishWithError("La vérification de sécurité Spotify a échoué. Recommence la connexion.")
            return
        }
        val code = uri.getQueryParameter("code")
        if (!uri.getQueryParameter("error").isNullOrBlank() || code.isNullOrBlank()) {
            finishWithError("Connexion Spotify annulée ou refusée.")
            return
        }
        Toast.makeText(this, "Connexion à Spotify…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                SpotifyApiClient.exchangeAuthorizationCode(this, code, verifier, clientId)
                runOnUiThread {
                    setResult(RESULT_OK)
                    SpotifyWidgetProvider.requestRefresh(this)
                    Toast.makeText(this, "Compte Spotify connecté.", Toast.LENGTH_SHORT).show()
                    finish()
                }
            } catch (exception: Exception) {
                runOnUiThread {
                    finishWithError(exception.message ?: "Impossible de terminer la connexion Spotify.")
                }
            }
        }.start()
    }

    private fun finishWithError(message: String) {
        setResult(RESULT_CANCELED)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    private fun isSpotifyCallback(uri: Uri?): Boolean =
        uri?.scheme == "tuneshelf" && uri.host == "spotify-callback"

    private fun randomUrlSafe(size: Int): String {
        val bytes = ByteArray(size)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun makeButton(label: String, primary: Boolean) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (primary) 0xFF07150D.toInt() else Color.WHITE)
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            if (primary) intArrayOf(0xFF1ED760.toInt(), 0xFF8BEA9D.toInt())
            else intArrayOf(0xFF20352A.toInt(), 0xFF20352A.toInt())
        ).apply { cornerRadius = dp(14).toFloat() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
