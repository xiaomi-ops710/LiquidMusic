package com.amiami.liquidmusic.ui.nowplaying

import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkColorExtractorTest {
    @Test
    fun vividRedArtworkYieldsRedTintedDarkReadablePalette() {
        val size = 20
        val red = 0xFFE63946.toInt()
        val pixels = IntArray(size * size) { red }

        val palette = ArtworkColorExtractor.extractFromPixels(pixels, size, size, "red-track")
        val topHsl = ArtworkColorExtractor.rgbToHsl(palette.top.red, palette.top.green, palette.top.blue)
        // Red hue wraps around 0 / 360 degrees
        assertTrue("Expected red hue, got ${topHsl[0]}", topHsl[0] <= 25f || topHsl[0] >= 335f)
        assertTrue("Top must stay dark enough for white text", ArtworkColorExtractor.relativeLuminance(palette.top) <= 0.18f)
        assertTrue("Mid must stay dark enough for white text", ArtworkColorExtractor.relativeLuminance(palette.mid) <= 0.18f)
        assertTrue("Bottom must stay dark enough for white text", ArtworkColorExtractor.relativeLuminance(palette.bottom) <= 0.18f)
    }

    @Test
    fun vividBlueArtworkYieldsBlueTintedDarkReadablePalette() {
        val size = 20
        val blue = 0xFF1D63ED.toInt()
        val pixels = IntArray(size * size) { blue }

        val palette = ArtworkColorExtractor.extractFromPixels(pixels, size, size, "blue-track")
        val topHsl = ArtworkColorExtractor.rgbToHsl(palette.top.red, palette.top.green, palette.top.blue)
        assertTrue("Expected blue hue (195..250), got ${topHsl[0]}", topHsl[0] in 195f..250f)
        assertTrue(ArtworkColorExtractor.relativeLuminance(palette.top) <= 0.18f)
    }

    @Test
    fun pureWhiteArtworkYieldsLowSaturationDarkSlatePalette() {
        val size = 20
        val white = 0xFFFFFFFF.toInt()
        val pixels = IntArray(size * size) { white }

        val palette = ArtworkColorExtractor.extractFromPixels(pixels, size, size, "white-cover")
        val topHsl = ArtworkColorExtractor.rgbToHsl(palette.top.red, palette.top.green, palette.top.blue)
        assertTrue("Expected low saturation slate, got ${topHsl[1]}", topHsl[1] <= 0.15f)
        assertTrue(ArtworkColorExtractor.relativeLuminance(palette.top) <= 0.18f)
        assertTrue(ArtworkColorExtractor.relativeLuminance(palette.mid) <= 0.18f)
        assertTrue(ArtworkColorExtractor.relativeLuminance(palette.bottom) <= 0.18f)
    }

    @Test
    fun emptyPixelsFallBackSafelyToReadablePalette() {
        val palette = ArtworkColorExtractor.extractFromPixels(IntArray(0), 0, 0, "empty")
        assertTrue(ArtworkColorExtractor.relativeLuminance(palette.top) <= 0.18f)
        assertTrue(ArtworkColorExtractor.relativeLuminance(palette.bottom) <= 0.18f)
    }
}
