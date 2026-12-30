package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.data.local.datastore.InMemoryPreferencesDataStore
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
import com.amiami.liquidmusic.playback.audiofx.AudioEffectController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioEffectControllerTest {

    @Test
    fun defaultStateUsesCleanBypassAndSupportsAllFourPcmDspStages() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val controller = AudioEffectController(settingsDataStore = store, logger = null, scope = backgroundScope)
        runCurrent()

        val state = controller.state.value
        val cfg = controller.dspAudioProcessor.currentConfig()

        assertTrue(state.autoHeadroomEnabled)
        assertEquals(1.0f, state.headroomGain, 0.0001f)
        assertTrue(state.equalizerSupported)
        assertTrue(state.bassBoostSupported)
        assertTrue(state.loudnessSupported)
        assertTrue(state.virtualizerSupported)
        assertFalse(state.isExtendedBandEngine)
        assertFalse(state.preampSupported)
        assertFalse(state.reverbSupported)
        assertEquals(SpatialReverbPreset.NONE, state.reverbPreset)
        assertEquals(5, state.bands.size)
        assertTrue(cfg.isEffectivelyBypassed())
        assertEquals(1.0f, cfg.headroomLinearGain, 0.0001f)
    }

    @Test
    fun enablingEqBassLoudnessAndVirtualizerUpdatesDspConfigAndClampsLoudnessAt600Mb() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val controller = AudioEffectController(settingsDataStore = store, logger = null, scope = backgroundScope)
        runCurrent()

        controller.setEqualizerPreset(EqualizerPreset.ROCK)
        controller.setEqualizerEnabled(true)
        controller.setBassBoostStrength(700)
        controller.setBassBoostEnabled(true)
        controller.setLoudnessTargetGain(1200) // must clamp safely to 600 mB (+6.0 dB)
        controller.setLoudnessEnhancerEnabled(true)
        controller.setVirtualizerStrength(600)
        controller.setVirtualizerEnabled(true)
        runCurrent()

        val state = controller.state.value
        val cfg = controller.dspAudioProcessor.currentConfig()

        assertFalse(cfg.isEffectivelyBypassed())
        assertEquals(listOf(450, 250, -100, 300, 450), cfg.eqBandLevelsMb)
        assertEquals(700, cfg.bassBoostStrength)
        assertEquals(600, cfg.loudnessTargetGainMb)
        assertEquals(600, state.loudnessTargetGainMb)
        assertEquals(600, cfg.virtualizerStrength)
        assertTrue(cfg.headroomLinearGain < 1.0f)
        assertEquals(state.headroomGain, cfg.headroomLinearGain, 0.0001f)

        // Resetting EQ to Flat keeps other active effects intact
        controller.resetEqualizer()
        runCurrent()
        assertEquals(EqualizerPreset.FLAT, controller.state.value.preset)
        assertEquals(listOf(0, 0, 0, 0, 0), controller.dspAudioProcessor.currentConfig().eqBandLevelsMb)
        assertTrue(controller.dspAudioProcessor.currentConfig().loudnessEnabled)
    }

    @Test
    fun autoHeadroomToggleSyncsImmediatelyToDspAndPersistsToDataStore() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val controller = AudioEffectController(settingsDataStore = store, logger = null, scope = backgroundScope)
        runCurrent()

        controller.setLoudnessTargetGain(600)
        controller.setLoudnessEnhancerEnabled(true)
        runCurrent()
        assertTrue(controller.dspAudioProcessor.currentConfig().autoHeadroomEnabled)
        assertTrue(controller.dspAudioProcessor.currentConfig().headroomLinearGain < 1.0f)

        controller.setAutoHeadroomEnabled(false)
        runCurrent()
        assertFalse(controller.state.value.autoHeadroomEnabled)
        assertFalse(controller.dspAudioProcessor.currentConfig().autoHeadroomEnabled)
        assertEquals(1.0f, controller.dspAudioProcessor.currentConfig().headroomLinearGain, 0.0001f)
        assertFalse(store.getSettings().autoHeadroomEnabled)
    }

    @Test
    fun rapidToggleSpamAlwaysConvergesToLatestDspConfig() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val controller = AudioEffectController(settingsDataStore = store, logger = null, scope = backgroundScope)
        runCurrent()

        controller.setLoudnessTargetGain(550)
        controller.setBassBoostStrength(800)
        controller.setEqualizerPreset(EqualizerPreset.BASS_BOOST)

        repeat(25) {
            controller.setLoudnessEnhancerEnabled(true)
            controller.setBassBoostEnabled(true)
            controller.setEqualizerEnabled(true)
            controller.setLoudnessEnhancerEnabled(false)
            controller.setBassBoostEnabled(false)
            controller.setEqualizerEnabled(false)
        }
        runCurrent()

        val offCfg = controller.dspAudioProcessor.currentConfig()
        assertTrue(offCfg.isEffectivelyBypassed())
        assertEquals(1.0f, offCfg.headroomLinearGain, 0.0001f)

        repeat(10) {
            controller.setLoudnessEnhancerEnabled(false)
            controller.setLoudnessEnhancerEnabled(true)
        }
        runCurrent()

        val onCfg = controller.dspAudioProcessor.currentConfig()
        assertTrue(onCfg.loudnessEnabled)
        assertEquals(550, onCfg.loudnessTargetGainMb)
        assertTrue(onCfg.headroomLinearGain < 1.0f)
    }

    @Test
    fun playbackVolumeMixerNeverOverwritesCrossfadeOrSleepMultipliers() {
        val mixer = PlaybackVolumeMixer(initialBaseVolume = 0.8f)
        assertEquals(0.8f, mixer.effectiveVolume(), 0.0001f)

        mixer.setCrossfadeMultiplier(0.5f)
        assertEquals(0.4f, mixer.effectiveVolume(), 0.0001f)

        mixer.setSleepFadeMultiplier(0.5f)
        assertEquals(0.2f, mixer.effectiveVolume(), 0.0001f)

        mixer.setCrossfadeMultiplier(1.0f)
        assertEquals(0.4f, mixer.effectiveVolume(), 0.0001f)
        assertEquals(0.5f, mixer.currentSleepFadeMultiplier(), 0.0001f)

        mixer.setSleepFadeMultiplier(1.0f)
        assertEquals(0.8f, mixer.effectiveVolume(), 0.0001f)
        assertEquals(1.0f, mixer.currentCrossfadeMultiplier(), 0.0001f)
    }

    @Test
    fun deferredPersistenceUpdatesDspImmediatelyWithoutDataStoreWriteUntilCommit() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val controller = AudioEffectController(settingsDataStore = store, logger = null, scope = backgroundScope)
        runCurrent()

        controller.setBandLevel(0, 600, persist = false)
        controller.setBassBoostStrength(500, persist = false)
        controller.setLoudnessTargetGain(400, persist = false)
        controller.setVirtualizerStrength(300, persist = false)
        runCurrent()

        // Memory DSP reflects immediately
        val cfg = controller.dspAudioProcessor.currentConfig()
        assertEquals(600, cfg.eqBandLevelsMb[0])
        assertEquals(500, cfg.bassBoostStrength)
        assertEquals(400, cfg.loudnessTargetGainMb)
        assertEquals(300, cfg.virtualizerStrength)

        // DataStore untouched during drag ticks
        val beforeCommit = store.getSettings()
        assertEquals(0, beforeCommit.bassBoostStrength)
        assertEquals(0, beforeCommit.loudnessTargetGainMb)
        assertEquals(0, beforeCommit.virtualizerStrength)
        assertEquals(EqualizerPreset.FLAT, beforeCommit.equalizerPreset)

        // Single commit persists all four parameters together
        controller.persistCurrentEffects()
        runCurrent()

        val afterCommit = store.getSettings()
        assertEquals(EqualizerPreset.CUSTOM, afterCommit.equalizerPreset)
        assertEquals(600, afterCommit.equalizerBandLevelsMb[0])
        assertEquals(500, afterCommit.bassBoostStrength)
        assertEquals(400, afterCommit.loudnessTargetGainMb)
        assertEquals(300, afterCommit.virtualizerStrength)
    }
}
