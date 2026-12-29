package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.data.local.datastore.InMemoryPreferencesDataStore
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
import com.amiami.liquidmusic.playback.audiofx.AudioEffectBackend
import com.amiami.liquidmusic.playback.audiofx.AudioEffectController
import com.amiami.liquidmusic.playback.audiofx.EqCapabilities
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
        override val isBassStrengthSupported: Boolean = true,
        override val isVirtualizerStrengthSupported: Boolean = true,
        private val virtualizerAcquireSucceeds: Boolean = true,
    ) : AudioEffectBackend {
        val eqBands = MutableList(5) { 0 }
        var acquireEqCount = 0
        var releaseEqCount = 0
        var eqActive = false
            private set

        var acquireBassCount = 0
        var releaseBassCount = 0
        var bassStrength = 0
            private set
        var bassActive = false
            private set

        var acquireLoudCount = 0
        var releaseLoudCount = 0
        var loudnessGain = 0
            private set
        var loudnessActive = false
            private set

        var acquireVirtCount = 0
        var releaseVirtCount = 0
        var virtualizerStrength = 0
            private set
        var virtualizerActive = false
            private set

        override fun acquireEqualizer(sessionId: Int): EqCapabilities? {
            acquireEqCount++
            events.add("eqAcquire:$sessionId")
            return EqCapabilities(
                minBandLevelMb = -1500,
                maxBandLevelMb = 1500,
                centerFreqsHz = listOf(60, 230, 910, 3600, 14000),
            )
        }

        override fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
            eqBands[bandIndex] = levelMb
            events.add("eqBand:$bandIndex=$levelMb")
        }

        override fun setEqEnabled(enabled: Boolean) {
            eqActive = enabled
            events.add("eqEnabled:$enabled")
        }

        override fun releaseEqualizer() {
            if (acquireEqCount > releaseEqCount) {
                releaseEqCount++
                eqActive = false
                events.add("eqRelease")
            }
        }

        override fun acquireBassBoost(sessionId: Int): Boolean {
            acquireBassCount++
            events.add("bassAcquire:$sessionId")
            return true
        }

        override fun setBassStrength(strength: Int) {
            bassStrength = strength
            events.add("bassStrength:$strength")
        }

        override fun setBassEnabled(enabled: Boolean) {
            bassActive = enabled
            events.add("bassEnabled:$enabled")
        }

        override fun releaseBassBoost() {
            if (acquireBassCount > releaseBassCount) {
                releaseBassCount++
                bassActive = false
                events.add("bassRelease")
            }
        }

        override fun acquireLoudness(sessionId: Int): Boolean {
            acquireLoudCount++
            events.add("loudAcquire:$sessionId")
            return true
        }

        override fun setLoudnessGain(gainMb: Int) {
            loudnessGain = gainMb
            events.add("loudGain:$gainMb")
        }

        override fun setLoudnessEnabled(enabled: Boolean) {
            loudnessActive = enabled
            events.add("loudEnabled:$enabled")
        }

        override fun releaseLoudness() {
            if (acquireLoudCount > releaseLoudCount) {
                releaseLoudCount++
                loudnessActive = false
                events.add("loudRelease")
            }
        }

        override fun acquireVirtualizer(sessionId: Int): Boolean {
            acquireVirtCount++
            events.add("virtAcquire:$sessionId")
            return virtualizerAcquireSucceeds
        }

        override fun setVirtualizerStrength(strength: Int) {
            virtualizerStrength = strength
            events.add("virtStrength:$strength")
        }

        override fun setVirtualizerEnabled(enabled: Boolean) {
            virtualizerActive = enabled
            events.add("virtEnabled:$enabled")
        }

        override fun releaseVirtualizer() {
            if (virtualizerAcquireSucceeds && acquireVirtCount > releaseVirtCount) {
                releaseVirtCount++
                virtualizerActive = false
                events.add("virtRelease")
            }
        }

        override fun releaseAll() {
            releaseEqualizer()
            releaseBassBoost()
            releaseLoudness()
            releaseVirtualizer()
        }
    }

    @Test
    fun cleanPassthroughCreatesZeroAudioEffectsWhenAllEffectsOff() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val backend = FakeAudioEffectBackend(events)

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        runCurrent()

        controller.attachToAudioSession(41)
        runCurrent()

        assertEquals(0, backend.acquireEqCount)
        assertEquals(0, backend.acquireBassCount)
        assertEquals(0, backend.acquireLoudCount)
        assertEquals(0, backend.acquireVirtCount)
        assertTrue("Expected zero DSP calls on clean pass-through: $events", events.isEmpty())
        assertFalse(controller.state.value.isExtendedBandEngine)
        assertFalse(controller.state.value.preampSupported)
        assertFalse(controller.state.value.reverbSupported)
        assertEquals(SpatialReverbPreset.NONE, controller.state.value.reverbPreset)
    }

    @Test
    fun flatEqualizerWhenEnabledCreatesZeroAudioEffectsUntilNonZero() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val backend = FakeAudioEffectBackend(events)

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        runCurrent()

        controller.attachToAudioSession(42)
        controller.setEqualizerEnabled(true)
        runCurrent()

        // Flat EQ needs zero DSP nodes
        assertEquals(0, backend.acquireEqCount)
        assertEquals(0, backend.acquireBassCount)
        assertEquals(0, backend.acquireLoudCount)
        assertEquals(0, backend.acquireVirtCount)

        // Switching to Rock lazily acquires ONLY Equalizer
        controller.setEqualizerPreset(EqualizerPreset.ROCK)
        runCurrent()

        assertEquals(1, backend.acquireEqCount)
        assertEquals(0, backend.acquireBassCount)
        assertEquals(0, backend.acquireLoudCount)
        assertEquals(0, backend.acquireVirtCount)
        assertTrue(backend.eqActive)
        assertEquals(listOf(450, 250, -100, 300, 450), backend.eqBands)
    }

    @Test
    fun equalizerDisableRampsToZeroThenDucksAndReleasesHardware() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateEqualizer(enabled = true, preset = EqualizerPreset.ROCK)
        val backend = FakeAudioEffectBackend(events)

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { factor -> events.add("duck:$factor") }
        runCurrent()

        controller.attachToAudioSession(43)
        runCurrent()
        assertTrue(backend.eqActive)
        assertEquals(listOf(450, 250, -100, 300, 450), backend.eqBands)
        events.clear()

        controller.setEqualizerEnabled(false)
        assertFalse(controller.state.value.equalizerEnabled)
        runCurrent()

        assertFalse(backend.eqActive)
        assertEquals(1, backend.releaseEqCount)
        assertTrue(backend.eqBands.all { it == 0 })
        assertEquals(AudioEffectController.RAMP_STEPS * 5, events.count { it.startsWith("eqBand:") })

        val silenceIdx = events.indexOf("duck:0.0")
        val releaseIdx = events.indexOf("eqRelease")
        assertTrue("Expected duck:0.0 before eqRelease: $events", silenceIdx in 0 until releaseIdx)
        assertEquals("duck:1.0", events.last())
        // UI configured levels remain preserved for next enable
        assertEquals(listOf(450, 250, -100, 300, 450), controller.state.value.bands.map { it.levelMb })
    }

    @Test
    fun resetEqualizerToFlatSafelyDucksAndReleasesHardware() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateEqualizer(enabled = true, preset = EqualizerPreset.HIP_HOP)
        val backend = FakeAudioEffectBackend(events)

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { factor -> events.add("duck:$factor") }
        runCurrent()

        controller.attachToAudioSession(44)
        runCurrent()
        assertTrue(backend.eqActive)
        events.clear()

        controller.resetEqualizer()
        runCurrent()

        assertEquals(EqualizerPreset.FLAT, controller.state.value.preset)
        assertFalse(backend.eqActive)
        assertEquals(1, backend.releaseEqCount)
        val silenceIdx = events.indexOf("duck:0.0")
        val releaseIdx = events.indexOf("eqRelease")
        assertTrue("Expected duck:0.0 before eqRelease: $events", silenceIdx in 0 until releaseIdx)
        assertEquals("duck:1.0", events.last())
    }

    @Test
    fun bassBoostLoudnessAndVirtualizerAreIndependentlyLazyAndDetachAtZeroOrOff() = runTest {
        val events = mutableListOf<String>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val backend = FakeAudioEffectBackend(events)

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { factor -> events.add("duck:$factor") }
        runCurrent()

        controller.attachToAudioSession(45)
        runCurrent()

        // Enabling BassBoost at strength 0 does not acquire hardware
        controller.setBassBoostEnabled(true)
        runCurrent()
        assertEquals(0, backend.acquireBassCount)

        // Setting non-zero strength acquires ONLY BassBoost
        controller.setBassBoostStrength(600)
        runCurrent()
        assertEquals(1, backend.acquireBassCount)
        assertEquals(0, backend.acquireEqCount)
        assertEquals(0, backend.acquireLoudCount)
        assertEquals(0, backend.acquireVirtCount)
        assertTrue(backend.bassActive)
        assertEquals(600, backend.bassStrength)

        // Dropping strength back to 0 detaches BassBoost
        controller.setBassBoostStrength(0)
        runCurrent()
        assertFalse(backend.bassActive)
        assertEquals(1, backend.releaseBassCount)

        // Loudness independently attaches & detaches on disable
        controller.setLoudnessTargetGain(400)
        controller.setLoudnessEnhancerEnabled(true)
        runCurrent()
        assertEquals(1, backend.acquireLoudCount)
        assertTrue(backend.loudnessActive)
        assertEquals(400, backend.loudnessGain)

        controller.setLoudnessEnhancerEnabled(false)
        runCurrent()
        assertFalse(backend.loudnessActive)
        assertEquals(1, backend.releaseLoudCount)

        // Virtualizer independently attaches & detaches on disable
        controller.setVirtualizerStrength(700)
        controller.setVirtualizerEnabled(true)
        runCurrent()
        assertEquals(1, backend.acquireVirtCount)
        assertTrue(backend.virtualizerActive)
        assertEquals(700, backend.virtualizerStrength)

        controller.setVirtualizerEnabled(false)
        runCurrent()
        assertFalse(backend.virtualizerActive)
        assertEquals(1, backend.releaseVirtCount)
    }

    @Test
    fun failedHardwareAcquireMarksUnsupportedAndRevertsToggleSafely() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        val backend = FakeAudioEffectBackend(mutableListOf(), virtualizerAcquireSucceeds = false)

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        runCurrent()

        controller.attachToAudioSession(46)
        controller.setVirtualizerStrength(500)
        controller.setVirtualizerEnabled(true)
        runCurrent()

        assertFalse(controller.state.value.virtualizerSupported)
        assertFalse(controller.state.value.virtualizerEnabled)
        assertFalse(backend.virtualizerActive)
    }

    @Test
    fun rapidTogglesAndReleaseAlwaysRestoreVolumeAndReleaseAll() = runTest {
        val duckValues = mutableListOf<Float>()
        val store = SettingsDataStore(InMemoryPreferencesDataStore())
        store.updateEqualizer(enabled = true, preset = EqualizerPreset.BASS_BOOST)
        val backend = FakeAudioEffectBackend(mutableListOf())

        val controller = AudioEffectController(
            settingsDataStore = store,
            logger = null,
            scope = backgroundScope,
            backendFactory = { backend },
            rampStepDelayMs = 0L,
            duckSettleBeforeMs = 0L,
            duckSettleAfterMs = 0L,
        )
        controller.setVolumeDuckCallback { duckValues.add(it) }
        runCurrent()

        controller.attachToAudioSession(47)
        runCurrent()
        controller.setEqualizerEnabled(false)
        controller.setEqualizerEnabled(true)
        controller.setEqualizerEnabled(false)
        controller.release()
        runCurrent()

        assertFalse(backend.eqActive)
        assertEquals(backend.acquireEqCount, backend.releaseEqCount)
        assertEquals(1.0f, duckValues.last(), 0.001f)
    }
}
