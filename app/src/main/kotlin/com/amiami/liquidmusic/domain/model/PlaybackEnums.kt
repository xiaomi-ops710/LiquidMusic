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

enum class EqualizerPreset(val wireValue: String) {
    FLAT("flat"),
    ROCK("rock"),
    POP("pop"),
    JAZZ("jazz"),
    CLASSICAL("classical"),
    BASS_BOOST("bass_boost"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromWireValue(value: String?): EqualizerPreset =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: FLAT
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
