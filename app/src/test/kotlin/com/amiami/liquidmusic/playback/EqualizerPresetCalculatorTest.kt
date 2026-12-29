package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
import com.amiami.liquidmusic.playback.audiofx.EqualizerPresetCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerPresetCalculatorTest {
    @Test
    fun computesFiveBandPresetsAndClampsToHardwareRange() {
        val freqs = EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ

        assertEquals(
            listOf(0, 0, 0, 0, 0),
            EqualizerPresetCalculator.computePresetLevelsMb(EqualizerPreset.FLAT, freqs, -1500, 1500),
        )
        assertEquals(
            listOf(450, 250, -100, 300, 450),
            EqualizerPresetCalculator.computePresetLevelsMb(EqualizerPreset.ROCK, freqs, -1500, 1500),
        )
        assertEquals(
            listOf(300, 300, 100, 0, 0),
            EqualizerPresetCalculator.computePresetLevelsMb(EqualizerPreset.BASS_BOOST, freqs, -300, 300),
        )
    }

    @Test
    fun interpolatesLogarithmicallyForNonFiveBandHardware() {
        val tenBands = EqualizerPresetCalculator.TEN_BAND_FREQUENCIES_HZ
        val bassLevels = EqualizerPresetCalculator.computePresetLevelsMb(
            EqualizerPreset.BASS_BOOST,
            tenBands,
            minLevelMb = -1500,
            maxLevelMb = 1500,
        )
        assertEquals(10, bassLevels.size)
        assertEquals(600, bassLevels[0])
        assertTrue(bassLevels[2] in 400..600)
        assertEquals(0, bassLevels.last())
    }

    @Test
    fun allPresetsInterpolateToTenBandsWithJapaneseLabelsAndWireRoundTrip() {
        val tenBands = EqualizerPresetCalculator.TEN_BAND_FREQUENCIES_HZ
        val nonFlatCurves = mutableSetOf<List<Int>>()

        EqualizerPreset.entries.forEach { preset ->
            assertTrue("Missing Japanese label for $preset", preset.labelJa.isNotBlank())
            assertEquals(preset, EqualizerPreset.fromWireValue(preset.wireValue))
            if (preset != EqualizerPreset.CUSTOM) {
                val curve = EqualizerPresetCalculator.computePresetLevelsMb(preset, tenBands, -1500, 1500)
                assertEquals(10, curve.size)
                assertTrue(curve.all { it in -1500..1500 })
                if (preset != EqualizerPreset.FLAT) {
                    assertTrue("Expected non-flat curve for $preset", curve.any { it != 0 })
                    nonFlatCurves.add(curve)
                }
            }
        }
        assertEquals(EqualizerPreset.entries.size - 2, nonFlatCurves.size)

        SpatialReverbPreset.entries.forEach { reverb ->
            assertTrue("Missing Japanese label for $reverb", reverb.labelJa.isNotBlank())
            assertEquals(reverb, SpatialReverbPreset.fromWireValue(reverb.wireValue))
        }
    }

    @Test
    fun formatsFrequencyLabelsCleanly() {
        assertEquals("60 Hz", EqualizerPresetCalculator.formatFrequencyLabel(60))
        assertEquals("910 Hz", EqualizerPresetCalculator.formatFrequencyLabel(910))
        assertEquals("1 kHz", EqualizerPresetCalculator.formatFrequencyLabel(1000))
        assertEquals("3.6 kHz", EqualizerPresetCalculator.formatFrequencyLabel(3600))
        assertEquals("14 kHz", EqualizerPresetCalculator.formatFrequencyLabel(14000))
    }
}
