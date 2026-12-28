package com.amiami.liquidmusic.data.lyrics

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.getText
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Lyrics
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * LRCLIB synchronized & plain lyrics repository.
 * Mirrors `fetchLyrics()` in `legacy-web/app.js` including YouTube title candidate expansion,
 * duration tolerance matching (`max(6s, 3%)`), synced preference, and overflow rejection (`> dur + 10s`).
 */
class LyricsRepository(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val cache = ConcurrentHashMap<String, CachedLyricsResult>()

    suspend fun getLyrics(track: Track, forceRefresh: Boolean = false): Lyrics? {
        if (!forceRefresh) {
            cache[track.id]?.let { return it.lyrics }
        }

        val isYouTube = track.source == AudioSource.YOUTUBE
        val durationSec = track.durationSec
        val candidates = if (isYouTube) {
            YouTubeTitleNormalizer.candidates(track.title, track.artist)
        } else {
            listOf(track.title.trim() to track.artist.trim())
        }

        var matched: LrcLibRecord? = null
        val cleanBase = baseUrl.trimEnd('/')

        for ((candTitle, candArtist) in candidates) {
            if (candTitle.isBlank()) continue
            val queryParams = buildString {
                append("track_name=").append(TextParsingUtils.urlEncode(candTitle))
                if (candArtist.isNotBlank()) {
                    append("&artist_name=").append(TextParsingUtils.urlEncode(candArtist))
                }
            }

            if (!isYouTube) {
                val exactUrl = buildString {
                    append(cleanBase).append("/api/get?").append(queryParams)
                    if (track.album.isNotBlank()) {
                        append("&album_name=").append(TextParsingUtils.urlEncode(track.album))
                    }
                    if (durationSec > 0.0 && track.source != AudioSource.ITUNES) {
                        append("&duration=").append(durationSec.roundToInt())
                    }
                }
                val exact = fetchRecord(exactUrl)
                if (exact != null && exact.hasLyrics() && isDurationCompatible(exact.duration, durationSec)) {
                    matched = exact
                    break
                }
            }

            val structuredSearch = fetchRecordList("$cleanBase/api/search?$queryParams")
            matched = pickBestMatch(structuredSearch, durationSec)
            if (matched != null) break

            val freeQuery = if (candArtist.isNotBlank()) "$candArtist $candTitle" else candTitle
            val freeSearch = fetchRecordList("$cleanBase/api/search?q=${TextParsingUtils.urlEncode(freeQuery)}")
            matched = pickBestMatch(freeSearch, durationSec)
            if (matched != null) break
        }

        val result = matched?.let { record ->
            val rawSynced = LrcParser.parse(record.syncedLyrics)
            val validated = LrcParser.validateAgainstDuration(rawSynced, durationSec)
            val displaySynced = validated?.let { LrcParser.buildDisplayLines(it, durationSec) }
            Lyrics(
                synced = displaySynced,
                plain = record.plainLyrics.orEmpty(),
            )
        }

        cache[track.id] = CachedLyricsResult(result)
        return result
    }

    fun clearCache() {
        cache.clear()
    }

    private suspend fun fetchRecord(url: String): LrcLibRecord? = runCatching {
        val raw = httpClient.getText(url, logger = logger)
        json.decodeFromString<LrcLibRecord>(raw)
    }.getOrNull()

    private suspend fun fetchRecordList(url: String): List<LrcLibRecord> = runCatching {
        val raw = httpClient.getText(url, logger = logger)
        json.decodeFromString<List<LrcLibRecord>>(raw)
    }.getOrDefault(emptyList())

    internal fun pickBestMatch(records: List<LrcLibRecord>, trackDurationSec: Double): LrcLibRecord? {
        val filtered = records.filter { rec ->
            rec.hasLyrics() && isDurationCompatible(rec.duration, trackDurationSec)
        }
        if (filtered.isEmpty()) return null
        val sorted = if (trackDurationSec > 0.0) {
            filtered.sortedBy { abs((it.duration ?: 0.0) - trackDurationSec) }
        } else {
            filtered
        }
        return sorted.firstOrNull { !it.syncedLyrics.isNullOrBlank() } ?: sorted.first()
    }

    internal fun isDurationCompatible(candidateDurationSec: Double?, trackDurationSec: Double): Boolean {
        if (trackDurationSec <= 0.0 || candidateDurationSec == null || candidateDurationSec <= 0.0) {
            return true
        }
        val tolerance = max(6.0, trackDurationSec * 0.03)
        return abs(candidateDurationSec - trackDurationSec) <= tolerance
    }

    private data class CachedLyricsResult(val lyrics: Lyrics?)

    @Serializable
    internal data class LrcLibRecord(
        val trackName: String? = null,
        val artistName: String? = null,
        val albumName: String? = null,
        val duration: Double? = null,
        val syncedLyrics: String? = null,
        val plainLyrics: String? = null,
    ) {
        fun hasLyrics(): Boolean = !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://lrclib.net"
    }
}
