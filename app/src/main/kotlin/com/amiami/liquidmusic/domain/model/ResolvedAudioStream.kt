package com.amiami.liquidmusic.domain.model

/**
 * Identifies which YouTube extraction backend / client produced a resolved stream.
 * Used by Phase 2 Media3 `ResolvingDataSource` to rotate away from a client on HTTP 403 / playback errors.
 */
enum class YouTubeClientKind {
    INNER_TUBE_ANDROID_MUSIC,
    INNER_TUBE_ANDROID_VR,
    INNER_TUBE_IOS,
    INNER_TUBE_TV_EMBEDDED,
    INNER_TUBE_WEB_REMIX,
    NEWPIPE_EXTRACTOR,
    PIPED,
    INVIDIOUS,
}

/**
 * Playable audio stream URL and metadata resolved for a YouTube video.
 */
data class ResolvedAudioStream(
    val videoId: String,
    val url: String,
    val mimeType: String? = null,
    val bitrateKbps: Int = 0,
    val contentLength: Long? = null,
    val expiresAtEpochMs: Long? = null,
    val headers: Map<String, String> = emptyMap(),
    val client: YouTubeClientKind,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis(), safetyMarginMs: Long = 60_000L): Boolean {
        val exp = expiresAtEpochMs ?: return false
        return nowMs + safetyMarginMs >= exp
    }
}
