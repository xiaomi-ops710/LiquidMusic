package com.amiami.liquidmusic.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.ui.icons.LiquidMusicIconResolver
import dev.liquiddroid.compose.GlassSettings
import dev.liquiddroid.compose.LiquidDroidApp
import dev.liquiddroid.liquid.GlassAppearance
import io.github.neoruaa.glasmio.glass.render.configureGlassDynamicRange
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider

@Immutable
data class AccentOption(
    val id: String,
    val label: String,
    val color: Color,
)

/** Accent palette ported from legacy-web/app.js (`ACCS`). */
val LiquidMusicAccents: List<AccentOption> = listOf(
    AccentOption("crimson", "Crimson", Color(0xFFFA2D48)),
    AccentOption("pink", "Pink", Color(0xFFFF375F)),
    AccentOption("orange", "Orange", Color(0xFFFF9F0A)),
    AccentOption("blue", "Blue", Color(0xFF0A84FF)),
    AccentOption("purple", "Purple", Color(0xFFBF5AF2)),
    AccentOption("green", "Green", Color(0xFF30D158)),
)

@Immutable
data class LiquidMusicThemeState(
    val appearance: GlassAppearance = GlassAppearance.System,
    val accent: Color = LiquidMusicAccents.first().color,
    val refraction: Boolean = true,
    val reducedTransparency: Boolean = false,
    val adaptiveColor: Boolean = true,
    val diffusion: Float = 0.5f,
    val haptics: Boolean = true,
    val strongHaptics: Boolean = false,
    val hdrHighlights: Boolean = false,
) {
    fun toGlassSettings(): GlassSettings = GlassSettings(
        appearance = appearance,
        reducedTransparency = reducedTransparency,
        refraction = refraction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
        adaptiveColor = adaptiveColor,
        diffusion = diffusion,
        haptics = haptics,
    )
}

fun parseAccentColor(hex: String): Color {
    val trimmed = hex.trim()
    if (!AppSettings.HEX_COLOR_REGEX.matches(trimmed)) {
        return LiquidMusicAccents.first().color
    }
    val rgb = trimmed.removePrefix("#").toLongOrNull(16)
        ?: return LiquidMusicAccents.first().color
    return Color(0xFF000000L or rgb)
}

fun AppSettings.toLiquidMusicThemeState(): LiquidMusicThemeState = LiquidMusicThemeState(
    appearance = when (appearance) {
        AppearanceMode.AUTO -> GlassAppearance.System
        AppearanceMode.LIGHT -> GlassAppearance.Light
        AppearanceMode.DARK -> GlassAppearance.Dark
    },
    accent = parseAccentColor(accentHex),
    refraction = glassRefractionEnabled,
    reducedTransparency = reducedTransparency,
    adaptiveColor = adaptiveColor,
    diffusion = liquidDroidDiffusion,
    haptics = hapticsEnabled,
    strongHaptics = strongHaptics,
    hdrHighlights = hdrHighlights,
)

@Composable
fun LiquidMusicTheme(
    state: LiquidMusicThemeState = LiquidMusicThemeState(),
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (state.appearance) {
        GlassAppearance.System -> systemDark
        GlassAppearance.Light -> false
        GlassAppearance.Dark -> true
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = state.accent,
            onPrimary = Color.White,
            secondary = state.accent,
            onSecondary = Color.White,
            background = Color(0xFF000000),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF1C1C1E),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF2C2C2E),
            onSurfaceVariant = Color(0x9EEBEBF5),
            outline = Color(0x8C545458),
            error = Color(0xFFFF453A),
        )
    } else {
        lightColorScheme(
            primary = state.accent,
            onPrimary = Color.White,
            secondary = state.accent,
            onSecondary = Color.White,
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF000000),
            surface = Color(0xFFF2F2F7),
            onSurface = Color(0xFF000000),
            surfaceVariant = Color(0xFFE5E5EA),
            onSurfaceVariant = Color(0xA33C3C43),
            outline = Color(0x293C3C43),
            error = Color(0xFFFF3B30),
        )
    }

    val window = LocalActivity.current?.window
    LaunchedEffect(window, isDark) {
        window?.let {
            val controller = WindowCompat.getInsetsController(it, it.decorView)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }
    val enableHdr = state.hdrHighlights && !state.reducedTransparency &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    LaunchedEffect(window, enableHdr) {
        window?.let { configureGlassDynamicRange(it, enableHdr) }
    }

    MaterialTheme(colorScheme = colorScheme) {
        GlasmioIconProvider(resolver = LiquidMusicIconResolver) {
            LiquidDroidApp(
                settings = state.toGlassSettings(),
                strongHaptics = state.strongHaptics,
                preserveMaterialTheme = true,
                content = content,
            )
        }
    }
}
