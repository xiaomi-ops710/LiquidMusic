package com.amiami.liquidmusic

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.system.AppShortcutsManager
import com.amiami.liquidmusic.system.ShortcutLaunchRequest
import com.amiami.liquidmusic.ui.shell.LiquidMusicAppShell
import com.amiami.liquidmusic.ui.theme.LiquidMusicTheme
import com.amiami.liquidmusic.ui.theme.toLiquidMusicThemeState
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingShortcut = MutableStateFlow<ShortcutLaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState != null && Build.VERSION.SDK_INT == Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // Workaround from LiquidDroid GalleryActivity for API 35 inset loss after Activity.recreate().
            @Suppress("DEPRECATION")
            with(window.decorView) {
                systemUiVisibility = systemUiVisibility or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            }
        }
        AppShortcutsManager.parseLaunchIntent(intent)?.let { req ->
            pendingShortcut.value = req
        }
        val container = (application as LiquidMusicApplication).container
        setContent {
            val settings by container.settingsDataStore.settingsFlow.collectAsState(initial = AppSettings())
            val shortcutRequest by pendingShortcut.collectAsState()
            LiquidMusicTheme(state = settings.toLiquidMusicThemeState()) {
                LiquidMusicAppShell(
                    container = container,
                    settings = settings,
                    shortcutRequest = shortcutRequest,
                    onConsumeShortcutRequest = { pendingShortcut.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppShortcutsManager.parseLaunchIntent(intent)?.let { req ->
            pendingShortcut.value = req
        }
    }
}
