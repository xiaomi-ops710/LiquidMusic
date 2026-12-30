package com.amiami.liquidmusic.domain.model

/**
 * Sleep timer options matching `legacy-web/app.js` (`15/30/45/60`, `end`, `0`).
 */
sealed interface SleepTimerMode {
    data object Off : SleepTimerMode
    data class Minutes(val minutes: Int) : SleepTimerMode
    data object EndOfTrack : SleepTimerMode

    fun toWireValue(): String = when (this) {
        Off -> "off"
        is Minutes -> "min:$minutes"
        EndOfTrack -> "end"
    }

    companion object {
        fun fromWireValue(value: String?): SleepTimerMode = when {
            value == null || value == "off" || value == "0" -> Off
            value == "end" -> EndOfTrack
            value.startsWith("min:") -> {
                val mins = value.removePrefix("min:").toIntOrNull()?.coerceAtLeast(1)
                if (mins != null) Minutes(mins) else Off
            }
            else -> value.toIntOrNull()?.takeIf { it > 0 }?.let { Minutes(it) } ?: Off
        }
    }
}

enum class RepeatMode(val wireValue: Int) {
    OFF(0),
    ALL(1),
    ONE(2),
    ;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    companion object {
        fun fromWireValue(value: Int): RepeatMode =
            entries.firstOrNull { it.wireValue == value } ?: OFF
    }
}

enum class AppearanceMode(val wireValue: String) {
    AUTO("auto"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromWireValue(value: String?): AppearanceMode =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: AUTO
    }
}

enum class NavigationMode(val wireValue: String) {
    SIDEBAR("sidebar"),
    TABS("tabs"),
    ;

    companion object {
        fun fromWireValue(value: String?): NavigationMode =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: SIDEBAR
    }
}

enum class EqualizerPreset(
    val wireValue: String,
    val labelJa: String,
) {
    FLAT("flat", "フラット"),
    ROCK("rock", "ロック"),
    POP("pop", "ポップ"),
    JAZZ("jazz", "ジャズ"),
    CLASSICAL("classical", "クラシック"),
    BASS_BOOST("bass_boost", "低音ブースト"),
    VOCAL("vocal", "ボーカル強調"),
    EDM("edm", "EDM・ダンス"),
    HIP_HOP("hip_hop", "ヒップホップ"),
    ACOUSTIC("acoustic", "アコースティック"),
    TREBLE_BOOST("treble_boost", "高音強調"),
    NIGHT("night", "夜間リスニング"),
    CUSTOM("custom", "カスタム"),
    ;

    companion object {
        fun fromWireValue(value: String?): EqualizerPreset =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: FLAT
    }
}

enum class SpatialReverbPreset(
    val wireValue: String,
    val labelJa: String,
    val platformPreset: Short,
) {
    NONE("none", "なし", 0),
    SMALL_ROOM("small_room", "小部屋", 1),
    MEDIUM_ROOM("medium_room", "中部屋", 2),
    LARGE_ROOM("large_room", "大部屋", 3),
    MEDIUM_HALL("medium_hall", "中ホール", 4),
    LARGE_HALL("large_hall", "大ホール", 5),
    PLATE("plate", "プレート", 6),
    ;

    companion object {
        fun fromWireValue(value: String?): SpatialReverbPreset =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NONE
    }
}

enum class DownloadStatus(val wireValue: String) {
    PENDING("pending"),
    DOWNLOADING("downloading"),
    COMPLETED("completed"),
    FAILED("failed"),
    ;

    companion object {
        fun fromWireValue(value: String?): DownloadStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: PENDING
    }
}

enum class ArtworkQuality(
    val wireValue: String,
    val labelJa: String,
) {
    STANDARD("standard", "標準"),
    HIGH("high", "高画質"),
    ;

    companion object {
        fun fromWireValue(value: String?): ArtworkQuality =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: HIGH
    }
}

enum class ArtworkCornerStyle(
    val wireValue: String,
    val labelJa: String,
    val radiusScale: Float,
) {
    SHARP("sharp", "シャープ", 0.5f),
    STANDARD("standard", "標準", 1.0f),
    ROUNDED("rounded", "大きめ", 1.45f),
    ;

    companion object {
        fun fromWireValue(value: String?): ArtworkCornerStyle =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: STANDARD
    }
}

enum class AudioQuality(
    val wireValue: String,
    val labelJa: String,
) {
    STANDARD("standard", "標準"),
    HIGH("high", "高音質"),
    BEST("best", "最高音質"),
    ;

    companion object {
        fun fromWireValue(value: String?): AudioQuality =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: HIGH
    }
}

enum class LyricsAlignment(
    val wireValue: String,
    val labelJa: String,
) {
    START("start", "左揃え"),
    CENTER("center", "中央揃え"),
    ;

    companion object {
        fun fromWireValue(value: String?): LyricsAlignment =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: START
    }
}

enum class LyricsTimingPolicy(
    val wireValue: String,
    val labelJa: String,
) {
    AUTO("auto", "同期歌詞を優先"),
    MANUAL_OFFSET("manual_offset", "手動補正を優先"),
    PLAIN_ONLY("plain_only", "プレーン表示"),
    ;

    companion object {
        fun fromWireValue(value: String?): LyricsTimingPolicy =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: AUTO
    }
}

enum class YouTubeClientPreference(
    val wireValue: String,
    val labelJa: String,
) {
    AUTO("auto", "自動（最適化）"),
    ANDROID_VR("android_vr", "Android VR"),
    IOS("ios", "iOS"),
    TV_EMBEDDED("tv_embedded", "TV 埋め込み"),
    ANDROID_MUSIC("android_music", "Android Music"),
    NEWPIPE("newpipe", "NewPipe"),
    PIPED_INVIDIOUS("piped_invidious", "Piped / Invidious"),
    ;

    companion object {
        fun fromWireValue(value: String?): YouTubeClientPreference =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: AUTO
    }
}

enum class UpdateCheckFrequency(
    val wireValue: String,
    val labelJa: String,
    val intervalMs: Long,
) {
    ON_LAUNCH("on_launch", "起動時", 0L),
    DAILY("daily", "毎日", 24L * 60L * 60L * 1000L),
    WEEKLY("weekly", "毎週", 7L * 24L * 60L * 60L * 1000L),
    MANUAL("manual", "手動のみ", Long.MAX_VALUE),
    ;

    companion object {
        fun fromWireValue(value: String?): UpdateCheckFrequency =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: DAILY
    }
}
