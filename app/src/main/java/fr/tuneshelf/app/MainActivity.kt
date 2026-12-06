package fr.tuneshelf.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 15, 11)
        window.navigationBarColor = Color.rgb(8, 15, 11)
        drawHome()
    }

    private fun drawHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(34), dp(24), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF07150F.toInt(), 0xFF102D20.toInt(), 0xFF07110C.toInt())
            )
        }

        root.addView(TextView(this).apply {
            text = "TUNESHELF"
            textSize = 13f
            letterSpacing = 0.22f
            setTextColor(0xFF1ED760.toInt())
            typeface = Typeface.DEFAULT_BOLD
        })

        root.addView(TextView(this).apply {
            text = "Toute ta musique.\nDans Spotify."
            textSize = 31f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(34), 0, dp(12))
        })

        root.addView(TextView(this).apply {
            text = "Retrouve ton compte, tes playlists et le lecteur Spotify dans une interface dédiée."
            textSize = 15f
            setTextColor(0xFFB7C8BD.toInt())
            gravity = Gravity.CENTER
            setLineSpacing(dp(4).toFloat(), 1f)
        })

        val spacer = LinearLayout(this)
        root.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))

        val spotifyButton = TextView(this).apply {
            text = "Ouvrir Spotify"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFF07150D.toInt())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF1ED760.toInt(), 0xFF8BEA9D.toInt())
            ).apply { cornerRadius = dp(18).toFloat() }
            setOnClickListener { openSpotify() }
            isClickable = true
            isFocusable = true
        }
        root.addView(spotifyButton, LinearLayout.LayoutParams(-1, dp(56)))

        root.addView(TextView(this).apply {
            text = "PROTECTION ANTI-PISTAGE"
            textSize = 11f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF1ED760.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(28), 0, dp(8))
        })

        root.addView(TextView(this).apply {
            text = "La protection renforcée de GeckoView limite certains traqueurs connus. Elle ne supprime pas les publicités audio de Spotify."
            textSize = 12f
            setTextColor(0xFF9FB2A5.toInt())
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
        })

        root.addView(TextView(this).apply {
            text = "La connexion et la lecture restent gérées par Spotify."
            textSize = 11f
            setTextColor(0xFF71877A.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        })

        setContentView(root)
    }

    private fun openSpotify() {
        val service = Intent(this, GeckoBrowserPlaybackService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
        startActivity(Intent(this, MusicBrowserActivity::class.java))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
