package com.amiami.liquidmusic.data.repository

import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.remote.sources.AudiusClient
import com.amiami.liquidmusic.data.remote.sources.InternetArchiveClient
import com.amiami.liquidmusic.data.remote.sources.ItunesClient
import com.amiami.liquidmusic.data.remote.sources.JamendoClient
import com.amiami.liquidmusic.data.remote.sources.WikimediaCommonsClient
import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.AlbumDetail
import com.amiami.liquidmusic.domain.model.ArchiveItemSummary
import com.amiami.liquidmusic.domain.model.Artist
import com.amiami.liquidmusic.domain.model.ArtistDetail
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

data class SearchResultBundle(
    val source: SearchSource,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val archiveItems: List<ArchiveItemSummary> = emptyList(),
)

data class NewReleasesBundle(
    val newAlbums: List<Album>,
    val featuredAlbums: List<Album>,
    val trendingTracks: List<Track>,
)

/**
 * Unified music catalog repository coordinating all 6 online sources plus the local Room library.
 */
class MusicCatalogRepository(
    private val youTubeRepository: YouTubeRepository,
    private val audiusClient: AudiusClient,
    private val itunesClient: ItunesClient,
    private val internetArchiveClient: InternetArchiveClient,
    private val wikimediaCommonsClient: WikimediaCommonsClient,
    private val jamendoClient: JamendoClient,
    private val libraryRepository: LibraryRepository,
    private val settingsDataStore: SettingsDataStore? = null,
    private val isJapaneseLocale: () -> Boolean = { Locale.getDefault().language.equals("ja", ignoreCase = true) },
) {
    suspend fun search(source: SearchSource, query: String): SearchResultBundle {
        val trimmed = query.trim()
        return when (source) {
            SearchSource.LIBRARY -> SearchResultBundle(
                source = source,
                tracks = libraryRepository.searchLibrary(trimmed),
            )
            SearchSource.YOUTUBE -> {
                val apiKey = settingsDataStore?.getSettings()?.youtubeApiKey.orEmpty()
                SearchResultBundle(
                    source = source,
                    tracks = youTubeRepository.search(trimmed, apiKey = apiKey, limit = 25),
                )
            }
            SearchSource.AUDIUS -> SearchResultBundle(
                source = source,
                tracks = audiusClient.searchTracks(trimmed, limit = 30),
            )
            SearchSource.ITUNES -> coroutineScope {
                val songsDeferred = async { itunesClient.searchSongs(trimmed, limit = 30) }
                val albumsDeferred = async { itunesClient.searchAlbums(trimmed, limit = 12) }
                SearchResultBundle(
                    source = source,
                    tracks = songsDeferred.await(),
                    albums = albumsDeferred.await(),
                )
            }
            SearchSource.INTERNET_ARCHIVE -> SearchResultBundle(
                source = source,
                archiveItems = internetArchiveClient.searchItems(trimmed, rows = 30),
            )
            SearchSource.WIKIMEDIA_COMMONS -> SearchResultBundle(
                source = source,
                tracks = wikimediaCommonsClient.searchTracks(trimmed, limit = 30),
            )
            SearchSource.JAMENDO -> {
                val clientId = settingsDataStore?.getSettings()?.jamendoClientId.orEmpty()
                SearchResultBundle(
                    source = source,
                    tracks = jamendoClient.searchTracks(trimmed, clientId = clientId, limit = 30),
                )
            }
        }
    }

    suspend fun getItunesAlbumDetail(collectionId: String): AlbumDetail? =
        itunesClient.lookupAlbum(collectionId)

    suspend fun getArchiveItemDetail(identifier: String): AlbumDetail =
        internetArchiveClient.getItemDetail(identifier)

    suspend fun getHomeChartAlbums(limit: Int = 14): List<Album> {
        val term = if (isJapaneseLocale()) "J-POP ヒット" else "top hits"
        return itunesClient.searchAlbums(term, limit)
    }

    suspend fun getAudiusTrending(limit: Int = 14): List<Track> =
        audiusClient.trendingTracks(limit)

    suspend fun getNewReleases(): NewReleasesBundle = coroutineScope {
        val ja = isJapaneseLocale()
        val newDeferred = async { itunesClient.searchAlbums(if (ja) "新曲 邦楽" else "new music 2026", 18) }
        val featDeferred = async { itunesClient.searchAlbums(if (ja) "アニメ" else "indie", 12) }
        val trendDeferred = async { runCatching { audiusClient.trendingTracks(20) }.getOrDefault(emptyList()) }
        NewReleasesBundle(
            newAlbums = newDeferred.await(),
            featuredAlbums = featDeferred.await(),
            trendingTracks = trendDeferred.await(),
        )
    }

    /**
     * Loads a combined online + local artist detail view, mirroring `vIArtist` in `legacy-web/app.js`.
     */
    suspend fun getArtistDetail(artistName: String): ArtistDetail = coroutineScope {
        val nameLower = artistName.lowercase()
        fun matchesArtist(candidate: String): Boolean {
            val c = candidate.lowercase()
            return c.isNotBlank() && (c.contains(nameLower) || nameLower.contains(c))
        }

        val itArtistDef = async { runCatching { itunesClient.searchArtist(artistName) }.getOrNull() }
        val auTracksDef = async { runCatching { audiusClient.searchTracks(artistName, 25) }.getOrDefault(emptyList()) }
        val itTracksDef = async { runCatching { itunesClient.searchSongs(artistName, 15) }.getOrDefault(emptyList()) }
        val localTracksDef = async {
            libraryRepository.getLibraryTracks().filter { it.artist.equals(artistName, ignoreCase = true) }
        }

        val itArtist = itArtistDef.await()
        val albums = if (itArtist?.id != null && matchesArtist(itArtist.name)) {
            runCatching { itunesClient.lookupArtistAlbums(itArtist.id, 24) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val auRaw = auTracksDef.await()
        val fullTracks = auRaw.filter { matchesArtist(it.artist) }
        val previewTracks = itTracksDef.await().filter { matchesArtist(it.artist) }
        val localTracks = localTracksDef.await()
        val localIds = localTracks.map { it.id }.toSet()
        val combinedTracks = localTracks + (fullTracks + previewTracks).filter { it.id !in localIds }

        val similarArtists = auRaw
            .filter { !matchesArtist(it.artist) && it.artist.isNotBlank() }
            .distinctBy { it.artist.lowercase() }
            .take(12)
            .map { Artist(name = it.artist, artworkUrl = it.artworkUrl) }

        ArtistDetail(
            artist = Artist(
                name = artistName,
                id = itArtist?.id,
                primaryGenre = itArtist?.primaryGenre,
                artworkUrl = albums.firstOrNull()?.artworkUrl,
                trackCount = combinedTracks.size,
            ),
            tracks = combinedTracks,
            albums = albums,
            similarArtists = similarArtists,
        )
    }
}
