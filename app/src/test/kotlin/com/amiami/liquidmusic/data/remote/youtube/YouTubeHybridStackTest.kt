package com.amiami.liquidmusic.data.remote.youtube

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.db.TestDatabaseFactory
import com.amiami.liquidmusic.data.repository.HomeFeedRepository
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.data.repository.YouTubeRepository
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class YouTubeHybridStackTest {
    private lateinit var server: MockWebServer
    private lateinit var httpClient: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        httpClient = OkHttpClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun youTubeDataApiParsesSearchDurationsAndHtmlEntities() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "items": [
                    {
                      "id": { "videoId": "vid123" },
                      "snippet": {
                        "title": "Rock &amp; Roll &#39;Live&#39;",
                        "channelTitle": "Band Name - Topic"
                      }
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "items": [
                    { "id": "vid123", "contentDetails": { "duration": "PT4M12S" } }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val apiClient = YouTubeDataApiClient(httpClient, baseUrl = server.url("/").toString())
        val tracks = apiClient.search("rock", apiKey = "AIzaTest")

        assertEquals(1, tracks.size)
        val t = tracks.single()
        assertEquals("ytvid123", t.id)
        assertEquals("Rock & Roll 'Live'", t.title)
        assertEquals("Band Name", t.artist)
        assertEquals(252_000L, t.durationMs)
    }

    @Test
    fun innerTubeParsesSearchAndDirectAudioStreamAndYieldsOnCipheredOnly() {
        val client = InnerTubeClient(httpClient)
        val searchJson = """
            {
              "contents": {
                "items": [
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": { "videoId": "mVid01" },
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Electric Feel" }] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Song • MGMT • 3:49" }] } } }
                      ]
                    }
                  },
                  {
                    "videoRenderer": {
                      "videoId": "vVid02",
                      "title": { "runs": [{ "text": "Lo-fi Beats" }] },
                      "ownerText": { "runs": [{ "text": "Chill Channel - Topic" }] },
                      "lengthText": { "simpleText": "1:02:05" }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val tracks = client.parseSearchResponse(searchJson)
        assertEquals(2, tracks.size)
        assertEquals("Electric Feel", tracks[0].title)
        assertEquals("MGMT", tracks[0].artist)
        assertEquals(229_000L, tracks[0].durationMs)
        assertEquals("Chill Channel", tracks[1].artist)
        assertEquals(3_725_000L, tracks[1].durationMs)

        val directPlayerJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "streamingData": {
                "adaptiveFormats": [
                  { "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 160000, "url": "https://rr1.googlevideo.com/videoplayback?expire=2000000000" },
                  { "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000, "contentLength": "3456789", "url": "https://rr2.googlevideo.com/videoplayback?expire=2000000100" }
                ]
              }
            }
        """.trimIndent()
        val stream = client.parsePlayerResponse(directPlayerJson, "mVid01", InnerTubeClient.DEFAULT_PROFILES.first())
        assertNotNull(stream)
        assertEquals("audio/mp4", stream!!.mimeType)
        assertEquals(128, stream.bitrateKbps)
        assertEquals(3_456_789L, stream.contentLength)
        assertEquals(2_000_000_100_000L, stream.expiresAtEpochMs)

        val cipheredPlayerJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "streamingData": {
                "adaptiveFormats": [
                  { "mimeType": "audio/mp4", "bitrate": 128000, "signatureCipher": "s=abc&url=https%3A%2F%2Fexample.com" }
                ]
              }
            }
        """.trimIndent()
        assertNull(client.parsePlayerResponse(cipheredPlayerJson, "mVid01", InnerTubeClient.DEFAULT_PROFILES.first()))
    }

    @Test
    fun pipedInvidiousRewritesProxyUrlAndFallsBackToInvidiousOnPipedError() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/piped-bad/streams/") -> MockResponse().setResponseCode(503)
                    path.startsWith("/piped-ok/streams/") -> MockResponse().setBody(
                        """
                        {
                          "proxyUrl": "https://pipedproxy.example:8443",
                          "audioStreams": [
                            { "mimeType": "audio/mp4", "bitrate": 131000, "url": "https://rr3.googlevideo.com/videoplayback?id=1" }
                          ]
                        }
                        """.trimIndent(),
                    )
                    path.startsWith("/inv-ok/api/v1/videos/") -> MockResponse().setBody(
                        """
                        {
                          "adaptiveFormats": [
                            { "type": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": "129000", "url": "/latest_version?id=abc&itag=140" }
                          ]
                        }
                        """.trimIndent(),
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val pipedBad = server.url("/piped-bad").toString().trimEnd('/')
        val pipedOk = server.url("/piped-ok").toString().trimEnd('/')
        val invOk = server.url("/inv-ok").toString().trimEnd('/')

        val client = PipedInvidiousClient(
            httpClient = httpClient,
            pipedDirectoryUrl = null,
            invidiousDirectoryUrl = null,
            fallbackPipedInstances = listOf(pipedBad, pipedOk),
            fallbackInvidiousInstances = listOf(invOk),
        )

        // Racing succeeds on pipedOk and rewrites host into ?host=
        val pipedStream = client.resolveAudioStream("abc")!!
        assertEquals(YouTubeClientKind.PIPED, pipedStream.client)
        assertTrue(pipedStream.url.startsWith("https://pipedproxy.example:8443/videoplayback?"))
        assertTrue(pipedStream.url.contains("host=rr3.googlevideo.com"))

        // Excluding PIPED rotates cleanly to Invidious and resolves relative path
        val invStream = client.resolveAudioStream("abc", excludedClients = setOf(YouTubeClientKind.PIPED))!!
        assertEquals(YouTubeClientKind.INVIDIOUS, invStream.client)
        assertEquals("$invOk/latest_version?id=abc&itag=140", invStream.url)
    }

    @Test
    fun youTubeRepositoryExecutesHybridFallbackChainAndRespectsCacheAndExclusions() = runTest {
        val logger = DiagnosticsLogger()
        // Data API v3 returns 403 quotaExceeded -> falls back to providers
        server.enqueue(MockResponse().setResponseCode(403))

        val failingProvider = object : YouTubeSearchProvider {
            override val name = "FailingInnerTube"
            override suspend fun search(query: String, limit: Int): List<Track> =
                throw IOException("Blocked")
        }
        val succeedingProvider = object : YouTubeSearchProvider {
            override val name = "FallbackPiped"
            override suspend fun search(query: String, limit: Int): List<Track> =
                listOf(Track.youtubeTrack("ok99", "Fallback Hit", "Artist"))
        }

        var innerTubeCalls = 0
        val innerTubeCipherOnly = object : YouTubeStreamResolver {
            override val name = "InnerTube"
            override suspend fun resolveAudioStream(
                videoId: String,
                excludedClients: Set<YouTubeClientKind>,
            ): ResolvedAudioStream? {
                innerTubeCalls++
                return null // Simulates signatureCipher-only response
            }
        }
        var newPipeCalls = 0
        val fakeNewPipe = object : YouTubeStreamResolver {
            override val name = "NewPipeExtractor"
            override suspend fun resolveAudioStream(
                videoId: String,
                excludedClients: Set<YouTubeClientKind>,
            ): ResolvedAudioStream? {
                if (YouTubeClientKind.NEWPIPE_EXTRACTOR in excludedClients) return null
                newPipeCalls++
                return ResolvedAudioStream(
                    videoId = videoId,
                    url = "https://deciphered.example/$videoId.m4a",
                    mimeType = "audio/mp4",
                    bitrateKbps = 128,
                    expiresAtEpochMs = 2_000_000_000_000L,
                    client = YouTubeClientKind.NEWPIPE_EXTRACTOR,
                )
            }
        }
        val fakePiped = object : YouTubeStreamResolver {
            override val name = "Piped"
            override suspend fun resolveAudioStream(
                videoId: String,
                excludedClients: Set<YouTubeClientKind>,
            ): ResolvedAudioStream = ResolvedAudioStream(
                videoId = videoId,
                url = "https://piped.example/$videoId.m4a",
                mimeType = "audio/mp4",
                bitrateKbps = 128,
                client = YouTubeClientKind.PIPED,
            )
        }

        var now = 1_700_000_000_000L
        val repo = YouTubeRepository(
            dataApiClient = YouTubeDataApiClient(httpClient, baseUrl = server.url("/").toString()),
            searchProviders = listOf(failingProvider, succeedingProvider),
            streamResolvers = listOf(innerTubeCipherOnly, fakeNewPipe, fakePiped),
            logger = logger,
            clock = { now },
        )

        // Search fallback: API v3 (403) -> InnerTube (IOException) -> Piped (OK)
        val searchTracks = repo.search("city pop", apiKey = "AIzaQuotaExceeded")
        assertEquals("ytok99", searchTracks.single().id)

        // Stream resolution: InnerTube (null) -> NewPipe (OK)
        val stream1 = repo.resolveStream("ok99")
        assertEquals(YouTubeClientKind.NEWPIPE_EXTRACTOR, stream1.client)
        assertEquals(1, innerTubeCalls)
        assertEquals(1, newPipeCalls)

        // Cached hit avoids re-calling resolvers
        val stream2 = repo.resolveStream("ok99")
        assertEquals(stream1, stream2)
        assertEquals(1, newPipeCalls)

        // Excluding NEWPIPE_EXTRACTOR bypasses cache and falls back to Piped
        val stream3 = repo.resolveStream("ok99", excludedClients = setOf(YouTubeClientKind.NEWPIPE_EXTRACTOR))
        assertEquals(YouTubeClientKind.PIPED, stream3.client)
    }

    @Test
    fun homeFeedRepositoryPersonalizesShelvesCaches30MinAndFallsBackToStaleOffline() = runTest {
        val db = TestDatabaseFactory.createInMemory()
        try {
            val libraryRepo = LibraryRepository(db)
            val yoasobi = Track(id = "t1", title = "Song 1", artist = "YOASOBI", source = AudioSource.AUDIUS)
            val vaundy = Track(id = "t2", title = "Song 2", artist = "Vaundy", source = AudioSource.AUDIUS)
            libraryRepo.recordPlay(yoasobi)
            libraryRepo.recordPlay(yoasobi)
            libraryRepo.recordPlay(vaundy)

            var shouldFail = false
            var searchCalls = 0
            val provider = object : YouTubeSearchProvider {
                override val name = "FakeProvider"
                override suspend fun search(query: String, limit: Int): List<Track> {
                    searchCalls++
                    if (shouldFail) throw IOException("Offline")
                    return listOf(Track.youtubeTrack("s$searchCalls", "Hit for $query", "Artist"))
                }
            }

            var now = 1_000_000L
            val ytRepo = YouTubeRepository(
                dataApiClient = YouTubeDataApiClient(httpClient, baseUrl = server.url("/").toString()),
                searchProviders = listOf(provider),
                streamResolvers = emptyList(),
            )
            val homeRepo = HomeFeedRepository(
                youTubeRepository = ytRepo,
                libraryRepository = libraryRepo,
                metadataCacheDao = db.metadataCacheDao(),
                isJapaneseLocale = { true },
                clock = { now },
            )

            val specs = homeRepo.buildShelfSpecs()
            assertEquals(7, specs.size)
            assertTrue(specs[0].title.contains("YOASOBI"))
            assertTrue(specs[1].title.contains("Vaundy"))

            // First fetch populates cache
            val first = homeRepo.loadShelf(specs[0])!!
            assertEquals(1, searchCalls)
            assertEquals(1, first.tracks.size)

            // Within 30 minutes -> hits Room cache
            now += 10 * 60 * 1000L
            val second = homeRepo.loadShelf(specs[0])!!
            assertEquals(1, searchCalls)
            assertEquals(first.tracks, second.tracks)

            // Past 30 minutes while offline -> falls back to stale cache instead of failing
            now += 40 * 60 * 1000L
            shouldFail = true
            val offlineFallback = homeRepo.loadShelf(specs[0])!!
            assertEquals(2, searchCalls)
            assertEquals(first.tracks, offlineFallback.tracks)
        } finally {
            db.close()
        }
    }
}
