package com.amiami.liquidmusic.ui.shell

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationLayout

/**
 * Responsive navigation & dock spacing rules ensuring no left-edge clipping on narrow (360dp)
 * devices and reliable switchover at the 600dp tablet breakpoint.
 */
object ShellLayoutPolicy {
    const val TABLET_BREAKPOINT_DP = 600
    const val NARROW_PHONE_BREAKPOINT_DP = 380

    fun resolveNavigationLayout(
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): GlasmioNavigationLayout =
        if (screenWidthDp >= TABLET_BREAKPOINT_DP) {
            GlasmioNavigationLayout.TopTabs
        } else {
            GlasmioNavigationLayout.BottomBar
        }

    fun phoneDockSideMarginDp(
        screenWidthDp: Int,
        isHorizontalPhoneBar: Boolean,
    ): Float = when {
        isHorizontalPhoneBar -> 36f
        screenWidthDp < NARROW_PHONE_BREAKPOINT_DP -> 14f
        else -> 20f
    }
}

/**
 * Bottom chrome clearance metrics. Always keeps scrolling list clearance anchored to the
 * **expanded** chrome height so shrinking the dock during scroll never creates a bounce loop
 * and the last list row always clears the mini player / dock / floating search bar.
 */
@Immutable
data class ChromeLayoutMetrics(
    val isTablet: Boolean,
    val isHorizontalPhoneBar: Boolean,
    val isSearchActive: Boolean,
    val bottomSystemInsetDp: Float,
    val dockBottomMarginDp: Float,
    val measuredBottomChromeHeightDp: Float = 0f,
    val extraBottomBreathingDp: Float = 24f,
) {
    val expandedDockHeightDp: Float
        get() = when {
            isTablet -> 0f
            isHorizontalPhoneBar -> 44f
            else -> 58f
        }

    val expandedMiniPlayerHeightDp: Float
        get() = if (isTablet) 62f else 58f

    val dockToMiniPlayerGapDp: Float
        get() = if (isTablet) 0f else 10f

    val listBottomPaddingDp: Float
        get() {
            val calculated = when {
                isTablet -> bottomSystemInsetDp + 16f + expandedMiniPlayerHeightDp
                isSearchActive -> bottomSystemInsetDp + dockBottomMarginDp + 52f +
                    dockToMiniPlayerGapDp + expandedMiniPlayerHeightDp
                else -> bottomSystemInsetDp + dockBottomMarginDp +
                    expandedDockHeightDp + dockToMiniPlayerGapDp + expandedMiniPlayerHeightDp
            }
            return maxOf(calculated, measuredBottomChromeHeightDp) + extraBottomBreathingDp
        }
}

/**
 * Pure geometry calculator for the phone morphing MiniPlayer so the compact center pill
 * keeps a symmetrical visual gap from BOTH the left active-tab circle and right Search circle
 * (both of which sit centered inside their `dockHeight` slots!).
 */
@Immutable
data class MiniPlayerLayoutMetrics(
    val dockHeightDp: Float,
    val sideMarginDp: Float,
    val compactCircleSizeDp: Float = 44f,
    val compactGapDp: Float = 12f,
    val expandedHeightDp: Float = 58f,
    val expandedArtworkDp: Float = 36f,
    val compactArtworkDp: Float = 24f,
    val expandedArtworkCornerDp: Float = 9f,
    val compactArtworkCornerDp: Float = 6f,
) {
    val compactCircleInsetDp: Float
        get() = ((dockHeightDp - compactCircleSizeDp) / 2f).coerceAtLeast(0f)

    val compactExtraSideInsetDp: Float
        get() = compactCircleInsetDp + compactCircleSizeDp + compactGapDp

    fun horizontalInsetDp(compactProgress: Float): Float {
        val p = compactProgress.coerceIn(0f, 1f)
        return sideMarginDp + compactExtraSideInsetDp * p
    }

    fun compactWidthDp(screenWidthDp: Float): Float =
        (screenWidthDp - horizontalInsetDp(1f) * 2f).coerceAtLeast(0f)

    fun artworkSizeDp(compactProgress: Float): Float {
        val p = compactProgress.coerceIn(0f, 1f)
        return expandedArtworkDp + (compactArtworkDp - expandedArtworkDp) * p
    }

    fun artworkCornerDp(compactProgress: Float): Float {
        val p = compactProgress.coerceIn(0f, 1f)
        return expandedArtworkCornerDp + (compactArtworkCornerDp - expandedArtworkCornerDp) * p
    }
}

/**
 * Android 13+ (API 33+) runtime notification permission prompt policy.
 */
object NotificationPermissionPolicy {
    fun shouldRequest(
        sdkInt: Int,
        isGranted: Boolean,
        alreadyPrompted: Boolean,
    ): Boolean = sdkInt >= 33 && !isGranted && !alreadyPrompted
}

val LocalBottomChromePadding = compositionLocalOf { 0.dp }
