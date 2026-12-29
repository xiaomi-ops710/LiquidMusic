package com.amiami.liquidmusic.data.local.db

import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LibraryRepositoryTest {
    private lateinit var db: LiquidMusicDatabase
    private lateinit var repository: LibraryRepository
    private var fakeTime = 1_700_000_000_000L

    @Before
    fun setUp() {
        db = TestDatabaseFactory.createInMemory()
        repository = LibraryRepository(db, clock = { fakeTime++ })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun toggleFavoriteAutoAddsToLibraryAndRemoveFromLibraryCleansUpEverything() = runTest {
        val track = sampleTrack("yt001", "Night Dancer", "imase")

        val isFav = repository.toggleFavorite(track)
        assertTrue(isFav)
        assertNotNull(repository.getTrackById("yt001"))
        assertEquals(setOf("yt001"), repository.observeFavoriteIds().first())

        val pl = repository.createPlaylist("Favorites Mirror", initialTracks = listOf(track))
        repository.recordPlay(track)
        repository.saveOfflineDownload(
            track = track,
            localAudioPath = "/data/offline/yt001.m4a",
            localArtPath = "/data/offline/yt001.jpg",
            mimeType = "audio/mp4",
            sizeBytes = 4_200_000L,
            status = DownloadStatus.COMPLETED,
        )

        repository.removeFromLibrary("yt001")

        assertNull(repository.getTrackById("yt001"))
        assertTrue(repository.observeFavoriteIds().first().isEmpty())
        assertTrue(repository.getPlaylists().first { it.id == pl.id }.trackIds.isEmpty())
        assertTrue(repository.observeRecentTracks().first().isEmpty())
        assertTrue(repository.observeOfflineDownloads().first().isEmpty())
    }

    @Test
    fun folderDeletionDetachesChildPlaylistsAndRemovesMatchingPins() = runTest {
        val folder = repository.createFolder("Moods", id = "fo_moods")
        val child = repository.createPlaylist("Chill", parentFolderId = folder.id, id = "pl_chill")
        val t1 = sampleTrack("au1", "Horizon", "Nujabes")
        repository.addTrackToPlaylist(child.id, t1)
        // Duplicate insert must be ignored.
        repository.addTrackToPlaylist(child.id, t1)

        repository.togglePin("folder:${folder.id}", folder.name)
        repository.togglePin("pl:${child.id}", child.name)

        assertEquals(listOf("au1"), repository.getPlaylists().first { it.id == child.id }.trackIds)

        repository.deletePlaylistOrFolder(folder.id)

        val remaining = repository.getPlaylists()
        assertEquals(1, remaining.size)
        assertEquals(child.id, remaining.first().id)
        assertNull(remaining.first().parentFolderId)

        val pins = repository.observePins().first()
        assertEquals(listOf("pl:${child.id}"), pins.map { it.route })
    }

    @Test
    fun playHistoryCapsAt60AndTopTracksOrderByPlayCount() = runTest {
        val tHigh = sampleTrack("yt_top", "Top Song", "Artist A")
        val tLow = sampleTrack("yt_low", "Low Song", "Artist B")

        repeat(65) { idx ->
            repository.recordPlay(sampleTrack("yt_$idx", "Song $idx", "Artist $idx"))
        }
        repeat(3) { repository.recordPlay(tHigh) }
        repository.recordPlay(tLow)

        val recent = repository.observeRecentTracks().first()
        assertEquals(60, recent.size)
        assertEquals("yt_low", recent.first().id)

        val top = repository.getTopTracks(5)
        assertEquals("yt_top", top.first().id)
        assertEquals(3, repository.observePlayCounts().first()["yt_top"])
    }

    @Test
    fun searchHistoryIgnoresShortQueriesAndCapsAt8() = runTest {
        repository.recordSearchQuery("a")
        repository.recordSearchQuery(" ")
        assertTrue(repository.observeSearchHistory().first().isEmpty())

        repeat(10) { i ->
            repository.recordSearchQuery("query-$i")
        }

        val hist = repository.observeSearchHistory().first()
        assertEquals(8, hist.size)
        assertEquals("query-9", hist.first())
        assertEquals("query-2", hist.last())
    }

    @Test
    fun lyricOffsetRoundingAndOfflineDownloadRemovalPreserveLibraryTrack() = runTest {
        val t = sampleTrack("au99", "Midnight", "City Pop")
        repository.saveOfflineDownload(
            track = t,
            localAudioPath = "/files/offline/au99.mp3",
            localArtPath = null,
            mimeType = "audio/mpeg",
            sizeBytes = 3_000_000L,
        )
        assertTrue(repository.getTrackById("au99")!!.isDownloaded)

        repository.removeOfflineDownload("au99")
        val kept = repository.getTrackById("au99")
        assertNotNull(kept)
        assertFalse(kept!!.isDownloaded)
        assertNull(kept.localUri)

        assertEquals(0.2, repository.adjustLyricOffset("au99", 0.2), 0.001)
        assertEquals(-0.3, repository.adjustLyricOffset("au99", -0.5), 0.001)
        assertEquals(0.0, repository.adjustLyricOffset("au99", 0.3), 0.001)
        assertEquals(0.0, repository.getLyricOffset("au99"), 0.001)
        assertTrue(repository.observeLyricOffsets().first().isEmpty())
    }

    @Test
    fun reorderPlaylistTracksAndBulkAddPreserveIntegrity() = runTest {
        val t1 = sampleTrack("t1", "One", "A")
        val t2 = sampleTrack("t2", "Two", "B")
        val t3 = sampleTrack("t3", "Three", "C")
        val pl = repository.createPlaylist("Mix", initialTracks = listOf(t1, t2))

        repository.addTracksToPlaylist(pl.id, listOf(t2, t3, t1))
        val afterBulk = repository.getPlaylists().first { it.id == pl.id }.trackIds
        assertEquals(listOf("t1", "t2", "t3"), afterBulk)

        repository.reorderPlaylistTracks(pl.id, listOf("t3", "t1", "t2"))
        val afterReorder = repository.getPlaylists().first { it.id == pl.id }.trackIds
        assertEquals(listOf("t3", "t1", "t2"), afterReorder)
    }

    private fun sampleTrack(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Test Album",
        durationMs = 210_000L,
        streamUrl = "https://example.com/$id.mp3",
        artworkUrl = "https://example.com/$id.jpg",
        source = AudioSource.AUDIUS,
    )
}
