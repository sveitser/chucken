package dev.canto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.canto.ui.CantoTheme
import dev.canto.ui.Screens

class MainActivity : ComponentActivity() {
    private val model: CantoViewModel by viewModels {
        viewModelFactory { initializer { CantoViewModel(application) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val loaded = settings ?: return@setContent
            val dark = when (loaded.theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // Status bar icons follow the app's theme, which may differ from the phone's.
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = SystemBarStyle.auto(clear, clear) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            // The surface is what shows between two screens. The window behind it is always neon.
            CantoTheme(dark, loaded.language, loaded.colors) { Surface { Screens(model, loaded) } }
        }
    }

    override fun onStart() {
        super.onStart()
        model.onStart()
    }

    override fun onResume() {
        super.onResume()
        model.onResume()
    }

    override fun onStop() {
        model.onStop()
        super.onStop()
    }

    override fun onPause() {
        model.onPause()
        super.onPause()
    }
}
