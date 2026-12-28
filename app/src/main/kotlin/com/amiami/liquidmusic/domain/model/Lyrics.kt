package com.amiami.liquidmusic.domain.model

/**
 * Single timestamped lyric line (or interlude indicator `♪`).
 */
data class LyricLine(
    val timeSec: Double,
    val text: String,
    val isInterlude: Boolean = false,
    val endTimeSec: Double? = null,
)

/**
 * Parsed lyrics payload returned by LRCLIB.
 */
data class Lyrics(
    val synced: List<LyricLine>? = null,
    val plain: String = "",
) {
    val hasSynced: Boolean
        get() = !synced.isNullOrEmpty()

    val hasAnyText: Boolean
        get() = hasSynced || plain.isNotBlank()
}
