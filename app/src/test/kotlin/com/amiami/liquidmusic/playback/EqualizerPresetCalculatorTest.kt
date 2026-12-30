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

    @Test
    fun autoHeadroomStaysUnityWhenDisabledOrFlatOrNegativeOnly() {
        val allOff = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = false,
            bandLevelsMb = listOf(1200, 1200, 1200, 1200, 1200),
            bassBoostEnabled = false,
            bassBoostStrength = 1000,
            virtualizerEnabled = false,
            virtualizerStrength = 1000,
            loudnessEnabled = false,
            loudnessTargetGainMb = 600,
        )
        assertEquals(1.0f, allOff.linearGain, 0.0001f)
        assertEquals(0f, allOff.attenuationDb, 0.001f)

        val negativeOnly = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = true,
            bandLevelsMb = listOf(-400, -200, 0, -300, -500),
            bassBoostEnabled = false,
            bassBoostStrength = 0,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
            loudnessEnabled = false,
            loudnessTargetGainMb = 0,
        )
        assertEquals(1.0f, negativeOnly.linearGain, 0.0001f)
        assertEquals(0f, negativeOnly.attenuationDb, 0.001f)

        val featureOff = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = false,
            equalizerEnabled = true,
            bandLevelsMb = listOf(1200, 1200, 1200, 1200, 1200),
            bassBoostEnabled = true,
            bassBoostStrength = 1000,
            virtualizerEnabled = true,
            virtualizerStrength = 1000,
            loudnessEnabled = true,
            loudnessTargetGainMb = 600,
        )
        assertEquals(1.0f, featureOff.linearGain, 0.0001f)
        assertEquals(0f, featureOff.attenuationDb, 0.001f)
    }

    @Test
    fun autoHeadroomAttenuatesSafelyAcrossEqPlus12DbBassBoost100AndMaxLoudness() {
        val eqOnly = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = true,
            bandLevelsMb = listOf(1200, 0, 0, 0, 0),
            bassBoostEnabled = false,
            bassBoostStrength = 0,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
            loudnessEnabled = false,
            loudnessTargetGainMb = 0,
        )
        assertEquals(0.2512f, eqOnly.linearGain, 0.005f)
        assertEquals(-12.0f, eqOnly.attenuationDb, 0.1f)

        val bassOnly = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = false,
            bandLevelsMb = listOf(0, 0, 0, 0, 0),
            bassBoostEnabled = true,
            bassBoostStrength = 1000,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
            loudnessEnabled = false,
            loudnessTargetGainMb = 0,
        )
        assertEquals(0.5012f, bassOnly.linearGain, 0.005f)
        assertEquals(-6.0f, bassOnly.attenuationDb, 0.1f)

        val loudnessMax = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = false,
            bandLevelsMb = listOf(0, 0, 0, 0, 0),
            bassBoostEnabled = false,
            bassBoostStrength = 0,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
            loudnessEnabled = true,
            loudnessTargetGainMb = EqualizerPresetCalculator.MAX_LOUDNESS_GAIN_MB,
        )
        assertTrue("Expected loudness headroom in 0.60..0.75: ${loudnessMax.linearGain}", loudnessMax.linearGain in 0.60f..0.75f)
        assertTrue("Expected negative attenuation dB", loudnessMax.attenuationDb < -2.5f)

        // Worst-case extreme combination: EQ +12dB all bands + BassBoost 100% + Virtualizer 100% + Loudness Max
        val extreme = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = true,
            bandLevelsMb = listOf(1200, 1200, 1200, 1200, 1200),
            bassBoostEnabled = true,
            bassBoostStrength = 1000,
            virtualizerEnabled = true,
            virtualizerStrength = 1000,
            loudnessEnabled = true,
            loudnessTargetGainMb = EqualizerPresetCalculator.MAX_LOUDNESS_GAIN_MB,
        )
        assertEquals(EqualizerPresetCalculator.MIN_HEADROOM_GAIN, extreme.linearGain, 0.0001f)
        assertTrue("Extreme attenuation should stay >= -17 dB and <= -15 dB", extreme.attenuationDb in -17.0f..-15.0f)
    }
}
