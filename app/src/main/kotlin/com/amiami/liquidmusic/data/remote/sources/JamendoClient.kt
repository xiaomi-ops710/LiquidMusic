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
import java.io.IOException

class JamendoApiException(message: String) : IOException(message)

/**
 * Jamendo v3.0 Creative Commons music API client.
 * Mirrors `jamSearch` in `legacy-web/app.js`.
 */
class JamendoClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    suspend fun searchTracks(query: String, clientId: String, limit: Int = 30): List<Track> {
        val trimmedKey = clientId.trim()
        if (trimmedKey.isEmpty()) {
            throw JamendoApiException("Jamendo client_id is not configured")
        }
        val url = "${baseUrl.trimEnd('/')}/v3.0/tracks/" +
            "?client_id=${TextParsingUtils.urlEncode(trimmedKey)}" +
            "&format=json&limit=$limit&audioformat=mp32&imagesize=400" +
            "&search=${TextParsingUtils.urlEncode(query.trim())}"
        val raw = httpClient.getText(url, logger = logger)
        return parseTracksResponse(raw)
    }

    internal fun parseTracksResponse(rawJson: String): List<Track> {
        val response = json.decodeFromString<JamendoResponse>(rawJson)
        if (response.headers?.status.equals("failed", ignoreCase = true)) {
            throw JamendoApiException(response.headers?.errorMessage ?: "Jamendo API returned failed status")
        }
        return response.results.mapNotNull { item ->
            val id = item.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val audio = item.audio?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Track(
                id = "jm$id",
                title = item.name?.takeIf { it.isNotBlank() } ?: "Untitled",
                artist = item.artistName.orEmpty(),
                album = item.albumName.orEmpty(),
                durationMs = Track.secondsToMs(item.duration ?: 0.0),
                streamUrl = audio,
                artworkUrl = item.image?.takeIf { it.isNotBlank() },
                source = AudioSource.JAMENDO,
            )
        }
    }

    @Serializable
    private data class JamendoResponse(
        val headers: JamendoHeaders? = null,
        val results: List<JamendoTrackDto> = emptyList(),
    )

    @Serializable
    private data class JamendoHeaders(
        val status: String? = null,
        @SerialName("error_message") val errorMessage: String? = null,
    )

    @Serializable
    private data class JamendoTrackDto(
        val id: String? = null,
        val name: String? = null,
        @SerialName("artist_name") val artistName: String? = null,
        @SerialName("album_name") val albumName: String? = null,
        val duration: Double? = null,
        val audio: String? = null,
        val image: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://api.jamendo.com"
    }
}
