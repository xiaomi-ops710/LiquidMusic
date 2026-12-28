package com.amiami.liquidmusic

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.amiami.liquidmusic.ui.Phase0VerificationScreen
import com.amiami.liquidmusic.ui.theme.LiquidMusicAccents
import com.amiami.liquidmusic.ui.theme.LiquidMusicTheme
import com.amiami.liquidmusic.ui.theme.LiquidMusicThemeState
import dev.liquiddroid.liquid.GlassAppearance

class MainActivity : ComponentActivity() {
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
        setContent {
            var appearanceOrdinal by rememberSaveable { mutableIntStateOf(GlassAppearance.System.ordinal) }
            var accentIndex by rememberSaveable { mutableIntStateOf(0) }
            var refraction by rememberSaveable { mutableStateOf(true) }
            var reducedTransparency by rememberSaveable { mutableStateOf(false) }
            var haptics by rememberSaveable { mutableStateOf(true) }
            var strongHaptics by rememberSaveable { mutableStateOf(false) }

            val themeState = LiquidMusicThemeState(
                appearance = GlassAppearance.entries.getOrElse(appearanceOrdinal) { GlassAppearance.System },
                accent = LiquidMusicAccents.getOrElse(accentIndex) { LiquidMusicAccents.first() }.color,
                refraction = refraction,
                reducedTransparency = reducedTransparency,
                haptics = haptics,
                strongHaptics = strongHaptics,
            )

            LiquidMusicTheme(state = themeState) {
                Phase0VerificationScreen(
                    themeState = themeState,
                    onThemeChange = { next ->
                        appearanceOrdinal = next.appearance.ordinal
                        accentIndex = LiquidMusicAccents.indexOfFirst { it.color == next.accent }.coerceAtLeast(0)
                        refraction = next.refraction
                        reducedTransparency = next.reducedTransparency
                        haptics = next.haptics
                        strongHaptics = next.strongHaptics
                    },
                )
            }
        }
    }
}
