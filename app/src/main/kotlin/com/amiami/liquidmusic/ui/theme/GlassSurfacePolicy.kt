package com.amiami.liquidmusic.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.core.GlassAppearance as GlasmioGlassAppearance

/**
 * Pure policy for Light/Dark glass rendering, preview styling, backdrop routing, and responsive
 * Settings row layout across LiquidMusic.
 *
 * Authentic LiquidDroid Liquid Glass (including press/long-press lens deformation) is preserved
 * in both Light and Dark modes. Light-mode blackening and switch border distortion are solved at
 * their root cause by ensuring every card/surface provides opaque padded control-lens pixels
 * (`rememberControlLensColorBackdrop` + `Modifier.glasmioControlBackground`) and by keeping
 * `GlasmioAdaptiveNavigationScaffold` and `GlasmioNavigationScaffold` on separate `LayerBackdrop`s.
 */
@Immutable
data class PreviewGlassStyle(
    val useClearRecipe: Boolean,
    val tintColor: Color,
    val tintAlpha: Float,
    val foregroundColor: Color,
    val secondaryForegroundColor: Color,
    val badgeBackgroundColor: Color,
    val badgeForegroundColor: Color,
)

enum class ShellBackdropTarget {
    MAIN_BAR,
    MAIN_CONTENT,
    SEARCH_RESULTS,
    SETTINGS,
    NOW_PLAYING,
}

/**
 * Preserves the caller's authentic [GlasmioGlassAppearance] across both Light and Dark modes
 * without disabling `liquidGlassEnabled`.
 */
fun resolveControlLensAppearance(
    base: GlasmioGlassAppearance,
    isDark: Boolean,
): GlasmioGlassAppearance = base

fun resolvePreviewGlassColors(
    isDark: Boolean,
    clearTintFraction: Float,
    reducedTransparency: Boolean,
    adaptiveColor: Boolean,
): PreviewGlassStyle {
    val clamped = clearTintFraction.coerceIn(0f, 1f)
    val useClearRecipe = !reducedTransparency && clamped < 0.45f
    val tintAlpha = when {
        reducedTransparency -> if (isDark) 0.72f else 0.78f
        else -> (clamped * 0.44f).coerceIn(0f, 0.44f)
    }
    val tintColor = if (isDark) Color(0xFF141416) else Color.White
    val useDarkInk = !isDark && adaptiveColor && (reducedTransparency || clamped < 0.85f)
    val foregroundColor = if (useDarkInk) Color(0xFF141518) else Color.White
    val secondaryForegroundColor = if (useDarkInk) {
        Color(0xFF141518).copy(alpha = 0.74f)
    } else {
        Color.White.copy(alpha = 0.86f)
    }
    val badgeBg = if (isDark) {
        Color.Black.copy(alpha = 0.46f)
    } else {
        Color.White.copy(alpha = 0.76f)
    }
    val badgeFg = if (isDark) Color.White else Color(0xFF141518)
    return PreviewGlassStyle(
        useClearRecipe = useClearRecipe,
        tintColor = tintColor,
        tintAlpha = tintAlpha,
        foregroundColor = foregroundColor,
        secondaryForegroundColor = secondaryForegroundColor,
        badgeBackgroundColor = badgeBg,
        badgeForegroundColor = badgeFg,
    )
}

/**
 * Color tokens for non-blackening frosted selection pills used by `LiquidMusicSegments` and
 * the phone/tablet navigation tab bars, replacing Glasmio's `NativeControlLens`
 * (`SegmentedIndicator` / `TabBarIndicator`) which renders pitch-black on API 37 HWUI.
 */
@Immutable
data class SelectionPillStyle(
    val trackColor: Color,
    val pillTopColor: Color,
    val pillBottomColor: Color,
    val rimTopColor: Color,
    val rimBottomColor: Color,
    val selectedTextColor: Color,
    val unselectedTextColor: Color,
    val shadowAlpha: Float,
)

fun resolveSegmentPillStyle(isDark: Boolean): SelectionPillStyle = if (isDark) {
    SelectionPillStyle(
        trackColor = Color.White.copy(alpha = 0.13f),
        pillTopColor = Color(0xFF56565C).copy(alpha = 0.94f),
        pillBottomColor = Color(0xFF424248).copy(alpha = 0.94f),
        rimTopColor = Color.White.copy(alpha = 0.34f),
        rimBottomColor = Color.White.copy(alpha = 0.08f),
        selectedTextColor = Color.White,
        unselectedTextColor = Color.White.copy(alpha = 0.68f),
        shadowAlpha = 0.24f,
    )
} else {
    SelectionPillStyle(
        trackColor = Color.Black.copy(alpha = 0.08f),
        pillTopColor = Color.White,
        pillBottomColor = Color(0xFFF3F4F7),
        rimTopColor = Color.White.copy(alpha = 0.95f),
        rimBottomColor = Color.Black.copy(alpha = 0.06f),
        selectedTextColor = Color(0xFF111114),
        unselectedTextColor = Color(0xFF3C3C43).copy(alpha = 0.72f),
        shadowAlpha = 0.12f,
    )
}

fun resolveTabPillStyle(isDark: Boolean, accent: Color): SelectionPillStyle = if (isDark) {
    SelectionPillStyle(
        trackColor = Color.Transparent,
        pillTopColor = Color.White.copy(alpha = 0.24f),
        pillBottomColor = Color.White.copy(alpha = 0.14f),
        rimTopColor = Color.White.copy(alpha = 0.36f),
        rimBottomColor = Color.White.copy(alpha = 0.08f),
        selectedTextColor = accent,
        unselectedTextColor = Color.White.copy(alpha = 0.80f),
        shadowAlpha = 0.18f,
    )
} else {
    SelectionPillStyle(
        trackColor = Color.Transparent,
        pillTopColor = Color.White.copy(alpha = 0.78f),
        pillBottomColor = Color(0xFFEBECEF).copy(alpha = 0.62f),
        rimTopColor = Color.White.copy(alpha = 0.94f),
        rimBottomColor = Color.Black.copy(alpha = 0.08f),
        selectedTextColor = accent,
        unselectedTextColor = Color(0xFF111114).copy(alpha = 0.78f),
        shadowAlpha = 0.10f,
    )
}

/**
 * Pure layout rule ensuring Japanese info-row labels are never vertically crushed by long values
 * (e.g. `"静的ショートカット"` + `"検索 / ライブラリ / お気に入り / 最近再生"`).
 */
object SettingsInfoRowPolicy {
    const val MAX_INLINE_VALUE_CHARS = 14
    const val MAX_INLINE_COMBINED_CHARS = 22

    fun shouldStack(title: String, value: String): Boolean {
        val t = title.trim()
        val v = value.trim()
        return v.length > MAX_INLINE_VALUE_CHARS || (t.length + v.length) > MAX_INLINE_COMBINED_CHARS
    }
}

object ShellBackdropPolicy {
    fun resolveEqualizerBackdropTarget(
        nowPlayingOpen: Boolean,
        settingsOpen: Boolean,
    ): ShellBackdropTarget = when {
        settingsOpen -> ShellBackdropTarget.SETTINGS
        nowPlayingOpen -> ShellBackdropTarget.NOW_PLAYING
        else -> ShellBackdropTarget.MAIN_BAR
    }

    fun resolveToastBackdropTarget(
        nowPlayingOpen: Boolean,
        settingsOpen: Boolean,
        isSearching: Boolean,
        hasSearchQuery: Boolean,
    ): ShellBackdropTarget = when {
        settingsOpen -> ShellBackdropTarget.SETTINGS
        nowPlayingOpen -> ShellBackdropTarget.NOW_PLAYING
        isSearching && hasSearchQuery -> ShellBackdropTarget.SEARCH_RESULTS
        isSearching -> ShellBackdropTarget.MAIN_CONTENT
        else -> ShellBackdropTarget.MAIN_BAR
    }

    fun resolveModalBackdropTarget(
        nowPlayingOpen: Boolean,
        settingsOpen: Boolean,
        isSearching: Boolean,
        hasSearchQuery: Boolean,
    ): ShellBackdropTarget = when {
        settingsOpen -> ShellBackdropTarget.SETTINGS
        nowPlayingOpen -> ShellBackdropTarget.NOW_PLAYING
        isSearching && hasSearchQuery -> ShellBackdropTarget.SEARCH_RESULTS
        isSearching -> ShellBackdropTarget.MAIN_CONTENT
        else -> ShellBackdropTarget.MAIN_BAR
    }
}
