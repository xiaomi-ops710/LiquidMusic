package com.amiami.liquidmusic.domain.model

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlin.math.roundToLong

/**
 * Core audio track domain model.
 * Preserves full compatibility with `legacy-web/app.js` track objects while adding
 * Android-native local URI / offline cache metadata.
 */
data class Track(
    val id: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val streamUrl: String? = null,
    val artworkUrl: String? = null,
    val source: AudioSource = AudioSource.URL,
    val youtubeId: String? = null,
    val collectionId: String? = null,
    val addedAt: Long = 0L,
    val localUri: String? = null,
    val localArtPath: String? = null,
    val mimeType: String? = null,
    val fileSizeBytes: Long? = null,
    val isDownloaded: Boolean = false,
) {
    val durationSec: Double
        get() = durationMs / 1000.0

    val isLocal: Boolean
        get() = source == AudioSource.UPLOAD || !localUri.isNullOrBlank()

    val isYouTube: Boolean
        get() = source == AudioSource.YOUTUBE && !youtubeId.isNullOrBlank()

    val isPreviewOnly: Boolean
        get() = source == AudioSource.ITUNES

    companion object {
        fun secondsToMs(seconds: Double): Long =
            if (seconds.isFinite() && seconds > 0.0) (seconds * 1000.0).roundToLong() else 0L

        fun youtubeTrack(
            videoId: String,
            title: String,
            artist: String?,
            durationSec: Double = 0.0,
            artworkUrl: String? = null,
        ): Track {
            val normalizedArtist = (artist?.takeIf { it.isNotBlank() } ?: "YouTube")
                .removeSuffix(" - Topic")
                .trim()
            return Track(
                id = "yt$videoId",
                title = title.ifBlank { "Untitled" },
                artist = normalizedArtist,
                album = "YouTube",
                durationMs = secondsToMs(durationSec),
                streamUrl = null,
                artworkUrl = artworkUrl ?: "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
                source = AudioSource.YOUTUBE,
                youtubeId = videoId,
            )
        }
    }
}

/**
 * Creates a [Track] from an external direct audio URL, matching `addUrlFlow()` in `legacy-web/app.js`.
 */
object ExternalUrlTrackFactory {
    private val HTTP_REGEX = Regex("^https?://.+", RegexOption.IGNORE_CASE)

    fun create(
        rawUrl: String,
        customTitle: String? = null,
        albumLabel: String = "Web",
        nowMs: Long = System.currentTimeMillis(),
        idGenerator: () -> String = { "ur" + UUID.randomUUID().toString().replace("-", "").take(10) },
    ): Track? {
        val url = rawUrl.trim()
        if (!HTTP_REGEX.matches(url)) return null

        val lastSegment = url.substringAfterLast('/').substringBefore('?').substringBefore('#')
        val decodedName = runCatching {
            URLDecoder.decode(lastSegment, StandardCharsets.UTF_8.name())
        }.getOrDefault(lastSegment).trim()

        val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
        val resolvedTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: decodedName.takeIf { it.isNotEmpty() }
            ?: url

        return Track(
            id = idGenerator(),
            title = resolvedTitle,
            artist = host,
            album = albumLabel,
            durationMs = 0L,
            streamUrl = url,
            artworkUrl = null,
            source = AudioSource.URL,
            addedAt = nowMs,
        )
    }
}
