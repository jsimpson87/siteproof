package app.siteproof

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.siteproof.ui.SiteproofApp
import app.siteproof.ui.theme.SiteproofTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SiteproofTheme {
                SiteproofApp((application as SiteproofApplication).container)
            }
        }
    }
}
