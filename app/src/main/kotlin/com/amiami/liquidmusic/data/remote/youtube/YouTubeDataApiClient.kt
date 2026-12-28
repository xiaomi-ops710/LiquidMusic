package com.amiami.liquidmusic.data.remote.youtube

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.getText
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Official YouTube Data API v3 search client (used first when the user supplies an API key).
 * Mirrors `ytApiSearch` in `legacy-web/app.js`.
 */
class YouTubeDataApiClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun search(query: String, apiKey: String, maxResults: Int = 25): List<Track> {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) { "YouTube Data API key is empty" }
        val cleanBase = baseUrl.trimEnd('/')
        val searchUrl = "$cleanBase/youtube/v3/search" +
            "?part=snippet&type=video&videoCategoryId=10&maxResults=$maxResults" +
            "&q=${TextParsingUtils.urlEncode(query.trim())}" +
            "&key=${TextParsingUtils.urlEncode(cleanKey)}"
        val searchBody = httpClient.getText(searchUrl, logger = logger)
        val searchResp = json.decodeFromString<SearchListResponse>(searchBody)
        val items = searchResp.items.filter { !it.id?.videoId.isNullOrBlank() }
        if (items.isEmpty()) return emptyList()

        val durations = runCatching {
            val ids = items.mapNotNull { it.id?.videoId }.joinToString(",")
            val detailUrl = "$cleanBase/youtube/v3/videos" +
                "?part=contentDetails&id=${TextParsingUtils.urlEncode(ids)}" +
                "&key=${TextParsingUtils.urlEncode(cleanKey)}"
            val detailBody = httpClient.getText(detailUrl, logger = logger)
            parseDurationMap(detailBody)
        }.getOrDefault(emptyMap())

        return items.mapNotNull { item ->
            val videoId = item.id?.videoId ?: return@mapNotNull null
            val snippet = item.snippet ?: return@mapNotNull null
            Track.youtubeTrack(
                videoId = videoId,
                title = TextParsingUtils.decodeHtmlEntities(snippet.title),
                artist = TextParsingUtils.decodeHtmlEntities(snippet.channelTitle),
                durationSec = durations[videoId] ?: 0.0,
            )
        }
    }

    internal fun parseDurationMap(rawJson: String): Map<String, Double> {
        val resp = json.decodeFromString<VideosListResponse>(rawJson)
        return resp.items.mapNotNull { item ->
            val id = item.id ?: return@mapNotNull null
            val dur = TextParsingUtils.parseIso8601DurationSeconds(item.contentDetails?.duration)
            id to dur
        }.toMap()
    }

    @Serializable
    private data class SearchListResponse(
        val items: List<SearchItem> = emptyList(),
    )

    @Serializable
    private data class SearchItem(
        val id: VideoIdDto? = null,
        val snippet: SnippetDto? = null,
    )

    @Serializable
    private data class VideoIdDto(
        val videoId: String? = null,
    )

    @Serializable
    private data class SnippetDto(
        val title: String? = null,
        val channelTitle: String? = null,
    )

    @Serializable
    private data class VideosListResponse(
        val items: List<VideoDetailItem> = emptyList(),
    )

    @Serializable
    private data class VideoDetailItem(
        val id: String? = null,
        val contentDetails: ContentDetailsDto? = null,
    )

    @Serializable
    private data class ContentDetailsDto(
        val duration: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://www.googleapis.com"
    }
}
