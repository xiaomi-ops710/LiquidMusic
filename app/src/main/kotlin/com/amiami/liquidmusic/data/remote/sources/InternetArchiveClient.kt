package com.amiami.liquidmusic.data.remote.sources

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.getText
import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.AlbumDetail
import com.amiami.liquidmusic.domain.model.ArchiveItemSummary
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient

/**
 * Internet Archive audio search and item metadata client.
 * Mirrors `iaSearch` and `iaItem` in `legacy-web/app.js` (mp3/m4a filtering, sample/spectrogram exclusion,
 * case-insensitive title deduplication, and natural numeric filename sorting).
 */
class InternetArchiveClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun searchItems(query: String, rows: Int = 30): List<ArchiveItemSummary> {
        val qParam = TextParsingUtils.urlEncode("(${query.trim()}) AND mediatype:audio")
        val url = "${baseUrl.trimEnd('/')}/advancedsearch.php" +
            "?q=$qParam&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator" +
            "&sort%5B%5D=downloads+desc&rows=$rows&output=json"
        val raw = httpClient.getText(url, logger = logger)
        return parseSearchResponse(raw)
    }

    suspend fun getItemDetail(identifier: String): AlbumDetail {
        val encodedId = TextParsingUtils.urlEncode(identifier)
        val url = "${baseUrl.trimEnd('/')}/metadata/$encodedId"
        val raw = httpClient.getText(url, logger = logger)
        return parseItemMetadata(raw, identifier)
    }

    internal fun parseSearchResponse(rawJson: String): List<ArchiveItemSummary> {
        val cleanBase = baseUrl.trimEnd('/')
        val response = json.decodeFromString<ArchiveSearchEnvelope>(rawJson)
        return response.response?.docs.orEmpty().mapNotNull { doc ->
            val id = doc.identifier?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ArchiveItemSummary(
                identifier = id,
                title = extractString(doc.title).ifBlank { id },
                creator = extractString(doc.creator),
                artworkUrl = "$cleanBase/services/img/${TextParsingUtils.urlEncode(id)}",
            )
        }
    }

    internal fun parseItemMetadata(rawJson: String, identifier: String): AlbumDetail {
        val cleanBase = baseUrl.trimEnd('/')
        val encodedId = TextParsingUtils.urlEncode(identifier)
        val payload = json.decodeFromString<ArchiveMetadataResponse>(rawJson)
        val md = payload.metadata
        val albumTitle = extractString(md?.title).ifBlank { identifier }
        val albumCreator = extractString(md?.creator).ifBlank { "Internet Archive" }
        val artworkUrl = "$cleanBase/services/img/$encodedId"

        val seenTitles = HashSet<String>()
        val matched = mutableListOf<Pair<String, Track>>()

        for (file in payload.files) {
            val name = file.name ?: continue
            if (!AUDIO_EXT_REGEX.containsMatchIn(name) || EXCLUDED_NAME_REGEX.containsMatchIn(name)) {
                continue
            }
            val derivedTitle = file.title?.takeIf { it.isNotBlank() }
                ?: name.substringAfterLast('/').substringBeforeLast('.')
            val dedupeKey = derivedTitle.lowercase()
            if (!seenTitles.add(dedupeKey)) continue

            val encodedPath = name.split('/').joinToString("/") { TextParsingUtils.urlEncode(it) }
            val track = Track(
                id = "ia$identifier/$name",
                title = derivedTitle,
                artist = extractString(file.creator).ifBlank { albumCreator },
                album = albumTitle,
                durationMs = Track.secondsToMs(TextParsingUtils.parseDurationSeconds(file.length)),
                streamUrl = "$cleanBase/download/$encodedId/$encodedPath",
                artworkUrl = artworkUrl,
                source = AudioSource.INTERNET_ARCHIVE,
            )
            matched.add(name to track)
        }

        val sortedTracks = matched
            .sortedWith { a, b -> TextParsingUtils.naturalOrderComparator.compare(a.first, b.first) }
            .map { it.second }

        val album = Album(
            id = "iaitem:$identifier",
            title = albumTitle,
            artist = albumCreator,
            artworkUrl = artworkUrl,
            source = AudioSource.INTERNET_ARCHIVE,
            archiveIdentifier = identifier,
            trackCount = sortedTracks.size,
        )
        return AlbumDetail(album = album, tracks = sortedTracks)
    }

    private fun extractString(element: JsonElement?): String = when (element) {
        null -> ""
        is JsonPrimitive -> element.contentOrNull.orEmpty().trim()
        is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
        else -> ""
    }

    @Serializable
    private data class ArchiveSearchEnvelope(
        val response: ArchiveSearchBody? = null,
    )

    @Serializable
    private data class ArchiveSearchBody(
        val docs: List<ArchiveDocDto> = emptyList(),
    )

    @Serializable
    private data class ArchiveDocDto(
        val identifier: String? = null,
        val title: JsonElement? = null,
        val creator: JsonElement? = null,
    )

    @Serializable
    private data class ArchiveMetadataResponse(
        val metadata: ArchiveMetadataDto? = null,
        val files: List<ArchiveFileDto> = emptyList(),
    )

    @Serializable
    private data class ArchiveMetadataDto(
        val title: JsonElement? = null,
        val creator: JsonElement? = null,
    )

    @Serializable
    private data class ArchiveFileDto(
        val name: String? = null,
        val title: String? = null,
        val creator: JsonElement? = null,
        val length: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://archive.org"
        private val AUDIO_EXT_REGEX = Regex("\\.(mp3|m4a)$", RegexOption.IGNORE_CASE)
        private val EXCLUDED_NAME_REGEX = Regex("_sample|_spectrogram", RegexOption.IGNORE_CASE)
    }
}
