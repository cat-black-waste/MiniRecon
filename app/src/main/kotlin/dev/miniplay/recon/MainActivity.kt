package dev.miniplay.recon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.miniplay.recon.core.AppState
import dev.miniplay.recon.core.Geo
import dev.miniplay.recon.core.Store
import dev.miniplay.recon.ui.AppRoot
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Geo.init(applicationContext)
        val store = Store(applicationContext)
        setContent {
            MiuixTheme(
                controller = remember { ThemeController(ColorSchemeMode.System) },
            ) {
                val state = remember { AppState(store) }
                AppRoot(state)
            }
        }
    }
}
