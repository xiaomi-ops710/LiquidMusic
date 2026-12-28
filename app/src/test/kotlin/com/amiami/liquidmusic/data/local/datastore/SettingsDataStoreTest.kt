package com.amiami.liquidmusic.data.local.datastore

import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.NavigationMode
import com.amiami.liquidmusic.domain.model.RepeatMode
import com.amiami.liquidmusic.domain.model.ResumeState
import com.amiami.liquidmusic.domain.model.ResumeTrackRef
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDataStoreTest {

    @Test
    fun persistsSettingsAudioFxApiKeysAndResumeState() = runTest {
        val store = SettingsDataStore(InMemoryPreferencesDataStore())

        // Defaults match legacy-web/app.js DEF
        val defaults = store.getSettings()
        assertEquals(AppearanceMode.AUTO, defaults.appearance)
        assertEquals(AppSettings.DEFAULT_ACCENT_HEX, defaults.accentHex)
        assertEquals(1.0f, defaults.refractionStrength, 0.001f)
        assertEquals(1.2f, defaults.glassBlur, 0.001f)
        assertFalse(defaults.isGlassTinted)
        assertTrue(defaults.rememberPlayback)

        store.updateUserName("Yudai")
        store.updateAppearance(AppearanceMode.DARK)
        store.updateAccentHex("#0A84FF")
        store.updateAccentHex("not-a-color") // ignored
        store.updateLiquidGlass(glassBlur = 5.2f, refractionStrength = 1.5f, hdrHighlights = true)
        store.updateDisplayAndAccessibility(fontScale = 1.25f, boldText = true, strongHaptics = true)
        store.updatePlayback(
            autoplay = true,
            playbackSpeed = 1.5f,
            crossfadeEnabled = true,
            sleepTimerMode = SleepTimerMode.Minutes(30),
        )
        store.updateEqualizer(enabled = true, preset = EqualizerPreset.BASS_BOOST, bandLevelsMb = listOf(400, 200, 0, -100, 150))
        store.updateBassBoost(enabled = true, strength = 750)
        store.updateLoudnessEnhancer(enabled = true, targetGainMb = 600)
        store.updateDefaultSearchSource(SearchSource.AUDIUS)
        store.updateYouTubeApiKey("AIzaTestKey1234")
        store.updateJamendoClientId("jam_client_99")
        store.updateNavigationMode(NavigationMode.TABS)
        store.setSectionCollapsed("pins", true)

        val updated = store.getSettings()
        assertEquals("Yudai", updated.userName)
        assertEquals(AppearanceMode.DARK, updated.appearance)
        assertEquals("#0a84ff", updated.accentHex)
        assertTrue(updated.isGlassTinted)
        assertEquals(1.5f, updated.refractionStrength, 0.001f)
        assertTrue(updated.hdrHighlights)
        assertEquals(1.25f, updated.fontScale, 0.001f)
        assertTrue(updated.boldText)
        assertTrue(updated.strongHaptics)
        assertTrue(updated.autoplay)
        assertEquals(1.5f, updated.playbackSpeed, 0.001f)
        assertTrue(updated.crossfadeEnabled)
        assertEquals(SleepTimerMode.Minutes(30), updated.sleepTimerMode)
        assertTrue(updated.equalizerEnabled)
        assertEquals(EqualizerPreset.BASS_BOOST, updated.equalizerPreset)
        assertEquals(listOf(400, 200, 0, -100, 150), updated.equalizerBandLevelsMb)
        assertTrue(updated.bassBoostEnabled)
        assertEquals(750, updated.bassBoostStrength)
        assertTrue(updated.loudnessEnhancerEnabled)
        assertEquals(600, updated.loudnessTargetGainMb)
        assertEquals(SearchSource.AUDIUS, updated.defaultSearchSource)
        assertEquals("AIzaTestKey1234", updated.youtubeApiKey)
        assertEquals("jam_client_99", updated.jamendoClientId)
        assertEquals(NavigationMode.TABS, updated.navigationMode)
        assertEquals(true, updated.collapsedSections["pins"])

        // Resume queue capped at 80 tracks
        val refs = (0 until 95).map { ResumeTrackRef(id = "t$it", title = "Track $it") }
        store.saveResumeState(
            ResumeState(queue = refs, currentIndex = 88, positionMs = 42_000L, shuffle = true, repeatMode = RepeatMode.ALL.wireValue),
        )
        val resume = store.getResumeState()!!
        assertEquals(80, resume.queue.size)
        assertEquals(79, resume.currentIndex)
        assertEquals(42_000L, resume.positionMs)

        store.clearResumeState()
        assertNull(store.getResumeState())

        // YouTube public instances cache round-trip
        val inst = YouTubeInstancesCache(
            fetchedAtMs = 123456L,
            piped = listOf("https://piped.example"),
            invidious = listOf("https://inv.example"),
        )
        store.saveYouTubeInstancesCache(inst)
        assertEquals(inst, store.getYouTubeInstancesCache())
    }
}
