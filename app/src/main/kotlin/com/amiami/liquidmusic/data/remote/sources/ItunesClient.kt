package com.amiami.liquidmusic.data.remote.sources

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.getText
import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.AlbumDetail
import com.amiami.liquidmusic.domain.model.Artist
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.Locale

/**
 * iTunes Search & Lookup API client (30s track previews, albums, and artist lookups).
 * Mirrors `itunes`, `itSongs`, `itAlbums`, `vIAlbum`, and `vIArtist` in `legacy-web/app.js`.
 */
class ItunesClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val isJapaneseLocale: () -> Boolean = { Locale.getDefault().language.equals("ja", ignoreCase = true) },
) {
    suspend fun searchSongs(term: String, limit: Int = 25): List<Track> {
        val enc = TextParsingUtils.urlEncode(term.trim())
        val raw = request("search?term=$enc&media=music&entity=song&limit=$limit")
        return parseSongs(raw)
    }

    suspend fun searchAlbums(term: String, limit: Int = 12): List<Album> {
        val enc = TextParsingUtils.urlEncode(term.trim())
        val raw = request("search?term=$enc&media=music&entity=album&limit=$limit")
        return parseAlbums(raw)
    }

    suspend fun lookupAlbum(collectionId: String): AlbumDetail? {
        val cleanId = collectionId.trim().removePrefix("ialbum:")
        val enc = TextParsingUtils.urlEncode(cleanId)
        val raw = request("lookup?id=$enc&entity=song")
        return parseAlbumDetail(raw, cleanId)
    }

    suspend fun searchArtist(name: String): Artist? {
        val enc = TextParsingUtils.urlEncode(name.trim())
        val raw = request("search?term=$enc&entity=musicArtist&limit=1")
        return parseArtists(raw).firstOrNull()
    }

    suspend fun lookupArtistAlbums(artistId: String, limit: Int = 24): List<Album> {
        val enc = TextParsingUtils.urlEncode(artistId.trim())
        val raw = request("lookup?id=$enc&entity=album&limit=$limit")
        return parseAlbums(raw)
    }

    private suspend fun request(path: String): String {
        val ja = isJapaneseLocale()
        val sep = if ('?' in path) '&' else '?'
        val localeParams = "country=${if (ja) "jp" else "us"}" + if (ja) "&lang=ja_jp" else ""
        val url = "${baseUrl.trimEnd('/')}/${path.trimStart('/')}$sep$localeParams"
        return httpClient.getText(url, logger = logger)
    }

    internal fun parseSongs(rawJson: String): List<Track> {
        val response = json.decodeFromString<ItunesResponse>(rawJson)
        return response.results.mapNotNull { item ->
            val preview = item.previewUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val trackId = item.trackId ?: return@mapNotNull null
            Track(
                id = "it$trackId",
                title = item.trackName?.takeIf { it.isNotBlank() } ?: "Untitled",
                artist = item.artistName.orEmpty(),
                album = item.collectionName.orEmpty(),
                durationMs = 0L, // Preview tracks intentionally report 0 until probed (matches app.js `fromIt`)
                streamUrl = preview,
                artworkUrl = upgradeArtwork(item.artworkUrl100, "600x600"),
                source = AudioSource.ITUNES,
                collectionId = item.collectionId?.toString(),
            )
        }
    }

    internal fun parseAlbums(rawJson: String): List<Album> {
        val response = json.decodeFromString<ItunesResponse>(rawJson)
        return response.results.mapNotNull { item ->
            val cid = item.collectionId ?: return@mapNotNull null
            if (item.wrapperType != null && item.wrapperType != "collection") return@mapNotNull null
            val name = item.collectionName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Album(
                id = "ialbum:$cid",
                title = name,
                artist = item.artistName.orEmpty(),
                artworkUrl = upgradeArtwork(item.artworkUrl100, "600x600"),
                genre = item.primaryGenreName,
                releaseYear = item.releaseDate?.take(4),
                source = AudioSource.ITUNES,
                collectionId = cid.toString(),
                trackCount = item.trackCount ?: 0,
            )
        }
    }

    internal fun parseAlbumDetail(rawJson: String, fallbackCollectionId: String): AlbumDetail? {
        val response = json.decodeFromString<ItunesResponse>(rawJson)
        val collection = response.results.firstOrNull {
            it.wrapperType == "collection" || it.collectionId != null
        } ?: return null
        val cid = (collection.collectionId?.toString() ?: fallbackCollectionId)
        val album = Album(
            id = "ialbum:$cid",
            title = collection.collectionName.orEmpty().ifBlank { "Untitled" },
            artist = collection.artistName.orEmpty(),
            artworkUrl = upgradeArtwork(collection.artworkUrl100, "600x600"),
            genre = collection.primaryGenreName,
            releaseYear = collection.releaseDate?.take(4),
            source = AudioSource.ITUNES,
            collectionId = cid,
            trackCount = collection.trackCount ?: 0,
        )
        val tracks = response.results
            .filter { it.wrapperType == "track" && !it.previewUrl.isNullOrBlank() && it.trackId != null }
            .map { item ->
                Track(
                    id = "it${item.trackId}",
                    title = item.trackName?.takeIf { it.isNotBlank() } ?: "Untitled",
                    artist = item.artistName.orEmpty(),
                    album = item.collectionName ?: album.title,
                    durationMs = 0L,
                    streamUrl = item.previewUrl,
                    artworkUrl = upgradeArtwork(item.artworkUrl100, "600x600") ?: album.artworkUrl,
                    source = AudioSource.ITUNES,
                    collectionId = item.collectionId?.toString() ?: cid,
                )
            }
        return AlbumDetail(album = album, tracks = tracks)
    }

    internal fun parseArtists(rawJson: String): List<Artist> {
        val response = json.decodeFromString<ItunesResponse>(rawJson)
        return response.results.mapNotNull { item ->
            val name = item.artistName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Artist(
                name = name,
                id = item.artistId?.toString(),
                primaryGenre = item.primaryGenreName,
            )
        }
    }

    private fun upgradeArtwork(url: String?, size: String): String? =
        url?.takeIf { it.isNotBlank() }?.replace("100x100", size)

    @Serializable
    private data class ItunesResponse(
        val results: List<ItunesItemDto> = emptyList(),
    )

    @Serializable
    private data class ItunesItemDto(
        val wrapperType: String? = null,
        val trackId: Long? = null,
        val trackName: String? = null,
        val artistId: Long? = null,
        val artistName: String? = null,
        val collectionId: Long? = null,
        val collectionName: String? = null,
        val previewUrl: String? = null,
        val artworkUrl100: String? = null,
        val primaryGenreName: String? = null,
        val releaseDate: String? = null,
        val trackCount: Int? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://itunes.apple.com"
    }
}
