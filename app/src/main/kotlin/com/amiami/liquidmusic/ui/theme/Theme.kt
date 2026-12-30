package com.amiami.liquidmusic.ui.theme

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.ArtworkCornerStyle
import com.amiami.liquidmusic.domain.model.ArtworkQuality
import com.amiami.liquidmusic.ui.icons.LiquidMusicIconResolver
import dev.liquiddroid.compose.GlassSettings
import dev.liquiddroid.compose.LiquidDroidApp
import dev.liquiddroid.liquid.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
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
    AccentOption("crimson", "クリムゾン", Color(0xFFFA2D48)),
    AccentOption("pink", "ピンク", Color(0xFFFF375F)),
    AccentOption("orange", "オレンジ", Color(0xFFFF9F0A)),
    AccentOption("blue", "ブルー", Color(0xFF0A84FF)),
    AccentOption("purple", "パープル", Color(0xFFBF5AF2)),
    AccentOption("green", "グリーン", Color(0xFF30D158)),
)

@Immutable
data class ArtworkDisplayPolicy(
    val quality: ArtworkQuality = ArtworkQuality.HIGH,
    val cornerScale: Float = 1.0f,
)

val LocalArtworkDisplayPolicy = staticCompositionLocalOf { ArtworkDisplayPolicy() }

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
    val fontScale: Float = 1.0f,
    val boldText: Boolean = false,
    val artworkQuality: ArtworkQuality = ArtworkQuality.HIGH,
    val artworkCornerStyle: ArtworkCornerStyle = ArtworkCornerStyle.STANDARD,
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
    fontScale = fontScale.coerceIn(0.85f, 1.30f),
    boldText = boldText,
    artworkQuality = artworkQuality,
    artworkCornerStyle = artworkCornerStyle,
)

private fun TextStyle.bolder(): TextStyle {
    val current = fontWeight ?: FontWeight.Normal
    val next = when {
        current.weight < FontWeight.Medium.weight -> FontWeight.SemiBold
        current.weight < FontWeight.Bold.weight -> FontWeight.Bold
        else -> FontWeight.ExtraBold
    }
    return copy(fontWeight = next)
}

private fun Typography.withBoldText(enabled: Boolean): Typography {
    if (!enabled) return this
    return Typography(
        displayLarge = displayLarge.bolder(),
        displayMedium = displayMedium.bolder(),
        displaySmall = displaySmall.bolder(),
        headlineLarge = headlineLarge.bolder(),
        headlineMedium = headlineMedium.bolder(),
        headlineSmall = headlineSmall.bolder(),
        titleLarge = titleLarge.bolder(),
        titleMedium = titleMedium.bolder(),
        titleSmall = titleSmall.bolder(),
        bodyLarge = bodyLarge.bolder(),
        bodyMedium = bodyMedium.bolder(),
        bodySmall = bodySmall.bolder(),
        labelLarge = labelLarge.bolder(),
        labelMedium = labelMedium.bolder(),
        labelSmall = labelSmall.bolder(),
    )
}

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

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity.density, baseDensity.fontScale, state.fontScale) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * state.fontScale.coerceIn(0.85f, 1.30f))
                .coerceIn(0.80f, 1.80f),
        )
    }
    val baseTypography = MaterialTheme.typography
    val typography = remember(baseTypography, state.boldText) {
        baseTypography.withBoldText(state.boldText)
    }
    val artworkPolicy = remember(state.artworkQuality, state.artworkCornerStyle) {
        ArtworkDisplayPolicy(
            quality = state.artworkQuality,
            cornerScale = state.artworkCornerStyle.radiusScale,
        )
    }

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalArtworkDisplayPolicy provides artworkPolicy,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
        ) {
            GlasmioIconProvider(resolver = LiquidMusicIconResolver) {
                LiquidDroidApp(
                    settings = state.toGlassSettings(),
                    strongHaptics = state.strongHaptics,
                    preserveMaterialTheme = true,
                ) {
                    val glassColors = LocalGlassColors.current
                    val themedGlassColors = remember(glassColors, state.accent) {
                        glassColors.copy(accent = state.accent)
                    }
                    CompositionLocalProvider(LocalGlassColors provides themedGlassColors) {
                        content()
                    }
                }
            }
        }
    }
}
