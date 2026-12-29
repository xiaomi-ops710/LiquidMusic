package com.amiami.liquidmusic.data.lyrics

import com.amiami.liquidmusic.domain.model.LyricLine

/**
 * Pure Kotlin LRC parser, interlude/intro dot builder, sync matcher, and YouTube title normalizer.
 * Faithfully mirrors `parseLrc`, `lyCands`, `lyBuild`, and `lyricSync` in `legacy-web/app.js`.
 */
object LrcParser {
    private val LRC_LINE_REGEX = Regex("^\\[(\\d+):(\\d+(?:\\.\\d+)?)\\](.*)$")
    private val MULTI_TAG_PREFIX_REGEX = Regex("^((?:\\[\\d+:\\d+(?:\\.\\d+)?\\])+)(.*)$")
    private val SINGLE_TAG_REGEX = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]")

    fun parse(raw: String?): List<LyricLine>? {
        if (raw.isNullOrBlank()) return null
        val out = mutableListOf<LyricLine>()

        for (rawLine in raw.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val multiMatch = MULTI_TAG_PREFIX_REGEX.matchEntire(trimmed)
            if (multiMatch != null) {
                val tagsPart = multiMatch.groupValues[1]
                val text = multiMatch.groupValues[2].trim()
                val isInterlude = text.isEmpty() || text == "♪"
                for (tagMatch in SINGLE_TAG_REGEX.findAll(tagsPart)) {
                    val mins = tagMatch.groupValues[1].toIntOrNull() ?: continue
                    val secs = tagMatch.groupValues[2].toDoubleOrNull() ?: continue
                    val timeSec = mins * 60.0 + secs
                    out.add(
                        LyricLine(
                            timeSec = timeSec,
                            text = if (isInterlude) "♪" else text,
                            isInterlude = isInterlude,
                        ),
                    )
                }
            } else {
                val match = LRC_LINE_REGEX.matchEntire(trimmed) ?: continue
                val mins = match.groupValues[1].toIntOrNull() ?: continue
                val secs = match.groupValues[2].toDoubleOrNull() ?: continue
                val text = match.groupValues[3].trim()
                val isInterlude = text.isEmpty() || text == "♪"
                out.add(
                    LyricLine(
                        timeSec = mins * 60.0 + secs,
                        text = if (isInterlude) "♪" else text,
                        isInterlude = isInterlude,
                    ),
                )
            }
        }

        if (out.isEmpty()) return null
        return out.sortedBy { it.timeSec }
    }

    /**
     * Rejects synced lyrics whose final line exceeds `durationSec + 10s` (parity with `fetchLyrics`).
     */
    fun validateAgainstDuration(lines: List<LyricLine>?, durationSec: Double): List<LyricLine>? {
        if (lines.isNullOrEmpty()) return null
        if (durationSec > 0.0 && lines.last().timeSec > durationSec + 10.0) {
            return null
        }
        return lines
    }

    /**
     * Enriches parsed lines with interlude end timestamps and prepends an intro dot (`♪` at `t=0`)
     * when the first lyric line starts after 6 seconds (parity with `lyBuild`).
     */
    fun buildDisplayLines(lines: List<LyricLine>, durationSec: Double = 0.0): List<LyricLine> {
        if (lines.isEmpty()) return emptyList()
        val result = lines.mapIndexed { index, line ->
            if (line.isInterlude) {
                val nextTime = lines.getOrNull(index + 1)?.timeSec
                val endSec = nextTime ?: if (durationSec > line.timeSec) durationSec else line.timeSec + 8.0
                line.copy(text = "♪", endTimeSec = endSec)
            } else {
                line
            }
        }.toMutableList()

        if (result.first().timeSec > INTRO_DOT_THRESHOLD_SEC) {
            result.add(
                0,
                LyricLine(
                    timeSec = 0.0,
                    text = "♪",
                    isInterlude = true,
                    endTimeSec = result.first().timeSec,
                ),
            )
        }
        return result
    }

    /**
     * Computes active line index at [positionSec] via O(log N) binary search, applying the
     * `+0.25s` lead and user [offsetSec] (parity with `lyricSync`).
     */
    fun activeLineIndex(
        lines: List<LyricLine>,
        positionSec: Double,
        offsetSec: Double = 0.0,
    ): Int {
        if (lines.isEmpty()) return -1
        val effective = positionSec + SYNC_LEAD_SEC + offsetSec
        if (effective < lines.first().timeSec) return -1
        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeSec <= effective) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    const val INTRO_DOT_THRESHOLD_SEC = 6.0
    const val SYNC_LEAD_SEC = 0.25
}

/**
 * Pure monotonic clock interpolator keeping synced lyric highlighting tight between player polls
 * while honoring playback speed and guarding against clock stalls or overshoot.
 */
object LyricSyncInterpolator {
    const val MAX_INTERPOLATION_DELTA_MS = 1_000L

    fun computePositionMs(
        anchorPositionMs: Long,
        anchorElapsedRealtimeMs: Long,
        nowElapsedRealtimeMs: Long,
        isPlaying: Boolean,
        playbackSpeed: Float,
        durationMs: Long,
    ): Long {
        val safeAnchor = anchorPositionMs.coerceAtLeast(0L)
        if (!isPlaying || anchorElapsedRealtimeMs <= 0L) return safeAnchor
        val elapsedDelta = (nowElapsedRealtimeMs - anchorElapsedRealtimeMs)
            .coerceIn(0L, MAX_INTERPOLATION_DELTA_MS)
        val speed = playbackSpeed.coerceIn(0.5f, 2.5f)
        val interpolated = safeAnchor + kotlin.math.round(elapsedDelta * speed).toLong()
        return if (durationMs > 0L) interpolated.coerceIn(0L, durationMs) else interpolated
    }
}

/**
 * Generates up to 6 normalized `(trackName, artistName)` search candidates for LRCLIB from noisy
 * YouTube titles (stripping `【公式MV】`, `Official Video`, `feat.`, `- Topic`, etc.).
 * Faithfully ports `lyCands()` from `legacy-web/app.js`.
 */
object YouTubeTitleNormalizer {
    private val FULLWIDTH_BRACKETS = Regex("［([^］]*)］")
    private val FULLWIDTH_PARENS = Regex("（([^）]*)）")
    private val BRACKET_NOISE = Regex(
        "[【\\[(（][^】\\])）]*(official|mv|music video|lyric|audio|ver\\.?|version|full|hd|4k|公式|歌詞|フル|オリジナル|short|cover|歌ってみた)[^】\\])）]*[】\\])）]",
        RegexOption.IGNORE_CASE,
    )
    private val INLINE_NOISE = Regex(
        "\\b(official( music)? video|official audio|lyric video|music video|M/V|MV|full ver\\.?|full version)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val FEAT_SUFFIX = Regex("\\s+(feat\\.?|ft\\.?)\\s.*$", RegexOption.IGNORE_CASE)
    private val EMPTY_BRACKETS = Regex("[\\[(【]\\s*[\\])】]")
    private val MULTI_SPACE = Regex("\\s+")
    private val TOPIC_SUFFIX = Regex(" - Topic$", RegexOption.IGNORE_CASE)
    private val CHANNEL_NOISE = Regex(
        "\\s*(VEVO|Official( Channel)?|公式チャンネル|公式|チャンネル)\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val QUOTED_TITLE = Regex("[「『“\"]([^」』”\"]{1,60})[」』”\"]")
    private val ANY_BRACKET_GROUP = Regex("[【\\[(（][^】\\])）]*[】\\])）]")
    private val SEPARATOR_SPLIT = Regex("\\s+[-–—/／|｜]\\s+")

    fun cleanTitle(raw: String?): String = raw.orEmpty()
        .replace(FULLWIDTH_BRACKETS, "[$1]")
        .replace(FULLWIDTH_PARENS, "($1)")
        .replace(BRACKET_NOISE, " ")
        .replace(INLINE_NOISE, " ")
        .replace(FEAT_SUFFIX, " ")
        .replace(EMPTY_BRACKETS, " ")
        .replace(MULTI_SPACE, " ")
        .trim()

    fun cleanChannel(raw: String?): String = raw.orEmpty()
        .replace(TOPIC_SUFFIX, "")
        .replace(CHANNEL_NOISE, "")
        .trim()

    fun candidates(title: String, artist: String, maxCandidates: Int = 6): List<Pair<String, String>> {
        val ch = cleanChannel(artist)
        val out = mutableListOf<Pair<String, String>>()

        val quotedMatch = QUOTED_TITLE.find(title)
        if (quotedMatch != null) {
            val quotedText = quotedMatch.groupValues[1].trim()
            val prefix = title.substring(0, quotedMatch.range.first)
                .replace(ANY_BRACKET_GROUP, "")
                .trim()
            out.add(quotedText to (prefix.ifEmpty { ch }))
            if (prefix.isNotEmpty()) {
                out.add(quotedText to ch)
            }
        }

        val cleaned = cleanTitle(title)
        val parts = cleaned.split(SEPARATOR_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            out.add(parts[1] to parts[0])
            out.add(parts[0] to parts[1])
        }
        out.add(cleaned to ch)
        out.add(cleaned to "")

        val seen = LinkedHashSet<String>()
        return out.filter { (t, a) ->
            t.isNotBlank() && seen.add("$t|$a")
        }.take(maxCandidates)
    }
}
