package com.amiami.liquidmusic.domain.model

import kotlinx.serialization.Serializable

/**
 * Complete application preferences model covering all `legacy-web/app.js` settings (`DEF` + `LS`)
 * as well as Android-native LiquidDroid, Media3, AudioFX, and GitHub Releases update settings.
 */
data class AppSettings(
    // Profile & Navigation
    val userName: String = "",
    val profileAvatarColorHex: String = DEFAULT_ACCENT_HEX,
    val navigationMode: NavigationMode = NavigationMode.SIDEBAR,
    val startupTab: String = "home",
    val collapsedSections: Map<String, Boolean> = emptyMap(),

    // Music Sources & API keys (keys are strictly local-only and excluded from backup exports)
    val defaultSearchSource: SearchSource = SearchSource.YOUTUBE,
    val youtubePreferredClient: YouTubeClientPreference = YouTubeClientPreference.AUTO,
    val youtubeAutoRotateClients: Boolean = true,
    val youtubeApiKey: String = "",
    val jamendoClientId: String = "",

    // Appearance (Web `ap`, `acc` + Phase 7 display options)
    val appearance: AppearanceMode = AppearanceMode.AUTO,
    val accentHex: String = DEFAULT_ACCENT_HEX,
    val artworkQuality: ArtworkQuality = ArtworkQuality.HIGH,
    val artworkCornerStyle: ArtworkCornerStyle = ArtworkCornerStyle.STANDARD,

    // Liquid Glass (Web `rf`, `refr`, `blur`, `lg` + LiquidDroid native options)
    val glassRefractionEnabled: Boolean = true,
    val refractionStrength: Float = 1.0f,
    val glassBlur: Float = 1.2f,
    val glassTint: Float = 0.5f,
    val adaptiveColor: Boolean = true,
    val hdrHighlights: Boolean = false,
    val reducedTransparency: Boolean = false,

    // Display & Accessibility (Web `fs`, `bold`, `rp`, `rm` + native haptics)
    val fontScale: Float = 1.0f,
    val boldText: Boolean = false,
    val reduceParallax: Boolean = false,
    val reduceMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val strongHaptics: Boolean = false,

    // Playback (Web `auto`, `resume` + native playback controls)
    val autoplay: Boolean = false,
    val rememberPlayback: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val crossfadeEnabled: Boolean = false,
    val crossfadeDurationSec: Float = 3.5f,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.Off,
    val seekIncrementSec: Int = 10,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val pauseOnBluetoothDisconnect: Boolean = true,

    // AudioFX: Equalizer, Auto-Headroom, BassBoost, LoudnessEnhancer & Virtualizer
    val autoHeadroomEnabled: Boolean = true,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.FLAT,
    val equalizerBandLevelsMb: List<Int> = emptyList(),
    val equalizerPreampMb: Int = 0,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,
    val loudnessEnhancerEnabled: Boolean = false,
    val loudnessTargetGainMb: Int = 0,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,
    val spatialReverbPreset: SpatialReverbPreset = SpatialReverbPreset.NONE,

    // Lyrics (Phase 7)
    val autoFetchLyrics: Boolean = true,
    val lyricsFontSizeSp: Int = 23,
    val lyricsAlignment: LyricsAlignment = LyricsAlignment.START,
    val keepScreenOnLyrics: Boolean = true,
    val lyricsAutoResumeSec: Float = 3.5f,
    val lyricsTimingPolicy: LyricsTimingPolicy = LyricsTimingPolicy.AUTO,

    // Library, Cache & Network (Phase 2 / Phase 7)
    val audioCacheMaxMb: Int = 512,
    val wifiOnlyStreaming: Boolean = false,
    val wifiOnlyDownload: Boolean = false,
    val cacheArtworkOffline: Boolean = true,
    val maxPlayHistoryCount: Int = 60,
    val maxSearchHistoryCount: Int = 8,

    // System Shortcuts & GitHub Releases auto-update (Phase 7)
    val dynamicShortcutsEnabled: Boolean = true,
    val autoUpdateCheckEnabled: Boolean = true,
    val updateCheckFrequency: UpdateCheckFrequency = UpdateCheckFrequency.DAILY,
    val skippedUpdateVersion: String = "",
    val lastUpdateCheckEpochMs: Long = 0L,
) {
    /** Matches Web `ST.blur > 2.5` clear vs tinted mode threshold. */
    val isGlassTinted: Boolean
        get() = glassBlur > 2.5f

    /** Normalized 0..1 diffusion value mapped from Web `glassBlur` (0..8) for LiquidDroid `GlassSettings`. */
    val liquidDroidDiffusion: Float
        get() = (glassBlur / 8.0f).coerceIn(0f, 1f)

    companion object {
        const val DEFAULT_ACCENT_HEX = "#fa2d48"

        val ACCENT_PALETTE_HEX: List<String> = listOf(
            "#fa2d48",
            "#ff375f",
            "#ff9f0a",
            "#0a84ff",
            "#bf5af2",
            "#30d158",
        )

        val PLAYBACK_SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val SEEK_INCREMENT_OPTIONS_SEC: List<Int> = listOf(5, 10, 15, 30)
        val CACHE_LIMIT_OPTIONS_MB: List<Int> = listOf(128, 256, 512, 1024, 2048)
        val PLAY_HISTORY_LIMIT_OPTIONS: List<Int> = listOf(30, 60, 120, 300)
        val SEARCH_HISTORY_LIMIT_OPTIONS: List<Int> = listOf(8, 15, 30)
        val LYRICS_FONT_SIZE_OPTIONS_SP: List<Int> = listOf(19, 23, 27, 31)
        val LYRICS_AUTO_RESUME_OPTIONS_SEC: List<Float> = listOf(2.0f, 3.5f, 5.0f, 8.0f)

        val HEX_COLOR_REGEX = Regex("^#[0-9a-fA-F]{6}$")
    }
}

/**
 * Compact track snapshot stored in playback resume state (mirrors `slim()` in `legacy-web/app.js`).
 */
@Serializable
data class ResumeTrackRef(
    val id: String,
    val isLocal: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String? = null,
    val streamUrl: String? = null,
    val source: String = AudioSource.URL.wireValue,
    val durationMs: Long = 0L,
    val collectionId: String? = null,
    val youtubeId: String? = null,
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title.ifBlank { "Untitled" },
        artist = artist,
        album = album,
        durationMs = durationMs,
        streamUrl = streamUrl,
        artworkUrl = artworkUrl,
        source = AudioSource.fromWireValue(source),
        youtubeId = youtubeId,
        collectionId = collectionId,
    )

    companion object {
        fun fromTrack(track: Track): ResumeTrackRef =
            if (track.isLocal) {
                ResumeTrackRef(id = track.id, isLocal = true)
            } else {
                ResumeTrackRef(
                    id = track.id,
                    isLocal = false,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl,
                    source = track.source.wireValue,
                    durationMs = track.durationMs,
                    collectionId = track.collectionId,
                    youtubeId = track.youtubeId,
                )
            }
    }
}

/**
 * Persisted playback queue and seek position for session resume (`LS.get('resume')`).
 */
@Serializable
data class ResumeState(
    val queue: List<ResumeTrackRef> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = RepeatMode.OFF.wireValue,
) {
    companion object {
        const val MAX_SAVED_QUEUE = 80
    }
}
