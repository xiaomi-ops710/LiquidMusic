package com.amiami.liquidmusic.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.neoruaa.glasmio.core.GlassAppearance as GlasmioGlassAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassSurfacePolicyTest {

    @Test
    fun controlLensAppearancePreservesAuthenticLiquidGlassInLightAndDarkModes() {
        val enabledBase = GlasmioGlassAppearance(
            liquidGlassEnabled = true,
            reduceTransparency = false,
            adaptiveColorScheme = true,
            glassDiffusion = 0.5f,
        )

        val lightResult = resolveControlLensAppearance(enabledBase, isDark = false)
        assertTrue(lightResult.liquidGlassEnabled)
        assertTrue(lightResult.usesBackdrop)

        val darkResult = resolveControlLensAppearance(enabledBase, isDark = true)
        assertTrue(darkResult.liquidGlassEnabled)
        assertTrue(darkResult.usesBackdrop)

        val disabledBase = enabledBase.copy(liquidGlassEnabled = false)
        assertFalse(resolveControlLensAppearance(disabledBase, isDark = false).liquidGlassEnabled)
        assertFalse(resolveControlLensAppearance(disabledBase, isDark = true).liquidGlassEnabled)
    }

    @Test
    fun previewGlassColorsAdaptForLightDarkClearTintedAndReducedTransparency() {
        val lightClear = resolvePreviewGlassColors(
            isDark = false,
            clearTintFraction = 0f,
            reducedTransparency = false,
            adaptiveColor = true,
        )
        assertTrue(lightClear.useClearRecipe)
        assertEquals(Color.White, lightClear.tintColor)
        assertEquals(0f, lightClear.tintAlpha, 0.0001f)
        assertEquals(Color(0xFF141518), lightClear.foregroundColor)

        val lightClearNoAdaptive = resolvePreviewGlassColors(
            isDark = false,
            clearTintFraction = 0.1f,
            reducedTransparency = false,
            adaptiveColor = false,
        )
        assertEquals(Color.White, lightClearNoAdaptive.foregroundColor)

        val lightTinted = resolvePreviewGlassColors(
            isDark = false,
            clearTintFraction = 0.9f,
            reducedTransparency = false,
            adaptiveColor = true,
        )
        assertFalse(lightTinted.useClearRecipe)
        assertEquals(Color.White, lightTinted.tintColor)
        assertTrue(lightTinted.tintAlpha > 0.35f)
        assertEquals(Color.White, lightTinted.foregroundColor)

        val darkClear = resolvePreviewGlassColors(
            isDark = true,
            clearTintFraction = 0f,
            reducedTransparency = false,
            adaptiveColor = true,
        )
        assertTrue(darkClear.useClearRecipe)
        assertEquals(Color(0xFF141416), darkClear.tintColor)
        assertEquals(0f, darkClear.tintAlpha, 0.0001f)
        assertEquals(Color.White, darkClear.foregroundColor)

        val darkReduced = resolvePreviewGlassColors(
            isDark = true,
            clearTintFraction = 0f,
            reducedTransparency = true,
            adaptiveColor = true,
        )
        assertFalse(darkReduced.useClearRecipe)
        assertEquals(0.72f, darkReduced.tintAlpha, 0.0001f)
    }

    @Test
    fun settingsInfoRowPolicyStacksLongValuesAndKeepsShortPairsInline() {
        assertTrue(
            SettingsInfoRowPolicy.shouldStack(
                title = "静的ショートカット",
                value = "検索 / ライブラリ / お気に入り / 最近再生",
            ),
        )
        assertTrue(
            SettingsInfoRowPolicy.shouldStack(
                title = "パッケージ ID",
                value = "com.amiami.liquidmusic",
            ),
        )
        assertTrue(
            SettingsInfoRowPolicy.shouldStack(
                title = "登録済みサーバー",
                value = "Piped 12件 · Invidious 8件",
            ),
        )
        assertFalse(
            SettingsInfoRowPolicy.shouldStack(
                title = "通知の許可状態",
                value = "許可済み",
            ),
        )
        assertFalse(
            SettingsInfoRowPolicy.shouldStack(
                title = "アプリ名",
                value = "LiquidMusic",
            ),
        )
        assertFalse(
            SettingsInfoRowPolicy.shouldStack(
                title = "電池最適化",
                value = "標準",
            ),
        )
    }

    @Test
    fun shellBackdropPolicyRoutesEqualizerToActiveSurface() {
        assertEquals(
            ShellBackdropTarget.SETTINGS,
            ShellBackdropPolicy.resolveEqualizerBackdropTarget(nowPlayingOpen = false, settingsOpen = true),
        )
        assertEquals(
            ShellBackdropTarget.SETTINGS,
            ShellBackdropPolicy.resolveEqualizerBackdropTarget(nowPlayingOpen = true, settingsOpen = true),
        )
        assertEquals(
            ShellBackdropTarget.NOW_PLAYING,
            ShellBackdropPolicy.resolveEqualizerBackdropTarget(nowPlayingOpen = true, settingsOpen = false),
        )
        assertEquals(
            ShellBackdropTarget.MAIN_BAR,
            ShellBackdropPolicy.resolveEqualizerBackdropTarget(nowPlayingOpen = false, settingsOpen = false),
        )
    }

    @Test
    fun shellBackdropPolicyRoutesToastsAndModalsWithConsistentPriority() {
        assertEquals(
            ShellBackdropTarget.SETTINGS,
            ShellBackdropPolicy.resolveToastBackdropTarget(
                nowPlayingOpen = true,
                settingsOpen = true,
                isSearching = true,
                hasSearchQuery = true,
            ),
        )
        assertEquals(
            ShellBackdropTarget.NOW_PLAYING,
            ShellBackdropPolicy.resolveToastBackdropTarget(
                nowPlayingOpen = true,
                settingsOpen = false,
                isSearching = true,
                hasSearchQuery = true,
            ),
        )
        assertEquals(
            ShellBackdropTarget.SEARCH_RESULTS,
            ShellBackdropPolicy.resolveToastBackdropTarget(
                nowPlayingOpen = false,
                settingsOpen = false,
                isSearching = true,
                hasSearchQuery = true,
            ),
        )
        assertEquals(
            ShellBackdropTarget.MAIN_CONTENT,
            ShellBackdropPolicy.resolveToastBackdropTarget(
                nowPlayingOpen = false,
                settingsOpen = false,
                isSearching = true,
                hasSearchQuery = false,
            ),
        )
        assertEquals(
            ShellBackdropTarget.MAIN_BAR,
            ShellBackdropPolicy.resolveModalBackdropTarget(
                nowPlayingOpen = false,
                settingsOpen = false,
                isSearching = false,
                hasSearchQuery = false,
            ),
        )
    }

    @Test
    fun segmentPillStyleNeverBlackensInLightOrDarkMode() {
        val light = resolveSegmentPillStyle(isDark = false)
        assertTrue("Light pill must be bright frosted white", light.pillTopColor.luminance() > 0.85f)
        assertTrue(light.pillBottomColor.luminance() > 0.85f)
        assertTrue("Light selected text must be dark ink", light.selectedTextColor.luminance() < 0.05f)
        assertEquals(1f, light.pillTopColor.alpha, 0.0001f)

        val dark = resolveSegmentPillStyle(isDark = true)
        assertTrue("Dark pill must float above #1C1C1E cards", dark.pillTopColor.luminance() > 0.08f)
        assertTrue(dark.pillBottomColor.luminance() > 0.04f)
        assertTrue(dark.pillTopColor.luminance() > dark.pillBottomColor.luminance())
        assertTrue("Dark selected text must be crisp white", dark.selectedTextColor.luminance() > 0.90f)
        assertTrue(dark.pillTopColor.alpha >= 0.90f)
    }

    @Test
    fun tabPillStyleNeverBlackensAndPreservesAccent() {
        val accent = Color(0xFFFA2D48)

        val light = resolveTabPillStyle(isDark = false, accent = accent)
        assertTrue("Light tab pill must be bright translucent frost", light.pillTopColor.luminance() > 0.85f)
        assertTrue(light.pillTopColor.alpha in 0.65f..0.90f)
        assertEquals(accent, light.selectedTextColor)
        assertTrue(light.unselectedTextColor.luminance() < 0.05f)

        val dark = resolveTabPillStyle(isDark = true, accent = accent)
        assertTrue("Dark tab pill must be light translucent frost", dark.pillTopColor.luminance() > 0.85f)
        assertTrue(dark.pillTopColor.alpha in 0.18f..0.35f)
        assertEquals(accent, dark.selectedTextColor)
        assertTrue(dark.unselectedTextColor.luminance() > 0.90f)
    }
}
