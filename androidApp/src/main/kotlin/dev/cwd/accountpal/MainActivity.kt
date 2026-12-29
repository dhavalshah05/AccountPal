package dev.cwd.accountpal

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.cwd.accountpal.ui.PlaceholderScreen
import dev.cwd.accountpal.ui.theme.AccountPalTheme
import dev.cwd.accountpal.ui.theme.useDarkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Preserve the appearance setting written by the React Native app.
        val preference = getSharedPreferences("appearance", MODE_PRIVATE).getString("theme", null)
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val dark = useDarkTheme(preference, nightMode == Configuration.UI_MODE_NIGHT_YES)
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)

        setContent {
            AccountPalTheme(dark) {
                PlaceholderScreen()
            }
        }
    }
}
