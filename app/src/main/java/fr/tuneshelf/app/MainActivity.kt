package fr.tuneshelf.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import android.content.ComponentName
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private data class Track(val id: String, val title: String, val file: String)

class MainActivity : Activity() {
    private val tracks = mutableListOf<Track>()
    private val playlists = linkedMapOf<String, MutableList<String>>()
    private var selectedPlaylist = "Favoris"
    private lateinit var playlistTabs: LinearLayout
    private lateinit var songsList: LinearLayout
    private lateinit var subtitle: TextView
    private lateinit var nowTitle: TextView
    private lateinit var nowState: TextView
    private lateinit var repeatControl: PlayerIconView
    private lateinit var shuffleControl: PlayerIconView
    private var receiverRegistered = false
    private val playerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PlaybackKeepAliveService.ACTION_STATE) return
            nowTitle.text = intent.getStringExtra(PlaybackKeepAliveService.EXTRA_NOW_TITLE) ?: "Aucun morceau en cours"
            nowState.text = intent.getStringExtra(PlaybackKeepAliveService.EXTRA_NOW_STATE) ?: "Choisis une musique"
            updatePlayerControls(intent.getIntExtra(PlaybackKeepAliveService.EXTRA_REPEAT, 0),
                intent.getBooleanExtra(PlaybackKeepAliveService.EXTRA_SHUFFLE, false))
        }
    }
    private val prefs by lazy { getSharedPreferences("local_music", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 13, 12)
        window.navigationBarColor = Color.rgb(10, 13, 12)
        loadLibrary()
        if (playlists.isEmpty()) playlists["Favoris"] = mutableListOf()
        if (!playlists.containsKey(selectedPlaylist)) selectedPlaylist = playlists.keys.first()
        draw()
        askNotificationPermission()
    }

    private fun draw() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(12))
            setBackgroundColor(Color.rgb(10, 13, 12))
        }
        root.addView(text("TUNESHELF", 12, 0xFF9CEB54.toInt(), true))
        root.addView(text("Ta musique.\nTes playlists.", 30, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(6))
        })
        root.addView(text("Ta bibliothèque audio, disponible même hors connexion.", 13, 0xFF9CA69F.toInt()))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("＋ Importer") { chooseAudio() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(button("＋ Playlist") { createPlaylist() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(8) })
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
        root.addView(button("♫ Ouvrir YouTube Music") { openMusicBrowser() }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(9) })

        val playerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xFF202923.toInt(), 16)
        }
        playerCard.addView(text("LECTEUR EN COURS", 10, 0xFF9CEB54.toInt(), true))
        nowTitle = text("Aucun morceau en cours", 15, Color.WHITE, true).apply { setPadding(0, dp(6), 0, dp(2)) }
        nowState = text("Choisis une musique", 11, 0xFF9CA69F.toInt())
        playerCard.addView(nowTitle)
        playerCard.addView(nowState)
        val playerActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        playerActions.addView(iconButton("previous") { sendPlayerAction(PlaybackKeepAliveService.ACTION_PREVIOUS) })
        playerActions.addView(iconButton("play") { sendPlayerAction(PlaybackKeepAliveService.ACTION_TOGGLE) },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(8); rightMargin = dp(8) })
        playerActions.addView(iconButton("next") { sendPlayerAction(PlaybackKeepAliveService.ACTION_NEXT) })
        playerActions.addView(iconButton("stop") { sendPlayerAction(PlaybackKeepAliveService.ACTION_STOP) }, LinearLayout.LayoutParams(-2, dp(42)).apply { leftMargin = dp(8) })
        playerCard.addView(playerActions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        repeatControl = iconButton("repeat") { sendPlayerAction(PlaybackKeepAliveService.ACTION_CYCLE_REPEAT) }
        shuffleControl = iconButton("shuffle") { sendPlayerAction(PlaybackKeepAliveService.ACTION_TOGGLE_SHUFFLE) }
        modes.addView(repeatControl, LinearLayout.LayoutParams(0, -2, 1f))
        modes.addView(shuffleControl, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        playerCard.addView(modes, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        root.addView(playerCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(24), 0, dp(10))
        }
        header.addView(text("MES PLAYLISTS", 12, 0xFF9CA69F.toInt(), true))
        root.addView(header)
        playlistTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(playlistTabs)

        val songHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(22), 0, dp(10))
        }
        songHeader.addView(text("MORCEAUX", 12, 0xFF9CA69F.toInt(), true), LinearLayout.LayoutParams(0, -2, 1f))
        songHeader.addView(chip("＋ Ajouter à la playlist") { addFromLibrary() })
        root.addView(songHeader)

        subtitle = text("", 12, 0xFF8F9992.toInt()).apply { setPadding(0, 0, 0, dp(8)) }
        root.addView(subtitle)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        songsList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(20)) }
        scroll.addView(songsList)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
    }

    private fun render() {
        playlistTabs.removeAllViews()
        playlists.keys.forEach { name ->
            val active = name == selectedPlaylist
            val tab = TextView(this).apply {
                text = name
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(10), dp(14), dp(10))
                setTextColor(if (active) 0xFF101510.toInt() else Color.WHITE)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = rounded(if (active) 0xFF9CEB54.toInt() else 0xFF252B27.toInt(), 22)
                setOnClickListener { selectedPlaylist = name; save(); render() }
                setOnLongClickListener { renameOrDeletePlaylist(name); true }
            }
            playlistTabs.addView(tab, LinearLayout.LayoutParams(-2, dp(40)).apply { rightMargin = dp(7) })
        }

        songsList.removeAllViews()
        val current = playlists[selectedPlaylist] ?: mutableListOf()
        val visible = current.mapNotNull { id -> tracks.find { it.id == id } }
        subtitle.text = "${visible.size} morceau(x) dans « $selectedPlaylist » • ${tracks.size} dans la bibliothèque"
        if (visible.isEmpty()) {
            songsList.addView(text("Cette playlist est vide.\nImporte des fichiers audio ou ajoute des morceaux depuis ta bibliothèque.", 14, 0xFF9CA69F.toInt()).apply {
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(40), dp(20), dp(40))
                background = rounded(0xFF1B211D.toInt(), 16)
            })
            return
        }
        visible.forEachIndexed { index, track ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(8), dp(12))
                background = rounded(0xFF1B211D.toInt(), 14)
            }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(text(track.title, 14, Color.WHITE, true))
            info.addView(text("Fichier audio local", 11, 0xFF8F9992.toInt()).apply { setPadding(0, dp(4), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(chip("▶") { playCurrent(index) })
            row.addView(TextView(this).apply {
                text = "×"; textSize = 22f; gravity = Gravity.CENTER; setTextColor(0xFFADB8B0.toInt())
                setPadding(dp(12), 0, dp(4), 0)
                setOnClickListener {
                    playlists[selectedPlaylist]?.remove(track.id)
                    save(); render()
                }
            })
            songsList.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        songsList.addView(button("▶ Lire toute la playlist") { playCurrent(0) },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
    }

    override fun onResume() {
        super.onResume()
        if (!receiverRegistered) {
            val filter = IntentFilter(PlaybackKeepAliveService.ACTION_STATE)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(playerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(playerReceiver, filter)
            receiverRegistered = true
            sendPlayerAction(PlaybackKeepAliveService.ACTION_REQUEST_STATE)
        }
    }

    override fun onPause() {
        if (receiverRegistered) {
            unregisterReceiver(playerReceiver)
            receiverRegistered = false
        }
        super.onPause()
    }

    private fun sendPlayerAction(action: String) {
        val intent = Intent(this, PlaybackKeepAliveService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    private fun updatePlayerControls(repeat: Int, shuffle: Boolean) {
        repeatControl.mode = repeat
        shuffleControl.active = shuffle
    }

    private fun openMusicBrowser() {
        val service = Intent(this, GeckoBrowserPlaybackService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service) else startService(service)
        startActivity(Intent(this, MusicBrowserActivity::class.java))
    }

    private fun chooseAudio() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, REQUEST_AUDIO)
    }

    @Deprecated("Legacy result API kept for compatibility with the current simple Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_AUDIO || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
        if (uris.isEmpty()) data.data?.let { uris.add(it) }
        var imported = 0
        uris.forEach { uri ->
            try {
                val name = queryName(uri) ?: "Musique ${tracks.size + 1}"
                val ext = name.substringAfterLast('.', "audio").takeIf { it.length in 2..6 } ?: "audio"
                val target = File(File(filesDir, "music").apply { mkdirs() }, "${UUID.randomUUID()}.$ext")
                contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                    ?: throw IllegalStateException("Fichier inaccessible")
                tracks.add(Track(UUID.randomUUID().toString(), name.substringBeforeLast('.', name), target.name))
                imported++
            } catch (e: Exception) {
                Toast.makeText(this, "Impossible d'importer un des fichiers.", Toast.LENGTH_SHORT).show()
            }
        }
        if (imported > 0) {
            save()
            render()
            Toast.makeText(this, "$imported musique(s) importée(s).", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment
    }

    private fun addFromLibrary() {
        if (tracks.isEmpty()) {
            Toast.makeText(this, "Importe d'abord des fichiers audio.", Toast.LENGTH_SHORT).show()
            return
        }
        val choices = tracks.map { it.title }.toTypedArray()
        val selected = BooleanArray(tracks.size) { i -> playlists[selectedPlaylist]?.contains(tracks[i].id) == true }
        AlertDialog.Builder(this).setTitle("Ajouter des morceaux")
            .setMultiChoiceItems(choices, selected) { _, which, checked -> selected[which] = checked }
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer") { _, _ ->
                val list = playlists[selectedPlaylist] ?: mutableListOf<String>().also { playlists[selectedPlaylist] = it }
                tracks.forEachIndexed { i, track ->
                    if (selected[i] && !list.contains(track.id)) list.add(track.id)
                    if (!selected[i]) list.remove(track.id)
                }
                save(); render()
            }.show()
    }

    private fun playCurrent(index: Int) {
        val list = (playlists[selectedPlaylist] ?: emptyList()).mapNotNull { id -> tracks.find { it.id == id } }
        if (list.isEmpty()) return
        val start = index.coerceIn(0, list.lastIndex)
        val paths = list.map { File(File(filesDir, "music"), it.file).absolutePath }.toTypedArray()
        val titles = list.map { it.title }.toTypedArray()
        val intent = Intent(this, PlaybackKeepAliveService::class.java).apply {
            action = PlaybackKeepAliveService.ACTION_PLAY_QUEUE
            putExtra(PlaybackKeepAliveService.EXTRA_PATHS, paths)
            putExtra(PlaybackKeepAliveService.EXTRA_TITLES, titles)
            putExtra(PlaybackKeepAliveService.EXTRA_INDEX, start)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    private fun createPlaylist() {
        val input = EditText(this).apply { hint = "Nom de la playlist" }
        AlertDialog.Builder(this).setTitle("Nouvelle playlist").setView(input)
            .setNegativeButton("Annuler", null).setPositiveButton("Créer") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty() && !playlists.containsKey(name)) {
                    playlists[name] = mutableListOf(); selectedPlaylist = name; save(); render()
                } else Toast.makeText(this, "Nom vide ou déjà utilisé.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun renameOrDeletePlaylist(name: String) {
        val options = arrayOf("Renommer", "Supprimer")
        AlertDialog.Builder(this).setTitle(name).setItems(options) { _, which ->
            if (which == 0) {
                val input = EditText(this).apply { setText(name) }
                AlertDialog.Builder(this).setTitle("Renommer la playlist").setView(input)
                    .setNegativeButton("Annuler", null).setPositiveButton("Valider") { _, _ ->
                        val newName = input.text.toString().trim()
                        if (newName.isNotEmpty() && !playlists.containsKey(newName)) {
                            val items = playlists.remove(name) ?: mutableListOf()
                            playlists[newName] = items
                            if (selectedPlaylist == name) selectedPlaylist = newName
                            save(); render()
                        }
                    }.show()
            } else if (playlists.size > 1) {
                AlertDialog.Builder(this).setMessage("Supprimer la playlist « $name » ?")
                    .setNegativeButton("Annuler", null).setPositiveButton("Supprimer") { _, _ ->
                        playlists.remove(name)
                        if (selectedPlaylist == name) selectedPlaylist = playlists.keys.first()
                        save(); render()
                    }.show()
            } else Toast.makeText(this, "Il faut garder au moins une playlist.", Toast.LENGTH_SHORT).show()
        }.show()
    }

    private fun save() {
        val lib = JSONArray()
        tracks.forEach { lib.put(JSONObject().put("id", it.id).put("title", it.title).put("file", it.file)) }
        val lists = JSONArray()
        playlists.forEach { (name, ids) -> lists.put(JSONObject().put("name", name).put("ids", JSONArray(ids))) }
        prefs.edit().putString("library", lib.toString()).putString("playlists", lists.toString())
            .putString("selected", selectedPlaylist).apply()
    }

    private fun loadLibrary() {
        try {
            val lib = JSONArray(prefs.getString("library", "[]"))
            for (i in 0 until lib.length()) {
                val o = lib.getJSONObject(i)
                val file = o.getString("file")
                if (File(File(filesDir, "music"), file).exists()) tracks.add(Track(o.getString("id"), o.getString("title"), file))
            }
            val lists = JSONArray(prefs.getString("playlists", "[]"))
            for (i in 0 until lists.length()) {
                val o = lists.getJSONObject(i)
                val ids = o.getJSONArray("ids")
                playlists[o.getString("name")] = MutableList(ids.length()) { j -> ids.getString(j) }
                    .filter { id -> tracks.any { it.id == id } }.toMutableList()
            }
            selectedPlaylist = prefs.getString("selected", "Favoris") ?: "Favoris"
        } catch (_: Exception) {
            tracks.clear(); playlists.clear()
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 81)
        }
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size.toFloat(); setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun button(value: String, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; setTextColor(0xFF101510.toInt())
        background = rounded(0xFF9CEB54.toInt(), 14)
        setOnClickListener { action() }
    }

    private fun chip(value: String, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = rounded(0xFF303A33.toInt(), 18)
        setOnClickListener { action() }
    }

    private fun iconButton(icon: String, action: () -> Unit): PlayerIconView = PlayerIconView(this, icon).apply {
        setOnClickListener { action() }
    }

    private class PlayerIconView(context: Context, private val icon: String) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2.2f
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        var mode: Int = 0
            set(value) { field = value; invalidate() }
        var active: Boolean = false
            set(value) { field = value; invalidate() }
        private val density = resources.displayMetrics.density
        init {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            background = GradientDrawable().apply { setColor(Color.rgb(48,58,51)); cornerRadius = dp(14).toFloat() }
            isClickable = true; isFocusable = true
            contentDescription = when(icon) { "previous" -> "Précédent"; "next" -> "Suivant"; "play" -> "Lecture ou pause"; "stop" -> "Arrêter"; "repeat" -> "Répétition"; else -> "Lecture aléatoire" }
        }
        private fun dp(v:Int) = (v*density).toInt()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val old = paint.color
            paint.color = if ((icon == "repeat" && mode != 0) || (icon == "shuffle" && active)) Color.rgb(156,235,84) else Color.WHITE
            paint.style = Paint.Style.STROKE
            val cx = width/2f; val cy = height/2f; val s = density
            fun line(x1:Float,y1:Float,x2:Float,y2:Float) = canvas.drawLine(cx+x1*s,cy+y1*s,cx+x2*s,cy+y2*s,paint)
            fun arrow(points: Array<Pair<Float,Float>>) { val p=Path(); p.moveTo(cx+points[0].first*s,cy+points[0].second*s); for(i in 1 until points.size) p.lineTo(cx+points[i].first*s,cy+points[i].second*s); canvas.drawPath(p,paint) }
            when(icon) {
                "play" -> { paint.style=Paint.Style.FILL; val p=Path().apply { moveTo(cx-4*s,cy-7*s); lineTo(cx+7*s,cy); lineTo(cx-4*s,cy+7*s); close() }; canvas.drawPath(p,paint) }
                "stop" -> { paint.style=Paint.Style.FILL; canvas.drawRoundRect(cx-6*s,cy-6*s,cx+6*s,cy+6*s,1.5f*s,1.5f*s,paint) }
                "previous" -> { paint.style=Paint.Style.FILL; canvas.drawRect(cx-9*s,cy-7*s,cx-7*s,cy+7*s,paint); val p=Path().apply { moveTo(cx+5*s,cy-7*s); lineTo(cx-5*s,cy); lineTo(cx+5*s,cy+7*s); close() }; canvas.drawPath(p,paint) }
                "next" -> { paint.style=Paint.Style.FILL; canvas.drawRect(cx+7*s,cy-7*s,cx+9*s,cy+7*s,paint); val p=Path().apply { moveTo(cx-5*s,cy-7*s); lineTo(cx+5*s,cy); lineTo(cx-5*s,cy+7*s); close() }; canvas.drawPath(p,paint) }
                "repeat" -> {
                    val p=Path().apply { moveTo(cx-8*s,cy-3*s); lineTo(cx-8*s,cy-6*s); quadTo(cx-8*s,cy-9*s,cx-5*s,cy-9*s); lineTo(cx+5*s,cy-9*s); lineTo(cx+3*s,cy-12*s); moveTo(cx+5*s,cy-9*s); lineTo(cx+3*s,cy-6*s); moveTo(cx+8*s,cy+3*s); lineTo(cx+8*s,cy+6*s); quadTo(cx+8*s,cy+9*s,cx+5*s,cy+9*s); lineTo(cx-5*s,cy+9*s); lineTo(cx-3*s,cy+6*s); moveTo(cx-5*s,cy+9*s); lineTo(cx-3*s,cy+12*s) }; canvas.drawPath(p,paint)
                    if(mode==2) { paint.style=Paint.Style.FILL; paint.textSize=8*s; paint.typeface=Typeface.DEFAULT_BOLD; canvas.drawText("1",cx-2.5f*s,cy+3*s,paint) }
                }
                "shuffle" -> {
                    val p=Path().apply { moveTo(cx-9*s,cy-7*s); lineTo(cx-5*s,cy-7*s); lineTo(cx+5*s,cy+7*s); lineTo(cx+9*s,cy+7*s); moveTo(cx+5*s,cy+3*s); lineTo(cx+9*s,cy+7*s); lineTo(cx+5*s,cy+11*s); moveTo(cx-9*s,cy+7*s); lineTo(cx-5*s,cy+7*s); lineTo(cx+5*s,cy-7*s); lineTo(cx+9*s,cy-7*s); moveTo(cx+5*s,cy-11*s); lineTo(cx+9*s,cy-7*s); lineTo(cx+5*s,cy-3*s) }; canvas.drawPath(p,paint)
                }
            }
            paint.color=old; paint.style=Paint.Style.STROKE
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object { private const val REQUEST_AUDIO = 402 }
}
