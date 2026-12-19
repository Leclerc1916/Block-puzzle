package fr.tuneshelf.spotifywidget.widget
import android.app.Activity
import android.content.Intent
import android.os.Bundle
class SpotifyWidgetHomeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, SpotifyWidgetConfigActivity::class.java))
        finish()
    }
}
