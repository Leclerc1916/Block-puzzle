package fr.tuneshelf.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

class SpotifyWidgetConfigActivity : Activity() {
    private val widgetId: Int by lazy {
        intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
    }
    private lateinit var current: CheckBox
    private lateinit var recent: CheckBox
    private lateinit var topTrack: CheckBox
    private lateinit var topArtist: CheckBox
    private lateinit var playlists: CheckBox
    private lateinit var profile: CheckBox
    private lateinit var accent: Spinner
    private lateinit var accountStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        window.statusBarColor = Color.rgb(7, 18, 12)
        window.navigationBarColor = Color.rgb(7, 18, 12)
        val saved = WidgetConfigStore.load(this, widgetId)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF07150F.toInt(), 0xFF102D20.toInt(), 0xFF07110C.toInt())
            )
        }
        content.addView(TextView(this).apply {
            text = "TUNESHELF  /  WIDGET"
            textSize = 12f
            letterSpacing = 0.18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF1ED760.toInt())
        })
        content.addView(TextView(this).apply {
            text = "Personnalise ton widget"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, dp(18), 0, dp(8))
        })
        content.addView(TextView(this).apply {
            text = "Choisis les informations Spotify qui apparaîtront sur ton écran d'accueil.\n\nDans le widget, fais glisser les cartes vers le haut ou le bas pour parcourir ton titre préféré, tes artistes, tes écoutes récentes et tes playlists."
            textSize = 14f
            setTextColor(0xFFB8C9BE.toInt())
            setPadding(0, 0, 0, dp(14))
        })

        val scroll = ScrollView(this)
        val options = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        current = addCheck(options, "Morceau en cours", saved.showCurrent)
        recent = addCheck(options, "Dernière écoute", saved.showRecent)
        topTrack = addCheck(options, "Ton titre préféré (6 derniers mois)", saved.showTopTrack)
        topArtist = addCheck(options, "Ton artiste préféré (6 derniers mois)", saved.showTopArtist)
        playlists = addCheck(options, "Nombre et nom de tes playlists", saved.showPlaylists)
        profile = addCheck(options, "Nom de ton compte Spotify", saved.showProfile)

        options.addView(sectionTitle("Couleur du widget"))
        accent = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SpotifyWidgetConfigActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Vert Spotify", "Bleu", "Violet")
            )
            setSelection(when (saved.accent) { "blue" -> 1; "purple" -> 2; else -> 0 })
        }
        options.addView(accent, LinearLayout.LayoutParams(-1, dp(48)))

        accountStatus = TextView(this).apply {
            text = connectionStatus()
            textSize = 13f
            setTextColor(0xFF9FB2A5.toInt())
            setPadding(0, dp(14), 0, dp(6))
        }
        options.addView(accountStatus)

        val connect = makeButton("Connecter / gérer mon compte Spotify", false)
        connect.setOnClickListener {
            startActivityForResult(Intent(this, SpotifyAuthActivity::class.java), REQUEST_AUTH)
        }
        options.addView(connect, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })

        options.addView(TextView(this).apply {
            text = "La connexion nécessite le Client ID de ton application Spotify Developer et l'URI tuneshelf://spotify-callback. Le widget lit les données autorisées par Spotify ; il ne récupère pas l'audio."
            textSize = 12f
            setTextColor(0xFF81968A.toInt())
            setPadding(0, dp(14), 0, dp(12))
        })
        scroll.addView(options)
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val save = makeButton("Enregistrer le widget", true)
        save.setOnClickListener { saveConfiguration() }
        content.addView(save, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(14) })
        setContentView(content)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_AUTH) accountStatus.text = connectionStatus()
    }

    private fun addCheck(parent: LinearLayout, label: String, checked: Boolean): CheckBox {
        val checkBox = CheckBox(this).apply {
            text = label
            isChecked = checked
            textSize = 14f
            setTextColor(Color.WHITE)
            buttonTintList = android.content.res.ColorStateList.valueOf(0xFF1ED760.toInt())
            setPadding(0, dp(5), 0, dp(5))
        }
        parent.addView(checkBox)
        return checkBox
    }

    private fun sectionTitle(label: String) = TextView(this).apply {
        text = label
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        setPadding(0, dp(16), 0, dp(4))
    }

    private fun connectionStatus() =
        if (SpotifyTokenStore.isConnected(this)) "Compte Spotify relié sur cet appareil."
        else "Aucun compte Spotify relié pour le moment."

    private fun saveConfiguration() {
        val accentValue = when (accent.selectedItemPosition) { 1 -> "blue"; 2 -> "purple"; else -> "green" }
        val config = WidgetConfig(
            current.isChecked, recent.isChecked, topTrack.isChecked,
            topArtist.isChecked, playlists.isChecked, profile.isChecked, accentValue
        )
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            WidgetConfigStore.save(this, widgetId, config)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        } else {
            val manager = AppWidgetManager.getInstance(this)
            val ids = manager.getAppWidgetIds(
                android.content.ComponentName(this, SpotifyWidgetProvider::class.java)
            )
            ids.forEach { WidgetConfigStore.save(this, it, config) }
            setResult(RESULT_OK)
        }
        SpotifyWidgetProvider.requestRefresh(this)
        finish()
    }

    private fun makeButton(label: String, primary: Boolean) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(if (primary) 0xFF07150D.toInt() else Color.WHITE)
        background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            if (primary) intArrayOf(0xFF1ED760.toInt(), 0xFF8BEA9D.toInt())
            else intArrayOf(0xFF20352A.toInt(), 0xFF20352A.toInt())
        ).apply { cornerRadius = dp(14).toFloat() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_AUTH = 7102
    }
}
