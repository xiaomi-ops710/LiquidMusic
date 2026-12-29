package com.amiami.liquidmusic.ui.nowplaying

import com.amiami.liquidmusic.ui.components.LyricOffsetFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingPhase65HelpersTest {
    @Test
    fun morphGeometryKeepsArtworkAboveMetadataUntilSideBySideAndWithinBounds() {
        val atZero = NowPlayingMorphGeometry.compute(stageWidthDp = 360f, stageHeightDp = 560f, compactProgress = 0f)
        assertTrue(atZero.artYDp + atZero.artSizeDp <= atZero.metaYDp)
        assertEquals(0f, atZero.metaStartXDp, 0.01f)
        assertEquals(0f, atZero.panelAlpha, 0.01f)

        val atHalf = NowPlayingMorphGeometry.compute(stageWidthDp = 360f, stageHeightDp = 560f, compactProgress = 0.5f)
        assertTrue(
            "Mid-morph artwork bottom (${atHalf.artYDp + atHalf.artSizeDp}) should not pass metadata top (${atHalf.metaYDp})",
            atHalf.artYDp + atHalf.artSizeDp <= atHalf.metaYDp,
        )

        val atOne = NowPlayingMorphGeometry.compute(stageWidthDp = 360f, stageHeightDp = 560f, compactProgress = 1f)
        assertEquals(48f, atOne.artSizeDp, 0.01f)
        assertEquals(0f, atOne.artXDp, 0.01f)
        assertEquals(0f, atOne.artYDp, 0.01f)
        assertTrue("Compact metadata must clear compact artwork horizontally", atOne.metaStartXDp >= atOne.artSizeDp)
        assertEquals(1f, atOne.panelAlpha, 0.01f)

        val shortScreen = NowPlayingMorphGeometry.compute(stageWidthDp = 360f, stageHeightDp = 420f, compactProgress = 0f)
        assertTrue(shortScreen.artYDp + shortScreen.artSizeDp <= shortScreen.metaYDp)
        assertTrue(shortScreen.metaYDp + NowPlayingMorphGeometry.META_ROW_HEIGHT_DP <= 420f)
    }

    @Test
    fun queueDragReorderMathAppliesThresholdAndClamps() {
        assertEquals(1, QueueDragReorderMath.computeTargetIndex(1, 20f, 60f, 4))
        assertEquals(2, QueueDragReorderMath.computeTargetIndex(1, 34f, 60f, 4))
        assertEquals(0, QueueDragReorderMath.computeTargetIndex(1, -34f, 60f, 4))
        assertEquals(0, QueueDragReorderMath.computeTargetIndex(0, -100f, 60f, 4))
        assertEquals(3, QueueDragReorderMath.computeTargetIndex(3, 100f, 60f, 4))
        assertEquals(0, QueueDragReorderMath.computeTargetIndex(0, 100f, 60f, 1))
    }

    @Test
    fun lyricOffsetFormatterProducesClearJapaneseLabels() {
        assertEquals("±0.0秒", LyricOffsetFormatter.formatOffsetLabel(0.0))
        assertEquals("±0.0秒", LyricOffsetFormatter.formatOffsetLabel(0.01))
        assertEquals("+0.3秒", LyricOffsetFormatter.formatOffsetLabel(0.3))
        assertEquals("-0.5秒", LyricOffsetFormatter.formatOffsetLabel(-0.5))
        assertEquals("現在: +1.2秒", LyricOffsetFormatter.formatMenuSubtitle(1.2))
    }
}
