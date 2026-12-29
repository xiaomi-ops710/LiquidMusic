package com.amiami.liquidmusic.ui.shell

import androidx.compose.ui.graphics.Color
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.ui.components.formatDurationMs
import com.amiami.liquidmusic.ui.nowplaying.NowPlayingDismissPolicy
import com.amiami.liquidmusic.ui.theme.LiquidMusicAccents
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import com.amiami.liquidmusic.ui.theme.toLiquidMusicThemeState
import dev.liquiddroid.liquid.GlassAppearance
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeLayoutMetricsTest {
    @Test
    fun navigationLayoutSwitchesAt600dpBreakpoint() {
        assertEquals(GlasmioNavigationLayout.BottomBar, ShellLayoutPolicy.resolveNavigationLayout(360, 800))
        assertEquals(GlasmioNavigationLayout.BottomBar, ShellLayoutPolicy.resolveNavigationLayout(412, 915))
        assertEquals(GlasmioNavigationLayout.BottomBar, ShellLayoutPolicy.resolveNavigationLayout(599, 900))
        assertEquals(GlasmioNavigationLayout.TopTabs, ShellLayoutPolicy.resolveNavigationLayout(600, 960))
        assertEquals(GlasmioNavigationLayout.TopTabs, ShellLayoutPolicy.resolveNavigationLayout(840, 1200))
        assertEquals(GlasmioNavigationLayout.TopTabs, ShellLayoutPolicy.resolveNavigationLayout(1280, 800))
    }

    @Test
    fun phoneDockSideMarginAdaptsToNarrowScreensAndLandscape() {
        assertEquals(14f, ShellLayoutPolicy.phoneDockSideMarginDp(360, isHorizontalPhoneBar = false), 0.01f)
        assertEquals(20f, ShellLayoutPolicy.phoneDockSideMarginDp(390, isHorizontalPhoneBar = false), 0.01f)
        assertEquals(20f, ShellLayoutPolicy.phoneDockSideMarginDp(412, isHorizontalPhoneBar = false), 0.01f)
        assertEquals(36f, ShellLayoutPolicy.phoneDockSideMarginDp(800, isHorizontalPhoneBar = true), 0.01f)
    }

    @Test
    fun listBottomPaddingAlwaysClearsExpandedChrome() {
        val gesturePhone = ChromeLayoutMetrics(
            isTablet = false,
            isHorizontalPhoneBar = false,
            isSearchActive = false,
            bottomSystemInsetDp = 24f,
            dockBottomMarginDp = 0f,
        )
        // 24 + 0 + 58 (dock) + 10 (gap) + 58 (mini) + 24 (breathing) = 174
        assertEquals(174f, gesturePhone.listBottomPaddingDp, 0.01f)

        val threeButtonPhone = gesturePhone.copy(bottomSystemInsetDp = 48f)
        assertEquals(198f, threeButtonPhone.listBottomPaddingDp, 0.01f)

        val searchPhone = gesturePhone.copy(isSearchActive = true)
        // 24 + 0 + 52 (search bar) + 10 (gap) + 58 (mini) + 24 (breathing) = 168
        assertEquals(168f, searchPhone.listBottomPaddingDp, 0.01f)

        val tablet = ChromeLayoutMetrics(
            isTablet = true,
            isHorizontalPhoneBar = false,
            isSearchActive = false,
            bottomSystemInsetDp = 24f,
            dockBottomMarginDp = 0f,
        )
        // 24 + 16 + 62 + 24 = 126
        assertEquals(126f, tablet.listBottomPaddingDp, 0.01f)

        val measuredOverride = gesturePhone.copy(measuredBottomChromeHeightDp = 180f)
        // max(150, 180) + 24 = 204
        assertEquals(204f, measuredOverride.listBottomPaddingDp, 0.01f)
    }

    @Test
    fun notificationPermissionRequestedOnlyOnApi33PlusWhenNotGrantedAndNotPrompted() {
        assertFalse(NotificationPermissionPolicy.shouldRequest(sdkInt = 31, isGranted = false, alreadyPrompted = false))
        assertFalse(NotificationPermissionPolicy.shouldRequest(sdkInt = 32, isGranted = false, alreadyPrompted = false))
        assertTrue(NotificationPermissionPolicy.shouldRequest(sdkInt = 33, isGranted = false, alreadyPrompted = false))
        assertTrue(NotificationPermissionPolicy.shouldRequest(sdkInt = 35, isGranted = false, alreadyPrompted = false))
        assertFalse(NotificationPermissionPolicy.shouldRequest(sdkInt = 33, isGranted = true, alreadyPrompted = false))
        assertFalse(NotificationPermissionPolicy.shouldRequest(sdkInt = 33, isGranted = false, alreadyPrompted = true))
    }

    @Test
    fun appSettingsMapsCleanlyToLiquidMusicThemeState() {
        val settings = AppSettings(
            appearance = AppearanceMode.DARK,
            accentHex = "#0A84FF",
            glassRefractionEnabled = false,
            reducedTransparency = true,
            glassBlur = 4.0f,
            hapticsEnabled = false,
            strongHaptics = true,
            hdrHighlights = true,
        )
        val theme = settings.toLiquidMusicThemeState()
        assertEquals(GlassAppearance.Dark, theme.appearance)
        assertEquals(Color(0xFF0A84FF), theme.accent)
        assertFalse(theme.refraction)
        assertTrue(theme.reducedTransparency)
        assertEquals(0.5f, theme.diffusion, 0.001f)
        assertFalse(theme.haptics)
        assertTrue(theme.strongHaptics)
        assertTrue(theme.hdrHighlights)

        // Invalid hex safely falls back to default accent
        assertEquals(LiquidMusicAccents.first().color, parseAccentColor("invalid"))
        assertEquals(GlassAppearance.Light, AppSettings(appearance = AppearanceMode.LIGHT).toLiquidMusicThemeState().appearance)
        assertEquals(GlassAppearance.System, AppSettings(appearance = AppearanceMode.AUTO).toLiquidMusicThemeState().appearance)
    }

    @Test
    fun durationFormattingHandlesZeroAndStandardValues() {
        assertEquals("", formatDurationMs(0L))
        assertEquals("", formatDurationMs(-1000L))
        assertEquals("0:04", formatDurationMs(4000L))
        assertEquals("3:05", formatDurationMs(185_000L))
    }

    @Test
    fun miniPlayerCompactMetricsKeepSymmetricalGapAndSmallerArtwork() {
        val portraitNarrow = MiniPlayerLayoutMetrics(
            dockHeightDp = 58f,
            sideMarginDp = 14f,
            compactCircleSizeDp = 44f,
        )
        assertEquals(7f, portraitNarrow.compactCircleInsetDp, 0.01f)
        assertEquals(63f, portraitNarrow.compactExtraSideInsetDp, 0.01f)
        assertEquals(14f, portraitNarrow.horizontalInsetDp(0f), 0.01f)
        assertEquals(77f, portraitNarrow.horizontalInsetDp(1f), 0.01f)
        assertEquals(206f, portraitNarrow.compactWidthDp(360f), 0.01f)
        assertEquals(36f, portraitNarrow.artworkSizeDp(0f), 0.01f)
        assertEquals(24f, portraitNarrow.artworkSizeDp(1f), 0.01f)
        assertEquals(9f, portraitNarrow.artworkCornerDp(0f), 0.01f)
        assertEquals(6f, portraitNarrow.artworkCornerDp(1f), 0.01f)

        val portraitRegular = portraitNarrow.copy(sideMarginDp = 20f)
        assertEquals(246f, portraitRegular.compactWidthDp(412f), 0.01f)

        val horizontalPhone = MiniPlayerLayoutMetrics(
            dockHeightDp = 44f,
            sideMarginDp = 36f,
            compactCircleSizeDp = 44f,
        )
        assertEquals(0f, horizontalPhone.compactCircleInsetDp, 0.01f)
        assertEquals(56f, horizontalPhone.compactExtraSideInsetDp, 0.01f)
    }

    @Test
    fun nowPlayingDismissPolicyCombinesDistanceAndVelocity() {
        assertTrue(NowPlayingDismissPolicy.shouldDismiss(dragOffsetDp = 88f, velocityYDps = 0f))
        assertTrue(NowPlayingDismissPolicy.shouldDismiss(dragOffsetDp = 120f, velocityYDps = 100f))
        assertFalse(NowPlayingDismissPolicy.shouldDismiss(dragOffsetDp = 50f, velocityYDps = 200f))
        assertTrue(NowPlayingDismissPolicy.shouldDismiss(dragOffsetDp = 30f, velocityYDps = 800f))
        assertFalse(NowPlayingDismissPolicy.shouldDismiss(dragOffsetDp = 10f, velocityYDps = 900f))
        assertFalse(NowPlayingDismissPolicy.shouldDismiss(dragOffsetDp = -20f, velocityYDps = 1000f))
    }

    @Test
    fun equalizerLayoutPolicyStacksHeaderOnNarrowOrLargeFontScreens() {
        // 360dp minus horizontal sheet padding (40dp) = 320dp available width
        assertFalse(
            com.amiami.liquidmusic.ui.nowplaying.EqualizerLayoutPolicy.shouldUseStackedHeader(
                availableWidthDp = 372f,
                fontScale = 1.0f,
            ),
        )
        assertTrue(
            com.amiami.liquidmusic.ui.nowplaying.EqualizerLayoutPolicy.shouldUseStackedHeader(
                availableWidthDp = 320f,
                fontScale = 1.3f,
            ),
        )
        assertTrue(
            com.amiami.liquidmusic.ui.nowplaying.EqualizerLayoutPolicy.shouldUseStackedHeader(
                availableWidthDp = 280f,
                fontScale = 1.0f,
            ),
        )
    }
}
