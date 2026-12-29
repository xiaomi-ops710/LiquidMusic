package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.data.local.datastore.InMemoryPreferencesDataStore
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.playback.audiofx.AudioEffectBackend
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

    private class FakeAudioEffectBackend(
        val events: MutableList<String>,
        override val centerFreqsHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
        override val bassStrengthSupported: Boolean = true,
    ) : AudioEffectBackend {
        override val eqSupported: Boolean = true
        override val minBandLevelMb: Int = -1500
        override val maxBandLevelMb: Int = 1500
        override val bassSupported: Boolean = true
        override val loudnessSupported: Boolean = true

        val eqBands = MutableList(centerFreqsHz.size) { 0 }
        var eqEnabled: Boolean = false
            private set
        var bassStrength: Int = 0
            private set
        var bassEnabled: Boolean = false
            private set
        var loudnessGain: Int = 0
            private set
        var loudnessEnabled: Boolean = false
            private set
        var released: Boolean = false
            private set

        override fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
            eqBands[bandIndex] = levelMb
            events.add("eqBand:$bandIndex=$levelMb")
        }

        override fun setEqEnabled(enabled: Boolean) {
            eqEnabled = enabled
            events.add("eqEnabled:$enabled")
        }

        override fun setBassStrength(strength: Int) {
            bassStrength = strength
            events.add("bassStrength:$strength")
        }

        override fun setBassEnabled(enabled: Boolean) {
            bassEnabled = enabled
            events.add("bassEnabled:$enabled")
        }

        override fun setLoudnessGain(gainMb: Int) {
            loudnessGain = gainMb
            events.add("loudGain:$gainMb")
        }

        override fun setLoudnessEnabled(enabled: Boolean) {
            loudnessEnabled = enabled
            events.add("loudEnabled:$enabled")
        }

        override fun release() {
            released = true
            events.add("release")
        }
    }

    @Test
    fun equalizerDisableRampsToFlatWithoutHardwareTeardownOrSilenceDip() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateEqualizer(enabled = true, preset = EqualizerPreset.ROCK)
        lateinit var backend: FakeAudioEffectBackend

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { FakeAudioEffectBackend(events).also { backend = it } },
            rampStepDelayMs = 0L,
            fallbackDuckSettleBeforeMs = 0L,
            fallbackDuckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { factor -> events.add("duck:$factor") }
        runCurrent()

        controller.attachToAudioSession(42)
        assertTrue(backend.eqEnabled)
        assertEquals(listOf(450, 250, -100, 300, 450), backend.eqBands)
        events.clear()

        controller.setEqualizerEnabled(false)
        assertFalse(controller.state.value.equalizerEnabled)
        runCurrent()

        // Hardware stays enabled at unity 0mB (zero AudioFlinger teardown pop, zero silence dip)
        assertTrue(backend.eqEnabled)
        assertFalse("Must never toggle eqEnabled=false at runtime: $events", events.contains("eqEnabled:false"))
        assertFalse("Must not mute audio for smooth unity bypass: $events", events.any { it.startsWith("duck:") })
        assertTrue(backend.eqBands.all { it == 0 })
        // Multi-step ramp (8 steps across 5 bands = 40 updates)
        assertEquals(AudioEffectController.RAMP_STEPS * 5, events.count { it.startsWith("eqBand:") })
        // Configured UI band levels remain preserved for next enable
        assertEquals(listOf(450, 250, -100, 300, 450), controller.state.value.bands.map { it.levelMb })
    }

    @Test
    fun equalizerEnableRampsSmoothlyFromFlatToConfiguredLevels() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateEqualizer(enabled = false, preset = EqualizerPreset.ROCK)
        lateinit var backend: FakeAudioEffectBackend

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { FakeAudioEffectBackend(events).also { backend = it } },
            rampStepDelayMs = 0L,
            fallbackDuckSettleBeforeMs = 0L,
            fallbackDuckSettleAfterMs = 0L,
        )
        runCurrent()

        controller.attachToAudioSession(43)
        // Attached unity-ready: hardware enabled, bands flat 0mB
        assertTrue(backend.eqEnabled)
        assertTrue(backend.eqBands.all { it == 0 })
        events.clear()

        // Changing preset while bypassed updates UI state without leaking to hardware
        controller.setEqualizerPreset(EqualizerPreset.BASS_BOOST)
        assertTrue(backend.eqBands.all { it == 0 })

        controller.setEqualizerEnabled(true)
        assertTrue(controller.state.value.equalizerEnabled)
        runCurrent()

        assertTrue(backend.eqEnabled)
        assertFalse(events.any { it.startsWith("eqEnabled:") })
        assertEquals(controller.state.value.bands.map { it.levelMb }, backend.eqBands)
        assertTrue(backend.eqBands[0] > 0)
    }

    @Test
    fun bassBoostAndLoudnessUnityBypassRampsToZeroWithoutTeardown() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateBassBoost(enabled = true, strength = 600)
        store.updateLoudnessEnhancer(enabled = true, targetGainMb = 400)
        lateinit var backend: FakeAudioEffectBackend

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { FakeAudioEffectBackend(events).also { backend = it } },
            rampStepDelayMs = 0L,
            fallbackDuckSettleBeforeMs = 0L,
            fallbackDuckSettleAfterMs = 0L,
        )
        runCurrent()

        controller.attachToAudioSession(44)
        assertEquals(600, backend.bassStrength)
        assertEquals(400, backend.loudnessGain)
        events.clear()

        controller.setBassBoostEnabled(false)
        controller.setLoudnessEnhancerEnabled(false)
        runCurrent()

        assertTrue(backend.bassEnabled)
        assertEquals(0, backend.bassStrength)
        assertTrue(backend.loudnessEnabled)
        assertEquals(0, backend.loudnessGain)
        assertFalse(events.contains("bassEnabled:false"))
        assertFalse(events.contains("loudEnabled:false"))
    }

    @Test
    fun bassBoostWithoutStrengthSupportFallsBackToLongDuckedToggle() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateBassBoost(enabled = true, strength = 500)
        lateinit var backend: FakeAudioEffectBackend

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = {
                FakeAudioEffectBackend(events, bassStrengthSupported = false).also { backend = it }
            },
            rampStepDelayMs = 0L,
            fallbackDuckSettleBeforeMs = 0L,
            fallbackDuckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { factor -> events.add("duck:$factor") }
        runCurrent()

        controller.attachToAudioSession(45)
        assertTrue(backend.bassEnabled)
        events.clear()

        controller.setBassBoostEnabled(false)
        runCurrent()

        assertFalse(backend.bassEnabled)
        val silenceIdx = events.indexOf("duck:0.0")
        val toggleIdx = events.indexOf("bassEnabled:false")
        assertTrue("Expected duck:0.0 before bassEnabled:false: $events", silenceIdx in 0 until toggleIdx)
        assertEquals("duck:1.0", events.last())
    }

    @Test
    fun rapidTogglesAndReleaseAlwaysRestoreVolumeAndReleaseBackend() = runTest {
        val duckValues = mutableListOf<Float>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateEqualizer(enabled = true, preset = EqualizerPreset.BASS_BOOST)
        lateinit var backend: FakeAudioEffectBackend

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { FakeAudioEffectBackend(mutableListOf()).also { backend = it } },
            rampStepDelayMs = 0L,
            fallbackDuckSettleBeforeMs = 0L,
            fallbackDuckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { duckValues.add(it) }
        runCurrent()

        controller.attachToAudioSession(46)
        controller.setEqualizerEnabled(false)
        controller.setEqualizerEnabled(true)
        controller.setEqualizerEnabled(false)
        controller.release()
        runCurrent()

        assertTrue(backend.released)
        assertEquals(1.0f, duckValues.last(), 0.001f)
    }
}
