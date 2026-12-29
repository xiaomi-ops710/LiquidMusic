package com.amiami.liquidmusic.ui.library

import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryUiHelpersTest {
    @Test
    fun formatFileSizeBytesFormatsReadableUnits() {
        assertEquals("", LibraryUiHelpers.formatFileSizeBytes(null))
        assertEquals("", LibraryUiHelpers.formatFileSizeBytes(0L))
        assertEquals("512 B", LibraryUiHelpers.formatFileSizeBytes(512L))
        assertEquals("2 KB", LibraryUiHelpers.formatFileSizeBytes(2048L))
        assertEquals("4.5 MB", LibraryUiHelpers.formatFileSizeBytes((4.5 * 1_048_576).toLong()))
        assertEquals("1.25 GB", LibraryUiHelpers.formatFileSizeBytes((1.25 * 1_073_741_824).toLong()))
    }

    @Test
    fun groupsTracksByArtistAndAlbumDeterministically() {
        val tracks = listOf(
            Track("1", "Song A", artist = "Zeta", album = "Beta Album", source = AudioSource.AUDIUS),
            Track("2", "Song B", artist = "Alpha", album = "Alpha Album", source = AudioSource.AUDIUS),
            Track("3", "Song C", artist = "Alpha", album = "Alpha Album", source = AudioSource.AUDIUS, artworkUrl = "https://example.com/art.jpg"),
            Track("4", "Song D", artist = "", album = "", source = AudioSource.UPLOAD),
        )

        val artists = LibraryUiHelpers.groupByArtist(tracks)
        assertEquals(listOf("Alpha", "Zeta", "不明なアーティスト"), artists.map { it.name })
        assertEquals(2, artists.first().tracks.size)
        assertEquals("3", artists.first().representativeTrack.id)

        val albums = LibraryUiHelpers.groupByAlbum(tracks)
        assertEquals(3, albums.size)
        assertEquals(listOf("不明なアルバム", "Alpha Album", "Beta Album"), albums.map { it.title })
    }
}
