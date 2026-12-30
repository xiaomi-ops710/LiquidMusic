package com.amiami.liquidmusic.data.backup

import com.amiami.liquidmusic.data.local.datastore.InMemoryPreferencesDataStore
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.local.db.LiquidMusicDatabase
import com.amiami.liquidmusic.data.local.db.TestDatabaseFactory
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackupManagerTest {
    private lateinit var db: LiquidMusicDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var libraryRepo: LibraryRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        db = TestDatabaseFactory.createInMemory()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun importsWebLegacyBackupJsonWithoutDataLossAndPreservesLocalApiKeys() = runTest {
        settingsStore = SettingsDataStore(InMemoryPreferencesDataStore())
        libraryRepo = LibraryRepository(db)
        backupManager = BackupManager(db, settingsStore)

        // Pre-configure local API keys + an existing local upload track.
        settingsStore.updateYouTubeApiKey("AIzaSecretLocalKey")
        settingsStore.updateJamendoClientId("secret_jamendo_id")
        libraryRepo.addToLibrary(
            Track(
                id = "up_local_1",
                title = "Local FLAC",
                artist = "Local Artist",
                album = "Local Album",
                durationMs = 180_000L,
                source = AudioSource.UPLOAD,
                localUri = "content://media/external/audio/1",
            ),
        )

        // Exact JSON structure exported by legacy-web/app.js (`bkexp`).
        val webBackupJson = """
            {
              "v": 1,
              "pl": [
                { "id": "fo1", "name": "Driving", "songs": [], "folder": true },
                { "id": "pl1", "name": "Night Mix", "songs": ["ytabc123", "it998877"], "parent": "fo1" }
              ],
              "fav": ["ytabc123"],
              "recent": [
                { "id": "up_local_1", "local": 1 },
                {
                  "id": "ytabc123",
                  "title": "Midnight City",
                  "artist": "M83",
                  "album": "YouTube",
                  "art": "https://i.ytimg.com/vi/abc123/mqdefault.jpg",
                  "url": null,
                  "src": "youtube",
                  "dur": 243,
                  "yt": "abc123"
                }
              ],
              "cnt": { "ytabc123": 7, "it998877": 2 },
              "pins": [
                { "r": "pl:pl1", "name": "Night Mix" },
                { "r": "fav", "name": "お気に入りの曲" }
              ],
              "name": "Yudai",
              "set": {
                "ap": "dark",
                "acc": "#0a84ff",
                "refr": 1.35,
                "blur": 4.8,
                "lg": 0.65,
                "bold": 1,
                "rp": 1,
                "rm": 0,
                "fs": 1.15,
                "auto": 1,
                "resume": 1
              },
              "songs": [
                {
                  "id": "ytabc123",
                  "title": "Midnight City",
                  "artist": "M83",
                  "album": "YouTube",
                  "art": "https://i.ytimg.com/vi/abc123/mqdefault.jpg",
                  "url": null,
                  "src": "youtube",
                  "dur": 243,
                  "yt": "abc123"
                },
                {
                  "id": "it998877",
                  "title": "Preview Song",
                  "artist": "Artist X",
                  "album": "Album X",
                  "art": "https://is1-ssl.mzstatic.com/art.jpg",
                  "url": "https://audio-ssl.itunes.apple.com/preview.m4a",
                  "src": "itunes",
                  "dur": 30,
                  "cid": 123456789
                }
              ]
            }
        """.trimIndent()

        val result = backupManager.importBackupJson(webBackupJson)
        assertTrue(result.isSuccess)
        val summary = result.getOrThrow()
        assertEquals(2, summary.playlistsImported)
        assertEquals(1, summary.favoritesImported)
        assertEquals(2, summary.recentImported)
        assertEquals(2, summary.playCountsImported)
        assertEquals(2, summary.pinsImported)
        assertEquals(2, summary.newSongsImported)
        assertTrue(summary.settingsRestored)

        // Verify playlists & folder hierarchy
        val playlists = libraryRepo.getPlaylists()
        val folder = playlists.first { it.id == "fo1" }
        val childPl = playlists.first { it.id == "pl1" }
        assertTrue(folder.isFolder)
        assertEquals("fo1", childPl.parentFolderId)
        assertEquals(listOf("ytabc123", "it998877"), childPl.trackIds)

        // Verify favorites, pins, recent order (including local ref resolution), play counts, songs
        assertEquals(setOf("ytabc123"), libraryRepo.observeFavoriteIds().first())
        assertEquals(listOf("pl:pl1", "fav"), libraryRepo.observePins().first().map { it.route })
        val recent = libraryRepo.observeRecentTracks().first()
        assertEquals(listOf("up_local_1", "ytabc123"), recent.map { it.id })
        assertEquals(7, libraryRepo.observePlayCounts().first()["ytabc123"])
        assertEquals("123456789", libraryRepo.getTrackById("it998877")!!.collectionId)

        // Verify settings restored while local API keys remained untouched
        val settings = settingsStore.getSettings()
        assertEquals("Yudai", settings.userName)
        assertEquals(AppearanceMode.DARK, settings.appearance)
        assertEquals("#0a84ff", settings.accentHex)
        assertEquals(1.35f, settings.refractionStrength, 0.001f)
        assertEquals(4.8f, settings.glassBlur, 0.001f)
        assertEquals(0.65f, settings.glassTint, 0.001f)
        assertTrue(settings.boldText)
        assertTrue(settings.reduceParallax)
        assertFalse(settings.reduceMotion)
        assertEquals(1.15f, settings.fontScale, 0.001f)
        assertTrue(settings.autoplay)
        assertTrue(settings.rememberPlayback)
        assertEquals("AIzaSecretLocalKey", settings.youtubeApiKey)
        assertEquals("secret_jamendo_id", settings.jamendoClientId)
    }

    @Test
    fun sanitizerRejectsMaliciousUrlsInvalidColorsAndNonObjectRoots() {
        assertNull(WebBackupSanitizer.parseAndSanitize("[1,2,3]"))
        assertNull(WebBackupSanitizer.parseAndSanitize("\"hello\""))

        val dirtyJson = """
            {
              "set": { "ap": "neon", "acc": "red", "bold": 1 },
              "songs": [
                {
                  "id": "bad1",
                  "title": "",
                  "art": "javascript:alert(1)",
                  "url": "data:audio/mp3;base64,AAA",
                  "src": "unknown_source",
                  "dur": 120
                }
              ]
            }
        """.trimIndent()

        val cleaned = WebBackupSanitizer.parseAndSanitize(dirtyJson)!!
        val webSettings = cleaned.webSettings!!
        assertNull(webSettings.appearance)
        assertNull(webSettings.accentHex)
        assertEquals(true, webSettings.boldText)

        val song = cleaned.songs!!.single()
        assertEquals("Untitled", song.title)
        assertNull(song.artworkUrl)
        assertNull(song.streamUrl)
        assertEquals(AudioSource.URL, song.source)
    }

    @Test
    fun exportExcludesApiKeysAndLocalUploadsAndRoundTripsCleanly() = runTest {
        settingsStore = SettingsDataStore(InMemoryPreferencesDataStore())
        libraryRepo = LibraryRepository(db)
        backupManager = BackupManager(db, settingsStore)

        settingsStore.updateUserName("Tester")
        settingsStore.updateYouTubeApiKey("AIzaMUST_NOT_LEAK")
        settingsStore.updateJamendoClientId("JAMENDO_MUST_NOT_LEAK")
        settingsStore.updateEqualizer(enabled = true, preset = EqualizerPreset.ROCK, bandLevelsMb = listOf(300, 100, -50, 200, 350))
        settingsStore.updateBassBoost(enabled = true, strength = 500)
        settingsStore.updateLoudnessEnhancer(enabled = true, targetGainMb = 450)
        settingsStore.updateAutoHeadroomEnabled(false)
        settingsStore.updateLyrics(
            lyricsFontSizeSp = 27,
            lyricsAlignment = com.amiami.liquidmusic.domain.model.LyricsAlignment.CENTER,
            keepScreenOnLyrics = false,
        )
        settingsStore.updateLibraryAndNetwork(wifiOnlyStreaming = true, maxPlayHistoryCount = 120)
        settingsStore.updateYouTubeExtraction(
            preferredClient = com.amiami.liquidmusic.domain.model.YouTubeClientPreference.ANDROID_VR,
            autoRotateClients = false,
        )

        val localTrack = Track(
            id = "up_dev_1",
            title = "Voice Memo",
            artist = "Me",
            source = AudioSource.UPLOAD,
            localUri = "content://local/1",
        )
        val remoteTrack = Track.youtubeTrack("dQw4w9WgXcQ", "Never Gonna Give You Up", "Rick Astley", 213.0)
        libraryRepo.addToLibrary(localTrack)
        libraryRepo.toggleFavorite(remoteTrack)
        libraryRepo.recordPlay(localTrack)
        libraryRepo.recordPlay(remoteTrack)
        libraryRepo.adjustLyricOffset(remoteTrack.id, 0.4)
        libraryRepo.markDisliked("yt_skip")

        val exported = backupManager.exportBackupJson(includeAndroidExtensions = true)

        // Ensure API keys NEVER leak into exported JSON
        assertFalse(exported.contains("AIzaMUST_NOT_LEAK"))
        assertFalse(exported.contains("JAMENDO_MUST_NOT_LEAK"))

        // Verify Web v1 schema compliance
        val root = Json.parseToJsonElement(exported).jsonObject
        assertEquals(1, root["v"]!!.jsonPrimitive.int)
        val exportedSongs = root["songs"]!!.jsonArray
        assertEquals(1, exportedSongs.size)
        assertEquals("ytdQw4w9WgXcQ", exportedSongs[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals(0, root["set"]!!.jsonObject["bold"]!!.jsonPrimitive.int)

        // Import into a brand-new database & DataStore
        val targetDb = TestDatabaseFactory.createInMemory()
        try {
            val targetStore = SettingsDataStore(InMemoryPreferencesDataStore())
            val targetBackup = BackupManager(targetDb, targetStore)
            val targetLib = LibraryRepository(targetDb)

            assertTrue(targetBackup.importBackupJson(exported).isSuccess)
            assertNotNull(targetLib.getTrackById("ytdQw4w9WgXcQ"))
            assertEquals(0.4, targetLib.getLyricOffset("ytdQw4w9WgXcQ"), 0.001)
            assertEquals(setOf("yt_skip"), targetLib.observeDislikedTrackIds().first())

            val restoredSettings = targetStore.getSettings()
            assertEquals("Tester", restoredSettings.userName)
            assertTrue(restoredSettings.equalizerEnabled)
            assertEquals(EqualizerPreset.ROCK, restoredSettings.equalizerPreset)
            assertEquals(listOf(300, 100, -50, 200, 350), restoredSettings.equalizerBandLevelsMb)
            assertTrue(restoredSettings.bassBoostEnabled)
            assertEquals(500, restoredSettings.bassBoostStrength)
            assertTrue(restoredSettings.loudnessEnhancerEnabled)
            assertEquals(450, restoredSettings.loudnessTargetGainMb)
            assertFalse(restoredSettings.autoHeadroomEnabled)
            assertEquals(27, restoredSettings.lyricsFontSizeSp)
            assertEquals(com.amiami.liquidmusic.domain.model.LyricsAlignment.CENTER, restoredSettings.lyricsAlignment)
            assertFalse(restoredSettings.keepScreenOnLyrics)
            assertTrue(restoredSettings.wifiOnlyStreaming)
            assertEquals(120, restoredSettings.maxPlayHistoryCount)
            assertEquals(com.amiami.liquidmusic.domain.model.YouTubeClientPreference.ANDROID_VR, restoredSettings.youtubePreferredClient)
            assertFalse(restoredSettings.youtubeAutoRotateClients)
            assertEquals("", restoredSettings.youtubeApiKey)
        } finally {
            targetDb.close()
        }
    }
}
