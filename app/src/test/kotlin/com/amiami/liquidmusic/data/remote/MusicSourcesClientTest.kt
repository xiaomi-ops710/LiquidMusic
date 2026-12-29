package com.amiami.liquidmusic.data.remote

import com.amiami.liquidmusic.data.local.db.TestDatabaseFactory
import com.amiami.liquidmusic.data.remote.sources.AudiusClient
import com.amiami.liquidmusic.data.remote.sources.InternetArchiveClient
import com.amiami.liquidmusic.data.remote.sources.ItunesClient
import com.amiami.liquidmusic.data.remote.sources.JamendoApiException
import com.amiami.liquidmusic.data.remote.sources.JamendoClient
import com.amiami.liquidmusic.data.remote.sources.WikimediaCommonsClient
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.data.repository.RadioRepository
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.ExternalUrlTrackFactory
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

class MusicSourcesClientTest {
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
    fun audiusClientParsesSearchAndBuildsStreamUrl() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "data": [
                    {
                      "id": "tr77",
                      "title": "Sunset Drive",
                      "genre": "Electronic",
                      "duration": 195,
                      "user": { "name": "Synthwave Lab" },
                      "artwork": { "150x150": "https://img/150.jpg", "480x480": "https://img/480.jpg" }
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val base = server.url("/v1").toString()
        val client = AudiusClient(httpClient, baseUrl = base, appName = "test_app")
        val tracks = client.searchTracks("synthwave", limit = 10)

        assertEquals(1, tracks.size)
        val t = tracks.single()
        assertEquals("autr77", t.id)
        assertEquals("Sunset Drive", t.title)
        assertEquals("Synthwave Lab", t.artist)
        assertEquals(195_000L, t.durationMs)
        assertEquals("https://img/480.jpg", t.artworkUrl)
        assertTrue(t.streamUrl!!.endsWith("/tracks/tr77/stream?app_name=test_app"))
        assertEquals(AudioSource.AUDIUS, t.source)
    }

    @Test
    fun itunesClientAppliesJapaneseLocaleAndParsesAlbumDetail() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "results": [
                    {
                      "wrapperType": "collection",
                      "collectionId": 55501,
                      "collectionName": "Tokyo Nights",
                      "artistName": "City Band",
                      "artworkUrl100": "https://img/100x100bb.jpg",
                      "primaryGenreName": "J-Pop",
                      "releaseDate": "2025-04-01T00:00:00Z",
                      "trackCount": 1
                    },
                    {
                      "wrapperType": "track",
                      "trackId": 9001,
                      "trackName": "Neon Rain",
                      "artistName": "City Band",
                      "collectionId": 55501,
                      "collectionName": "Tokyo Nights",
                      "previewUrl": "https://audio/preview.m4a",
                      "artworkUrl100": "https://img/100x100bb.jpg"
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val client = ItunesClient(
            httpClient = httpClient,
            baseUrl = server.url("/").toString(),
            isJapaneseLocale = { true },
        )
        val detail = client.lookupAlbum("55501")!!
        val reqPath = server.takeRequest().path!!
        assertTrue(reqPath.contains("country=jp"))
        assertTrue(reqPath.contains("lang=ja_jp"))
        assertEquals("Tokyo Nights", detail.album.title)
        assertEquals("2025", detail.album.releaseYear)
        assertEquals("https://img/600x600bb.jpg", detail.album.artworkUrl)
        assertEquals(1, detail.tracks.size)
        assertEquals("it9001", detail.tracks.first().id)
    }

    @Test
    fun internetArchiveFiltersDeduplicatesAndNaturalSortsAudioFiles() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "metadata": { "title": "Classical Collection", "creator": ["Orchestra A", "Conductor B"] },
                  "files": [
                    { "name": "track10.mp3", "title": "Track 10", "length": "04:10" },
                    { "name": "track2.mp3", "title": "Track 2", "length": "125.5" },
                    { "name": "track2_dup.m4a", "title": "track 2", "length": "125" },
                    { "name": "track1_sample.mp3", "title": "Sample", "length": "30" },
                    { "name": "cover.jpg" },
                    { "name": "track1.mp3", "title": "Track 1", "length": "1:02:03" }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val client = InternetArchiveClient(httpClient, baseUrl = server.url("/").toString())
        val detail = client.getItemDetail("classical_01")

        assertEquals("Classical Collection", detail.album.title)
        assertEquals("Orchestra A, Conductor B", detail.album.artist)
        assertEquals(listOf("Track 1", "Track 2", "Track 10"), detail.tracks.map { it.title })
        assertEquals(3_723_000L, detail.tracks[0].durationMs)
        assertEquals(125_500L, detail.tracks[1].durationMs)
        assertEquals(250_000L, detail.tracks[2].durationMs)
    }

    @Test
    fun wikimediaCommonsStripsHtmlAndPrioritizesWidelyPlayableMimes() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "query": {
                    "pages": {
                      "1": {
                        "pageid": 101,
                        "index": 1,
                        "title": "File:Piece.ogg",
                        "imageinfo": [
                          {
                            "url": "https://upload.wikimedia.org/Piece.ogg",
                            "mime": "application/ogg",
                            "extmetadata": {
                              "ObjectName": { "value": "<b>Nocturne</b>" },
                              "Artist": { "value": "<a href='#'>Chopin</a>" }
                            }
                          }
                        ]
                      },
                      "2": {
                        "pageid": 102,
                        "index": 2,
                        "title": "File:Prelude.mp3",
                        "imageinfo": [
                          {
                            "url": "https://upload.wikimedia.org/Prelude.mp3",
                            "mime": "audio/mpeg",
                            "extmetadata": {
                              "ObjectName": { "value": "Prelude" },
                              "Artist": { "value": "Bach" }
                            }
                          }
                        ]
                      }
                    }
                  }
                }
                """.trimIndent(),
            ),
        )

        val client = WikimediaCommonsClient(httpClient, baseUrl = server.url("/").toString())
        val tracks = client.searchTracks("piano")

        assertEquals(2, tracks.size)
        // mp3 prioritized ahead of ogg
        assertEquals("wc102", tracks[0].id)
        assertEquals("wc101", tracks[1].id)
        assertEquals("Nocturne", tracks[1].title)
        assertEquals("Chopin", tracks[1].artist)
    }

    @Test
    fun jamendoClientHandlesSuccessAndFailureStatuses() = runTest {
        val client = JamendoClient(httpClient, baseUrl = server.url("/").toString())

        var missingKeyThrown = false
        try {
            client.searchTracks("ambient", clientId = "")
        } catch (_: JamendoApiException) {
            missingKeyThrown = true
        }
        assertTrue(missingKeyThrown)

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "headers": { "status": "success" },
                  "results": [
                    {
                      "id": "500",
                      "name": "Morning Fog",
                      "artist_name": "Indie Folk",
                      "album_name": "Dawn",
                      "duration": 205,
                      "audio": "https://jamendo.example/500.mp3",
                      "image": "https://jamendo.example/500.jpg"
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
        val ok = client.searchTracks("morning", clientId = "abc123")
        assertEquals("jm500", ok.single().id)
        assertEquals(AudioSource.JAMENDO, ok.single().source)

        server.enqueue(
            MockResponse().setBody("""{"headers":{"status":"failed","error_message":"invalid client_id"},"results":[]}"""),
        )
        var failedStatusThrown = false
        try {
            client.searchTracks("morning", clientId = "bad")
        } catch (_: JamendoApiException) {
            failedStatusThrown = true
        }
        assertTrue(failedStatusThrown)
    }

    @Test
    fun externalUrlTrackFactoryValidatesSchemeAndExtractsMetadata() {
        assertNull(ExternalUrlTrackFactory.create("javascript:alert(1)"))
        assertNull(ExternalUrlTrackFactory.create("ftp://example.com/a.mp3"))

        val track = ExternalUrlTrackFactory.create(
            rawUrl = "https://cdn.example.com/audio/My%20Song.mp3?token=1",
            customTitle = null,
            idGenerator = { "ur_fixed" },
        )
        assertNotNull(track)
        assertEquals("ur_fixed", track!!.id)
        assertEquals("My Song.mp3", track.title)
        assertEquals("cdn.example.com", track.artist)
        assertEquals(AudioSource.URL, track.source)
    }

    @Test
    fun radioRepositoryBuildsPersonalMixAndFallsBackFromAudiusToItunes() = runTest {
        val db = TestDatabaseFactory.createInMemory()
        try {
            val libraryRepo = LibraryRepository(db)
            libraryRepo.recordPlay(Track(id = "t1", title = "A", artist = "Nujabes", source = AudioSource.AUDIUS))
            libraryRepo.recordPlay(Track(id = "t2", title = "B", artist = "Nujabes", source = AudioSource.AUDIUS))

            // Route Audius vs iTunes deterministically because RadioRepository queries both in parallel
            server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.startsWith("/v1/") -> MockResponse().setBody(
                            """{"data":[{"id":"1","title":"One","user":{"name":"Nujabes"}}]}""",
                        )
                        path.startsWith("/search") -> MockResponse().setBody(
                            """
                            {
                              "results": [
                                {"trackId":10,"trackName":"Luv(sic)","artistName":"Nujabes","previewUrl":"https://it/10.m4a"},
                                {"trackId":11,"trackName":"Feather","artistName":"Nujabes","previewUrl":"https://it/11.m4a"}
                              ]
                            }
                            """.trimIndent(),
                        )
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }

            val radioRepo = RadioRepository(
                audiusClient = AudiusClient(httpClient, baseUrl = server.url("/v1").toString()),
                itunesClient = ItunesClient(httpClient, baseUrl = server.url("/").toString()),
                libraryRepository = libraryRepo,
                random = Random(42),
            )

            val result = radioRepo.buildStation(RadioRepository.PERSONAL_MIX_TOKEN)
            assertEquals("Nujabes", result.resolvedTerm)
            assertEquals(2, result.tracks.size)
            assertTrue(result.tracks.all { it.source == AudioSource.ITUNES })
        } finally {
            db.close()
        }
    }
}
