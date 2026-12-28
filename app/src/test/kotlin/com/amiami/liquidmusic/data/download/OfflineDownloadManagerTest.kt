package com.amiami.liquidmusic.data.download

import com.amiami.liquidmusic.data.local.db.LiquidMusicDatabase
import com.amiami.liquidmusic.data.local.db.TestDatabaseFactory
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineDownloadManagerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var db: LiquidMusicDatabase
    private lateinit var libraryRepo: LibraryRepository
    private lateinit var manager: OfflineDownloadManager

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        db = TestDatabaseFactory.createInMemory()
        libraryRepo = LibraryRepository(db)
        manager = OfflineDownloadManager(
            httpClient = OkHttpClient(),
            libraryRepository = libraryRepo,
            offlineDir = tempFolder.newFolder("offline"),
            artworkDir = tempFolder.newFolder("art_cache"),
        )
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    @Test
    fun downloadsAudioAndArtworkUpdatesRoomAndRemovesFilesWhileKeepingTrack() = runTest {
        val fakeAudio = ByteArray(2048) { (it % 127).toByte() }
        val fakeArt = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "audio/mpeg")
                .setBody(Buffer().write(fakeAudio)),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/jpeg")
                .setBody(Buffer().write(fakeArt)),
        )

        val track = Track(
            id = "au_dl_1",
            title = "Offline Track",
            artist = "Indie Artist",
            album = "Album",
            durationMs = 120_000L,
            streamUrl = server.url("/audio/track.mp3").toString(),
            artworkUrl = server.url("/art/cover.jpg").toString(),
            source = AudioSource.AUDIUS,
        )

        val result = manager.downloadTrack(track)
        assertTrue(result.isSuccess)
        val audioFile = result.getOrThrow()
        assertTrue(audioFile.exists())
        assertEquals(fakeAudio.size.toLong(), audioFile.length())

        val stored = libraryRepo.getTrackById("au_dl_1")!!
        assertTrue(stored.isDownloaded)
        assertEquals(audioFile.absolutePath, stored.localUri)
        assertNotNull(stored.localArtPath)

        assertEquals(audioFile.absolutePath, manager.resolveOfflineAudioFile("au_dl_1")!!.absolutePath)

        // Remove download deletes files while preserving track metadata in library
        manager.removeDownload("au_dl_1")
        assertFalse(audioFile.exists())
        assertNull(manager.resolveOfflineAudioFile("au_dl_1"))

        val preserved = libraryRepo.getTrackById("au_dl_1")!!
        assertFalse(preserved.isDownloaded)
        assertNull(preserved.localUri)
        assertEquals("Offline Track", preserved.title)
    }

    @Test
    fun rejectsYouTubeTracksAndHttpErrorsCleanly() = runTest {
        val ytTrack = Track.youtubeTrack("dQw4w9WgXcQ", "YT Track", "Artist")
        val ytResult = manager.downloadTrack(ytTrack)
        assertTrue(ytResult.isFailure)

        server.enqueue(MockResponse().setResponseCode(404))
        val remoteTrack = Track(
            id = "ur_404",
            title = "Missing",
            streamUrl = server.url("/missing.mp3").toString(),
            source = AudioSource.URL,
        )
        val errResult = manager.downloadTrack(remoteTrack)
        assertTrue(errResult.isFailure)
        assertNull(libraryRepo.getTrackById("ur_404"))
    }
}
