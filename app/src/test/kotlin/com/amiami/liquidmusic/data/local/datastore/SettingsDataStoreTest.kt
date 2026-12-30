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

        // Phase 7 & Auto-Headroom settings persistence + resetAllSettings preserving API keys
        assertTrue(defaults.autoHeadroomEnabled)
        store.updateAutoHeadroomEnabled(false)
        store.updateProfileAvatarColorHex("#30D158")
        store.updateStartupTab("library")
        store.updateArtworkDisplay(
            artworkQuality = com.amiami.liquidmusic.domain.model.ArtworkQuality.STANDARD,
            artworkCornerStyle = com.amiami.liquidmusic.domain.model.ArtworkCornerStyle.ROUNDED,
        )
        store.updatePlayback(
            seekIncrementSec = 15,
            audioQuality = com.amiami.liquidmusic.domain.model.AudioQuality.BEST,
            pauseOnBluetoothDisconnect = false,
        )
        store.updateLyrics(
            autoFetchLyrics = false,
            lyricsFontSizeSp = 27,
            lyricsAlignment = com.amiami.liquidmusic.domain.model.LyricsAlignment.CENTER,
            keepScreenOnLyrics = false,
            lyricsAutoResumeSec = 5.0f,
            lyricsTimingPolicy = com.amiami.liquidmusic.domain.model.LyricsTimingPolicy.MANUAL_OFFSET,
        )
        store.updateLibraryAndNetwork(
            wifiOnlyStreaming = true,
            wifiOnlyDownload = true,
            cacheArtworkOffline = false,
            maxPlayHistoryCount = 120,
            maxSearchHistoryCount = 15,
        )
        store.updateYouTubeExtraction(
            preferredClient = com.amiami.liquidmusic.domain.model.YouTubeClientPreference.NEWPIPE,
            autoRotateClients = false,
        )
        store.updateDynamicShortcutsEnabled(false)
        store.updateCacheAndUpdates(
            updateCheckFrequency = com.amiami.liquidmusic.domain.model.UpdateCheckFrequency.WEEKLY,
        )

        val p7 = store.getSettings()
        assertFalse(p7.autoHeadroomEnabled)
        assertEquals("#30d158", p7.profileAvatarColorHex)
        assertEquals("library", p7.startupTab)
        assertEquals(com.amiami.liquidmusic.domain.model.ArtworkQuality.STANDARD, p7.artworkQuality)
        assertEquals(com.amiami.liquidmusic.domain.model.ArtworkCornerStyle.ROUNDED, p7.artworkCornerStyle)
        assertEquals(15, p7.seekIncrementSec)
        assertEquals(com.amiami.liquidmusic.domain.model.AudioQuality.BEST, p7.audioQuality)
        assertFalse(p7.pauseOnBluetoothDisconnect)
        assertFalse(p7.autoFetchLyrics)
        assertEquals(27, p7.lyricsFontSizeSp)
        assertEquals(com.amiami.liquidmusic.domain.model.LyricsAlignment.CENTER, p7.lyricsAlignment)
        assertFalse(p7.keepScreenOnLyrics)
        assertEquals(5.0f, p7.lyricsAutoResumeSec, 0.01f)
        assertEquals(com.amiami.liquidmusic.domain.model.LyricsTimingPolicy.MANUAL_OFFSET, p7.lyricsTimingPolicy)
        assertTrue(p7.wifiOnlyStreaming)
        assertTrue(p7.wifiOnlyDownload)
        assertFalse(p7.cacheArtworkOffline)
        assertEquals(120, p7.maxPlayHistoryCount)
        assertEquals(15, p7.maxSearchHistoryCount)
        assertEquals(com.amiami.liquidmusic.domain.model.YouTubeClientPreference.NEWPIPE, p7.youtubePreferredClient)
        assertFalse(p7.youtubeAutoRotateClients)
        assertFalse(p7.dynamicShortcutsEnabled)
        assertEquals(com.amiami.liquidmusic.domain.model.UpdateCheckFrequency.WEEKLY, p7.updateCheckFrequency)

        store.resetAllSettings(preserveApiKeys = true)
        val afterReset = store.getSettings()
        assertTrue(afterReset.autoHeadroomEnabled)
        assertEquals("home", afterReset.startupTab)
        assertEquals("AIzaTestKey1234", afterReset.youtubeApiKey)
        assertEquals("jam_client_99", afterReset.jamendoClientId)
    }
}
