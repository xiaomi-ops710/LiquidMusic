package com.amiami.liquidmusic.data.remote.sources

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.getText
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Wikimedia Commons audio search client.
 * Mirrors `wcSearch` in `legacy-web/app.js` (HTML stripping from metadata and sorting broadly playable
 * mpeg/mp4/mp3/wav formats ahead of ogg/other audio files).
 */
class WikimediaCommonsClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun searchTracks(query: String, limit: Int = 30): List<Track> {
        val gsr = TextParsingUtils.urlEncode("filetype:audio ${query.trim()}")
        val url = "${baseUrl.trimEnd('/')}/w/api.php" +
            "?action=query&generator=search&gsrsearch=$gsr&gsrnamespace=6&gsrlimit=$limit" +
            "&prop=imageinfo&iiprop=url%7Cmime%7Cextmetadata&iiextmetadatafilter=Artist%7CObjectName" +
            "&format=json&origin=*"
        val raw = httpClient.getText(url, logger = logger)
        return parseSearchResponse(raw)
    }

    internal fun parseSearchResponse(rawJson: String): List<Track> {
        val envelope = json.decodeFromString<WikimediaResponse>(rawJson)
        val pages = envelope.query?.pages?.values.orEmpty().sortedBy { it.index }

        val preferred = mutableListOf<Track>()
        val fallback = mutableListOf<Track>()

        for (page in pages) {
            val info = page.imageinfo.firstOrNull() ?: continue
            val mime = info.mime.orEmpty()
            val streamUrl = info.url?.takeIf { it.isNotBlank() } ?: continue
            if (!AUDIO_MIME_REGEX.containsMatchIn(mime)) continue

            val rawObjectName = info.extmetadata?.objectName?.value
            val rawArtist = info.extmetadata?.artist?.value
            val fallbackTitle = page.title.orEmpty()
                .removePrefix("File:")
                .substringBeforeLast('.')
                .ifBlank { "Untitled" }
            val title = TextParsingUtils.stripHtmlTags(rawObjectName).ifBlank { fallbackTitle }
            val artist = TextParsingUtils.stripHtmlTags(rawArtist).ifBlank { "Wikimedia Commons" }

            val track = Track(
                id = "wc${page.pageid}",
                title = title,
                artist = artist,
                album = "Wikimedia Commons",
                durationMs = 0L,
                streamUrl = streamUrl,
                artworkUrl = null,
                source = AudioSource.WIKIMEDIA_COMMONS,
                mimeType = mime,
            )

            if (PREFERRED_MIME_REGEX.containsMatchIn(mime)) {
                preferred.add(track)
            } else {
                fallback.add(track)
            }
        }
        return preferred + fallback
    }

    @Serializable
    private data class WikimediaResponse(
        val query: WikimediaQuery? = null,
    )

    @Serializable
    private data class WikimediaQuery(
        val pages: Map<String, WikimediaPage> = emptyMap(),
    )

    @Serializable
    private data class WikimediaPage(
        val pageid: Long = 0L,
        val index: Int = Int.MAX_VALUE,
        val title: String? = null,
        val imageinfo: List<WikimediaImageInfo> = emptyList(),
    )

    @Serializable
    private data class WikimediaImageInfo(
        val url: String? = null,
        val mime: String? = null,
        val extmetadata: WikimediaExtMetadata? = null,
    )

    @Serializable
    private data class WikimediaExtMetadata(
        @SerialName("Artist") val artist: WikimediaMetaValue? = null,
        @SerialName("ObjectName") val objectName: WikimediaMetaValue? = null,
    )

    @Serializable
    private data class WikimediaMetaValue(
        val value: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://commons.wikimedia.org"
        private val AUDIO_MIME_REGEX = Regex("audio|ogg", RegexOption.IGNORE_CASE)
        private val PREFERRED_MIME_REGEX = Regex("mpeg|mp4|mp3|wav", RegexOption.IGNORE_CASE)
    }
}
