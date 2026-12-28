package com.amiami.liquidmusic.data.lyrics

import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LrcParserAndRepositoryTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parsesLrcAddsIntroDotComputesInterludeEndAndSyncsWithOffset() {
        val raw = """
            [00:12.50]First line
            [00:18.00]
            [00:25.00]Second line
            [00:30.00][01:00.00]Chorus
        """.trimIndent()

        val parsed = LrcParser.parse(raw)!!
        assertEquals(5, parsed.size)
        assertEquals(12.5, parsed[0].timeSec, 0.001)
        assertTrue(parsed[1].isInterlude)
        assertEquals(60.0, parsed.last().timeSec, 0.001)

        val display = LrcParser.buildDisplayLines(parsed, durationSec = 90.0)
        // Intro dot prepended because first line starts > 6s
        assertEquals(6, display.size)
        assertEquals(0.0, display[0].timeSec, 0.001)
        assertTrue(display[0].isInterlude)
        assertEquals(12.5, display[0].endTimeSec!!, 0.001)
        // Interlude between 18s and 25s
        assertEquals(25.0, display[2].endTimeSec!!, 0.001)

        // Active line uses +0.25s lead + user offset
        assertEquals(0, LrcParser.activeLineIndex(display, positionSec = 5.0))
        assertEquals(1, LrcParser.activeLineIndex(display, positionSec = 12.3)) // 12.3 + 0.25 = 12.55 >= 12.5
        assertEquals(0, LrcParser.activeLineIndex(display, positionSec = 12.3, offsetSec = -0.5))
    }

    @Test
    fun rejectsSyncedLyricsExceedingTrackDurationByMoreThan10Seconds() {
        val lines = LrcParser.parse("[00:10.00]Line 1\n[04:30.00]Too late")!!
        assertNull(LrcParser.validateAgainstDuration(lines, durationSec = 200.0))
        assertNotNull(LrcParser.validateAgainstDuration(lines, durationSec = 265.0))
    }

    @Test
    fun normalizesNoisyYouTubeTitlesIntoUpToSixUniqueCandidates() {
        val candsJa = YouTubeTitleNormalizer.candidates(
            title = "YOASOBI「アイドル」 Official Music Video 【公式MV】",
            artist = "Ayase / YOASOBI 公式チャンネル",
        )
        assertTrue(candsJa.isNotEmpty())
        assertTrue(candsJa.size <= 6)
        assertEquals("アイドル" to "YOASOBI", candsJa.first())

        val candsEn = YouTubeTitleNormalizer.candidates(
            title = "Daft Punk - Instant Crush (Official Video) feat. Julian Casablancas",
            artist = "Daft Punk - Topic",
        )
        assertTrue(candsEn.contains("Instant Crush" to "Daft Punk"))
        assertFalse(candsEn.any { it.first.contains("Official Video", ignoreCase = true) })
    }

    @Test
    fun repositoryFetchesAndPicksBestDurationCompatibleSyncedLyricsFromLrcLib() = runTest {
        val searchPayload = """
            [
              {
                "trackName": "Idol",
                "artistName": "YOASOBI",
                "duration": 300.0,
                "syncedLyrics": "[00:05.00]Wrong duration track",
                "plainLyrics": "Wrong"
              },
              {
                "trackName": "Idol",
                "artistName": "YOASOBI",
                "duration": 213.0,
                "syncedLyrics": "[00:08.00]Muteki no egao\n[00:15.00]Kagayaku hoshi",
                "plainLyrics": "Muteki no egao\nKagayaku hoshi"
              }
            ]
        """.trimIndent()
        server.enqueue(MockResponse().setBody(searchPayload))

        val repo = LyricsRepository(
            httpClient = OkHttpClient(),
            baseUrl = server.url("/").toString(),
        )
        val ytTrack = Track.youtubeTrack(
            videoId = "ZRtdQ81jPUQ",
            title = "YOASOBI「Idol」 Official Music Video",
            artist = "YOASOBI - Topic",
            durationSec = 214.0,
        )

        val lyrics = repo.getLyrics(ytTrack)
        assertNotNull(lyrics)
        assertTrue(lyrics!!.hasSynced)
        // Intro dot added since first line starts at 8.0s (> 6s)
        val synced = lyrics.synced!!
        assertEquals(3, synced.size)
        assertEquals("Muteki no egao", synced[1].text)
        assertEquals(1, server.requestCount)

        // Second call hits in-memory cache
        val cached = repo.getLyrics(ytTrack)
        assertEquals(lyrics, cached)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun nonYouTubeTrackUsesExactGetEndpointAndFallsBackToPlainOnTimestampOverflow() = runTest {
        val exactPayload = """
            {
              "trackName": "Short Preview",
              "artistName": "Tester",
              "duration": 30.0,
              "syncedLyrics": "[00:02.00]Start\n[01:30.00]Way past duration",
              "plainLyrics": "Start\nWay past duration"
            }
        """.trimIndent()
        server.enqueue(MockResponse().setBody(exactPayload))

        val repo = LyricsRepository(
            httpClient = OkHttpClient(),
            baseUrl = server.url("/").toString(),
        )
        val track = Track(
            id = "au1",
            title = "Short Preview",
            artist = "Tester",
            album = "Single",
            durationMs = 30_000L,
            source = AudioSource.AUDIUS,
        )

        val lyrics = repo.getLyrics(track)!!
        assertNull(lyrics.synced)
        assertEquals("Start\nWay past duration", lyrics.plain)
        assertTrue(server.takeRequest().path!!.startsWith("/api/get?"))
    }
}
