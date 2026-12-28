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
 * Audius Public Discovery API v1 client (full-track streaming).
 * Mirrors `auFetch`, `auSearch`, `auTrending`, and `fromAu` in `legacy-web/app.js`.
 */
class AudiusClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val appName: String = DEFAULT_APP_NAME,
) {
    suspend fun searchTracks(query: String, limit: Int = 25): List<Track> {
        val encoded = TextParsingUtils.urlEncode(query.trim())
        val url = "${baseUrl.trimEnd('/')}/tracks/search?query=$encoded&limit=$limit&app_name=$appName"
        val payload = httpClient.getText(url, logger = logger)
        return parseTrackList(payload)
    }

    suspend fun trendingTracks(limit: Int = 14): List<Track> {
        val url = "${baseUrl.trimEnd('/')}/tracks/trending?limit=$limit&app_name=$appName"
        val payload = httpClient.getText(url, logger = logger)
        return parseTrackList(payload)
    }

    internal fun parseTrackList(rawJson: String): List<Track> {
        val response = json.decodeFromString<AudiusTracksResponse>(rawJson)
        val cleanBase = baseUrl.trimEnd('/')
        return response.data.mapNotNull { dto ->
            val id = dto.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val art = dto.artwork?.size480
                ?: dto.artwork?.size1000
                ?: dto.artwork?.size150
            Track(
                id = "au$id",
                title = dto.title?.takeIf { it.isNotBlank() } ?: "Untitled",
                artist = dto.user?.name.orEmpty(),
                album = dto.genre.orEmpty(),
                durationMs = Track.secondsToMs(dto.duration ?: 0.0),
                streamUrl = "$cleanBase/tracks/$id/stream?app_name=$appName",
                artworkUrl = art,
                source = AudioSource.AUDIUS,
            )
        }
    }

    @Serializable
    private data class AudiusTracksResponse(
        val data: List<AudiusTrackDto> = emptyList(),
    )

    @Serializable
    private data class AudiusTrackDto(
        val id: String? = null,
        val title: String? = null,
        val genre: String? = null,
        val duration: Double? = null,
        val user: AudiusUserDto? = null,
        val artwork: AudiusArtworkDto? = null,
    )

    @Serializable
    private data class AudiusUserDto(
        val name: String? = null,
    )

    @Serializable
    private data class AudiusArtworkDto(
        @SerialName("150x150") val size150: String? = null,
        @SerialName("480x480") val size480: String? = null,
        @SerialName("1000x1000") val size1000: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://api.audius.co/v1"
        const val DEFAULT_APP_NAME = "liquidmusic_android"
    }
}
