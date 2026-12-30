package com.amiami.liquidmusic.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.ArtworkCornerStyle
import com.amiami.liquidmusic.domain.model.ArtworkQuality
import com.amiami.liquidmusic.domain.model.AudioQuality
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.LyricsAlignment
import com.amiami.liquidmusic.domain.model.LyricsTimingPolicy
import com.amiami.liquidmusic.domain.model.NavigationMode
import com.amiami.liquidmusic.domain.model.ResumeState
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
import com.amiami.liquidmusic.domain.model.UpdateCheckFrequency
import com.amiami.liquidmusic.domain.model.YouTubeClientPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.liquidMusicPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "liquidmusic_settings",
)

@Serializable
data class YouTubeInstancesCache(
    val fetchedAtMs: Long,
    val piped: List<String>,
    val invidious: List<String>,
)

/**
 * Jetpack DataStore persistence for application settings, Liquid Glass parameters,
 * EQ/Loudness state, playback resume queue, API keys, and YouTube public server cache.
 */
class SettingsDataStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = DEFAULT_JSON,
) {
    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val settingsFlow: Flow<AppSettings> = safeData.map { prefs -> prefs.toAppSettings() }

    val resumeStateFlow: Flow<ResumeState?> = safeData.map { prefs ->
        val raw = prefs[Keys.RESUME_STATE_JSON] ?: return@map null
        runCatching { json.decodeFromString<ResumeState>(raw) }.getOrNull()
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun getResumeState(): ResumeState? = resumeStateFlow.first()

    suspend fun getYouTubeInstancesCache(): YouTubeInstancesCache? {
        val raw = safeData.first()[Keys.YT_INSTANCES_JSON] ?: return null
        return runCatching { json.decodeFromString<YouTubeInstancesCache>(raw) }.getOrNull()
    }

    suspend fun saveYouTubeInstancesCache(cache: YouTubeInstancesCache) {
        dataStore.edit { prefs ->
            prefs[Keys.YT_INSTANCES_JSON] = json.encodeToString(YouTubeInstancesCache.serializer(), cache)
        }
    }

    suspend fun updateUserName(name: String) {
        dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = name.trim().take(30)
        }
    }

    suspend fun updateProfileAvatarColorHex(hex: String) {
        if (!AppSettings.HEX_COLOR_REGEX.matches(hex)) return
        dataStore.edit { prefs ->
            prefs[Keys.PROFILE_AVATAR_COLOR_HEX] = hex.lowercase()
        }
    }

    suspend fun updateNavigationMode(mode: NavigationMode) {
        dataStore.edit { prefs ->
            prefs[Keys.NAVIGATION_MODE] = mode.wireValue
        }
    }

    suspend fun updateStartupTab(routeKey: String) {
        val valid = routeKey.lowercase().takeIf { it in VALID_STARTUP_TABS } ?: "home"
        dataStore.edit { prefs ->
            prefs[Keys.STARTUP_TAB] = valid
        }
    }

    suspend fun setSectionCollapsed(sectionId: String, collapsed: Boolean) {
        dataStore.edit { prefs ->
            val current = decodeCollapsedMap(prefs[Keys.COLLAPSED_SECTIONS_JSON]).toMutableMap()
            current[sectionId] = collapsed
            prefs[Keys.COLLAPSED_SECTIONS_JSON] = json.encodeToString(current)
        }
    }

    suspend fun updateDefaultSearchSource(source: SearchSource) {
        dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SEARCH_SOURCE] = source.wireValue
        }
    }

    suspend fun updateYouTubeExtraction(
        preferredClient: YouTubeClientPreference? = null,
        autoRotateClients: Boolean? = null,
    ) {
        dataStore.edit { prefs ->
            preferredClient?.let { prefs[Keys.YT_PREFERRED_CLIENT] = it.wireValue }
            autoRotateClients?.let { prefs[Keys.YT_AUTO_ROTATE_CLIENTS] = it }
        }
    }

    suspend fun updateYouTubeApiKey(apiKey: String) {
        dataStore.edit { prefs ->
            prefs[Keys.YOUTUBE_API_KEY] = apiKey.trim()
        }
    }

    suspend fun updateJamendoClientId(clientId: String) {
        dataStore.edit { prefs ->
            prefs[Keys.JAMENDO_CLIENT_ID] = clientId.trim()
        }
    }

    suspend fun updateAppearance(mode: AppearanceMode) {
        dataStore.edit { prefs ->
            prefs[Keys.APPEARANCE] = mode.wireValue
        }
    }

    suspend fun updateAccentHex(hex: String) {
        if (!AppSettings.HEX_COLOR_REGEX.matches(hex)) return
        dataStore.edit { prefs ->
            prefs[Keys.ACCENT_HEX] = hex.lowercase()
        }
    }

    suspend fun updateArtworkDisplay(
        artworkQuality: ArtworkQuality? = null,
        artworkCornerStyle: ArtworkCornerStyle? = null,
    ) {
        dataStore.edit { prefs ->
            artworkQuality?.let { prefs[Keys.ARTWORK_QUALITY] = it.wireValue }
            artworkCornerStyle?.let { prefs[Keys.ARTWORK_CORNER_STYLE] = it.wireValue }
        }
    }

    suspend fun updateLiquidGlass(
        refractionEnabled: Boolean? = null,
        refractionStrength: Float? = null,
        glassBlur: Float? = null,
        glassTint: Float? = null,
        adaptiveColor: Boolean? = null,
        hdrHighlights: Boolean? = null,
        reducedTransparency: Boolean? = null,
    ) {
        dataStore.edit { prefs ->
            refractionEnabled?.let { prefs[Keys.GLASS_REFRACTION_ENABLED] = it }
            refractionStrength?.let { prefs[Keys.REFRACTION_STRENGTH] = it.coerceIn(0f, 2f) }
            glassBlur?.let { prefs[Keys.GLASS_BLUR] = it.coerceIn(0f, 8f) }
            glassTint?.let { prefs[Keys.GLASS_TINT] = it.coerceIn(0f, 1f) }
            adaptiveColor?.let { prefs[Keys.ADAPTIVE_COLOR] = it }
            hdrHighlights?.let { prefs[Keys.HDR_HIGHLIGHTS] = it }
            reducedTransparency?.let { prefs[Keys.REDUCED_TRANSPARENCY] = it }
        }
    }

    suspend fun updateDisplayAndAccessibility(
        fontScale: Float? = null,
        boldText: Boolean? = null,
        reduceParallax: Boolean? = null,
        reduceMotion: Boolean? = null,
        hapticsEnabled: Boolean? = null,
        strongHaptics: Boolean? = null,
    ) {
        dataStore.edit { prefs ->
            fontScale?.let { prefs[Keys.FONT_SCALE] = it.coerceIn(0.85f, 1.30f) }
            boldText?.let { prefs[Keys.BOLD_TEXT] = it }
            reduceParallax?.let { prefs[Keys.REDUCE_PARALLAX] = it }
            reduceMotion?.let { prefs[Keys.REDUCE_MOTION] = it }
            hapticsEnabled?.let { prefs[Keys.HAPTICS_ENABLED] = it }
            strongHaptics?.let { prefs[Keys.STRONG_HAPTICS] = it }
        }
    }

    suspend fun updatePlayback(
        autoplay: Boolean? = null,
        rememberPlayback: Boolean? = null,
        playbackSpeed: Float? = null,
        crossfadeEnabled: Boolean? = null,
        crossfadeDurationSec: Float? = null,
        sleepTimerMode: SleepTimerMode? = null,
        seekIncrementSec: Int? = null,
        audioQuality: AudioQuality? = null,
        pauseOnBluetoothDisconnect: Boolean? = null,
    ) {
        dataStore.edit { prefs ->
            autoplay?.let { prefs[Keys.AUTOPLAY] = it }
            rememberPlayback?.let { prefs[Keys.REMEMBER_PLAYBACK] = it }
            playbackSpeed?.let { prefs[Keys.PLAYBACK_SPEED] = it.coerceIn(0.5f, 2.5f) }
            crossfadeEnabled?.let { prefs[Keys.CROSSFADE_ENABLED] = it }
            crossfadeDurationSec?.let { prefs[Keys.CROSSFADE_DURATION_SEC] = it.coerceIn(1f, 12f) }
            sleepTimerMode?.let { prefs[Keys.SLEEP_TIMER_MODE] = it.toWireValue() }
            seekIncrementSec?.let { prefs[Keys.SEEK_INCREMENT_SEC] = it.coerceIn(5, 60) }
            audioQuality?.let { prefs[Keys.AUDIO_QUALITY] = it.wireValue }
            pauseOnBluetoothDisconnect?.let { prefs[Keys.PAUSE_ON_BT_DISCONNECT] = it }
        }
    }

    suspend fun updateAutoHeadroomEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_HEADROOM_ENABLED] = enabled
        }
    }

    suspend fun updateEqualizer(
        enabled: Boolean? = null,
        preset: EqualizerPreset? = null,
        bandLevelsMb: List<Int>? = null,
        preampMb: Int? = null,
    ) {
        dataStore.edit { prefs ->
            enabled?.let { prefs[Keys.EQ_ENABLED] = it }
            preset?.let { prefs[Keys.EQ_PRESET] = it.wireValue }
            bandLevelsMb?.let { levels ->
                prefs[Keys.EQ_BAND_LEVELS] = levels.joinToString(",")
            }
            preampMb?.let { prefs[Keys.EQ_PREAMP_MB] = it.coerceIn(-1200, 1200) }
        }
    }

    suspend fun updateBassBoost(
        enabled: Boolean? = null,
        strength: Int? = null,
    ) {
        dataStore.edit { prefs ->
            enabled?.let { prefs[Keys.BASS_BOOST_ENABLED] = it }
            strength?.let { prefs[Keys.BASS_BOOST_STRENGTH] = it.coerceIn(0, 1000) }
        }
    }

    suspend fun updateLoudnessEnhancer(
        enabled: Boolean? = null,
        targetGainMb: Int? = null,
    ) {
        dataStore.edit { prefs ->
            enabled?.let { prefs[Keys.LOUDNESS_ENABLED] = it }
            targetGainMb?.let { prefs[Keys.LOUDNESS_TARGET_GAIN_MB] = it.coerceIn(0, MAX_SAFE_LOUDNESS_GAIN_MB) }
        }
    }

    suspend fun updateVirtualizer(
        enabled: Boolean? = null,
        strength: Int? = null,
    ) {
        dataStore.edit { prefs ->
            enabled?.let { prefs[Keys.VIRTUALIZER_ENABLED] = it }
            strength?.let { prefs[Keys.VIRTUALIZER_STRENGTH] = it.coerceIn(0, 1000) }
        }
    }

    suspend fun updateSpatialReverb(preset: SpatialReverbPreset) {
        dataStore.edit { prefs ->
            prefs[Keys.SPATIAL_REVERB_PRESET] = preset.wireValue
        }
    }

    suspend fun updateLyrics(
        autoFetchLyrics: Boolean? = null,
        lyricsFontSizeSp: Int? = null,
        lyricsAlignment: LyricsAlignment? = null,
        keepScreenOnLyrics: Boolean? = null,
        lyricsAutoResumeSec: Float? = null,
        lyricsTimingPolicy: LyricsTimingPolicy? = null,
    ) {
        dataStore.edit { prefs ->
            autoFetchLyrics?.let { prefs[Keys.AUTO_FETCH_LYRICS] = it }
            lyricsFontSizeSp?.let { prefs[Keys.LYRICS_FONT_SIZE_SP] = it.coerceIn(16, 36) }
            lyricsAlignment?.let { prefs[Keys.LYRICS_ALIGNMENT] = it.wireValue }
            keepScreenOnLyrics?.let { prefs[Keys.KEEP_SCREEN_ON_LYRICS] = it }
            lyricsAutoResumeSec?.let { prefs[Keys.LYRICS_AUTO_RESUME_SEC] = it.coerceIn(1.5f, 10f) }
            lyricsTimingPolicy?.let { prefs[Keys.LYRICS_TIMING_POLICY] = it.wireValue }
        }
    }

    suspend fun updateLibraryAndNetwork(
        wifiOnlyStreaming: Boolean? = null,
        wifiOnlyDownload: Boolean? = null,
        cacheArtworkOffline: Boolean? = null,
        maxPlayHistoryCount: Int? = null,
        maxSearchHistoryCount: Int? = null,
    ) {
        dataStore.edit { prefs ->
            wifiOnlyStreaming?.let { prefs[Keys.WIFI_ONLY_STREAMING] = it }
            wifiOnlyDownload?.let { prefs[Keys.WIFI_ONLY_DOWNLOAD] = it }
            cacheArtworkOffline?.let { prefs[Keys.CACHE_ARTWORK_OFFLINE] = it }
            maxPlayHistoryCount?.let { prefs[Keys.MAX_PLAY_HISTORY_COUNT] = it.coerceIn(10, 500) }
            maxSearchHistoryCount?.let { prefs[Keys.MAX_SEARCH_HISTORY_COUNT] = it.coerceIn(4, 50) }
        }
    }

    suspend fun updateDynamicShortcutsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.DYNAMIC_SHORTCUTS_ENABLED] = enabled
        }
    }

    suspend fun updateCacheAndUpdates(
        audioCacheMaxMb: Int? = null,
        autoUpdateCheckEnabled: Boolean? = null,
        updateCheckFrequency: UpdateCheckFrequency? = null,
        skippedUpdateVersion: String? = null,
        lastUpdateCheckEpochMs: Long? = null,
    ) {
        dataStore.edit { prefs ->
            audioCacheMaxMb?.let { prefs[Keys.AUDIO_CACHE_MAX_MB] = it.coerceIn(64, 4096) }
            autoUpdateCheckEnabled?.let { prefs[Keys.AUTO_UPDATE_CHECK] = it }
            updateCheckFrequency?.let { prefs[Keys.UPDATE_CHECK_FREQUENCY] = it.wireValue }
            skippedUpdateVersion?.let { prefs[Keys.SKIPPED_UPDATE_VERSION] = it }
            lastUpdateCheckEpochMs?.let { prefs[Keys.LAST_UPDATE_CHECK_MS] = it }
        }
    }

    suspend fun resetAllSettings(preserveApiKeys: Boolean = true) {
        dataStore.edit { prefs ->
            val savedYtKey = if (preserveApiKeys) prefs[Keys.YOUTUBE_API_KEY] else null
            val savedJamendoKey = if (preserveApiKeys) prefs[Keys.JAMENDO_CLIENT_ID] else null
            val savedResume = prefs[Keys.RESUME_STATE_JSON]
            val savedInstances = prefs[Keys.YT_INSTANCES_JSON]
            prefs.clear()
            if (!savedYtKey.isNullOrBlank()) prefs[Keys.YOUTUBE_API_KEY] = savedYtKey
            if (!savedJamendoKey.isNullOrBlank()) prefs[Keys.JAMENDO_CLIENT_ID] = savedJamendoKey
            if (!savedResume.isNullOrBlank()) prefs[Keys.RESUME_STATE_JSON] = savedResume
            if (!savedInstances.isNullOrBlank()) prefs[Keys.YT_INSTANCES_JSON] = savedInstances
        }
    }

    suspend fun saveResumeState(state: ResumeState) {
        val trimmedQueue = state.queue.take(ResumeState.MAX_SAVED_QUEUE)
        val trimmedIndex = if (trimmedQueue.isEmpty()) -1 else state.currentIndex.coerceIn(0, trimmedQueue.lastIndex)
        val sanitized = state.copy(
            queue = trimmedQueue,
            currentIndex = trimmedIndex,
            positionMs = state.positionMs.coerceAtLeast(0L),
        )
        dataStore.edit { prefs ->
            prefs[Keys.RESUME_STATE_JSON] = json.encodeToString(ResumeState.serializer(), sanitized)
        }
    }

    suspend fun clearResumeState() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.RESUME_STATE_JSON)
        }
    }

    /**
     * Applies imported backup settings atomically without ever overwriting local API keys.
     */
    suspend fun applyBackupSettings(
        userName: String?,
        appearance: AppearanceMode?,
        accentHex: String?,
        refractionStrength: Float?,
        glassBlur: Float?,
        glassTint: Float?,
        boldText: Boolean?,
        reduceParallax: Boolean?,
        reduceMotion: Boolean?,
        fontScale: Float?,
        autoplay: Boolean?,
        rememberPlayback: Boolean?,
        glassRefractionEnabled: Boolean? = null,
        reducedTransparency: Boolean? = null,
        adaptiveColor: Boolean? = null,
        hdrHighlights: Boolean? = null,
        hapticsEnabled: Boolean? = null,
        strongHaptics: Boolean? = null,
        playbackSpeed: Float? = null,
        crossfadeEnabled: Boolean? = null,
        equalizerEnabled: Boolean? = null,
        equalizerPreset: EqualizerPreset? = null,
        equalizerBandLevelsMb: List<Int>? = null,
        bassBoostEnabled: Boolean? = null,
        bassBoostStrength: Int? = null,
        loudnessEnhancerEnabled: Boolean? = null,
        loudnessTargetGainMb: Int? = null,
        virtualizerEnabled: Boolean? = null,
        virtualizerStrength: Int? = null,
        autoHeadroomEnabled: Boolean? = null,
        profileAvatarColorHex: String? = null,
        navigationMode: NavigationMode? = null,
        startupTab: String? = null,
        artworkQuality: ArtworkQuality? = null,
        artworkCornerStyle: ArtworkCornerStyle? = null,
        crossfadeDurationSec: Float? = null,
        seekIncrementSec: Int? = null,
        audioQuality: AudioQuality? = null,
        pauseOnBluetoothDisconnect: Boolean? = null,
        autoFetchLyrics: Boolean? = null,
        lyricsFontSizeSp: Int? = null,
        lyricsAlignment: LyricsAlignment? = null,
        keepScreenOnLyrics: Boolean? = null,
        lyricsAutoResumeSec: Float? = null,
        lyricsTimingPolicy: LyricsTimingPolicy? = null,
        audioCacheMaxMb: Int? = null,
        wifiOnlyStreaming: Boolean? = null,
        wifiOnlyDownload: Boolean? = null,
        cacheArtworkOffline: Boolean? = null,
        maxPlayHistoryCount: Int? = null,
        maxSearchHistoryCount: Int? = null,
        defaultSearchSource: SearchSource? = null,
        youtubePreferredClient: YouTubeClientPreference? = null,
        youtubeAutoRotateClients: Boolean? = null,
        dynamicShortcutsEnabled: Boolean? = null,
        autoUpdateCheckEnabled: Boolean? = null,
        updateCheckFrequency: UpdateCheckFrequency? = null,
    ) {
        dataStore.edit { prefs ->
            userName?.let { prefs[Keys.USER_NAME] = it.take(30) }
            profileAvatarColorHex?.takeIf { AppSettings.HEX_COLOR_REGEX.matches(it) }?.let {
                prefs[Keys.PROFILE_AVATAR_COLOR_HEX] = it.lowercase()
            }
            navigationMode?.let { prefs[Keys.NAVIGATION_MODE] = it.wireValue }
            startupTab?.lowercase()?.takeIf { it in VALID_STARTUP_TABS }?.let {
                prefs[Keys.STARTUP_TAB] = it
            }
            appearance?.let { prefs[Keys.APPEARANCE] = it.wireValue }
            accentHex?.takeIf { AppSettings.HEX_COLOR_REGEX.matches(it) }?.let {
                prefs[Keys.ACCENT_HEX] = it.lowercase()
            }
            artworkQuality?.let { prefs[Keys.ARTWORK_QUALITY] = it.wireValue }
            artworkCornerStyle?.let { prefs[Keys.ARTWORK_CORNER_STYLE] = it.wireValue }
            refractionStrength?.let { prefs[Keys.REFRACTION_STRENGTH] = it.coerceIn(0f, 2f) }
            glassBlur?.let { prefs[Keys.GLASS_BLUR] = it.coerceIn(0f, 8f) }
            glassTint?.let { prefs[Keys.GLASS_TINT] = it.coerceIn(0f, 1f) }
            boldText?.let { prefs[Keys.BOLD_TEXT] = it }
            reduceParallax?.let { prefs[Keys.REDUCE_PARALLAX] = it }
            reduceMotion?.let { prefs[Keys.REDUCE_MOTION] = it }
            fontScale?.let { prefs[Keys.FONT_SCALE] = it.coerceIn(0.85f, 1.30f) }
            autoplay?.let { prefs[Keys.AUTOPLAY] = it }
            rememberPlayback?.let { prefs[Keys.REMEMBER_PLAYBACK] = it }
            glassRefractionEnabled?.let { prefs[Keys.GLASS_REFRACTION_ENABLED] = it }
            reducedTransparency?.let { prefs[Keys.REDUCED_TRANSPARENCY] = it }
            adaptiveColor?.let { prefs[Keys.ADAPTIVE_COLOR] = it }
            hdrHighlights?.let { prefs[Keys.HDR_HIGHLIGHTS] = it }
            hapticsEnabled?.let { prefs[Keys.HAPTICS_ENABLED] = it }
            strongHaptics?.let { prefs[Keys.STRONG_HAPTICS] = it }
            playbackSpeed?.let { prefs[Keys.PLAYBACK_SPEED] = it.coerceIn(0.5f, 2.5f) }
            crossfadeEnabled?.let { prefs[Keys.CROSSFADE_ENABLED] = it }
            crossfadeDurationSec?.let { prefs[Keys.CROSSFADE_DURATION_SEC] = it.coerceIn(1f, 12f) }
            seekIncrementSec?.let { prefs[Keys.SEEK_INCREMENT_SEC] = it.coerceIn(5, 60) }
            audioQuality?.let { prefs[Keys.AUDIO_QUALITY] = it.wireValue }
            pauseOnBluetoothDisconnect?.let { prefs[Keys.PAUSE_ON_BT_DISCONNECT] = it }
            autoHeadroomEnabled?.let { prefs[Keys.AUTO_HEADROOM_ENABLED] = it }
            equalizerEnabled?.let { prefs[Keys.EQ_ENABLED] = it }
            equalizerPreset?.let { prefs[Keys.EQ_PRESET] = it.wireValue }
            equalizerBandLevelsMb?.let { prefs[Keys.EQ_BAND_LEVELS] = it.joinToString(",") }
            bassBoostEnabled?.let { prefs[Keys.BASS_BOOST_ENABLED] = it }
            bassBoostStrength?.let { prefs[Keys.BASS_BOOST_STRENGTH] = it.coerceIn(0, 1000) }
            loudnessEnhancerEnabled?.let { prefs[Keys.LOUDNESS_ENABLED] = it }
            loudnessTargetGainMb?.let { prefs[Keys.LOUDNESS_TARGET_GAIN_MB] = it.coerceIn(0, MAX_SAFE_LOUDNESS_GAIN_MB) }
            virtualizerEnabled?.let { prefs[Keys.VIRTUALIZER_ENABLED] = it }
            virtualizerStrength?.let { prefs[Keys.VIRTUALIZER_STRENGTH] = it.coerceIn(0, 1000) }
            autoFetchLyrics?.let { prefs[Keys.AUTO_FETCH_LYRICS] = it }
            lyricsFontSizeSp?.let { prefs[Keys.LYRICS_FONT_SIZE_SP] = it.coerceIn(16, 36) }
            lyricsAlignment?.let { prefs[Keys.LYRICS_ALIGNMENT] = it.wireValue }
            keepScreenOnLyrics?.let { prefs[Keys.KEEP_SCREEN_ON_LYRICS] = it }
            lyricsAutoResumeSec?.let { prefs[Keys.LYRICS_AUTO_RESUME_SEC] = it.coerceIn(1.5f, 10f) }
            lyricsTimingPolicy?.let { prefs[Keys.LYRICS_TIMING_POLICY] = it.wireValue }
            audioCacheMaxMb?.let { prefs[Keys.AUDIO_CACHE_MAX_MB] = it.coerceIn(64, 4096) }
            wifiOnlyStreaming?.let { prefs[Keys.WIFI_ONLY_STREAMING] = it }
            wifiOnlyDownload?.let { prefs[Keys.WIFI_ONLY_DOWNLOAD] = it }
            cacheArtworkOffline?.let { prefs[Keys.CACHE_ARTWORK_OFFLINE] = it }
            maxPlayHistoryCount?.let { prefs[Keys.MAX_PLAY_HISTORY_COUNT] = it.coerceIn(10, 500) }
            maxSearchHistoryCount?.let { prefs[Keys.MAX_SEARCH_HISTORY_COUNT] = it.coerceIn(4, 50) }
            defaultSearchSource?.let { prefs[Keys.DEFAULT_SEARCH_SOURCE] = it.wireValue }
            youtubePreferredClient?.let { prefs[Keys.YT_PREFERRED_CLIENT] = it.wireValue }
            youtubeAutoRotateClients?.let { prefs[Keys.YT_AUTO_ROTATE_CLIENTS] = it }
            dynamicShortcutsEnabled?.let { prefs[Keys.DYNAMIC_SHORTCUTS_ENABLED] = it }
            autoUpdateCheckEnabled?.let { prefs[Keys.AUTO_UPDATE_CHECK] = it }
            updateCheckFrequency?.let { prefs[Keys.UPDATE_CHECK_FREQUENCY] = it.wireValue }
        }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        userName = this[Keys.USER_NAME].orEmpty(),
        profileAvatarColorHex = this[Keys.PROFILE_AVATAR_COLOR_HEX] ?: AppSettings.DEFAULT_ACCENT_HEX,
        navigationMode = NavigationMode.fromWireValue(this[Keys.NAVIGATION_MODE]),
        startupTab = this[Keys.STARTUP_TAB]?.takeIf { it in VALID_STARTUP_TABS } ?: "home",
        collapsedSections = decodeCollapsedMap(this[Keys.COLLAPSED_SECTIONS_JSON]),
        defaultSearchSource = SearchSource.fromWireValue(this[Keys.DEFAULT_SEARCH_SOURCE]),
        youtubePreferredClient = YouTubeClientPreference.fromWireValue(this[Keys.YT_PREFERRED_CLIENT]),
        youtubeAutoRotateClients = this[Keys.YT_AUTO_ROTATE_CLIENTS] ?: true,
        youtubeApiKey = this[Keys.YOUTUBE_API_KEY].orEmpty(),
        jamendoClientId = this[Keys.JAMENDO_CLIENT_ID].orEmpty(),
        appearance = AppearanceMode.fromWireValue(this[Keys.APPEARANCE]),
        accentHex = this[Keys.ACCENT_HEX] ?: AppSettings.DEFAULT_ACCENT_HEX,
        artworkQuality = ArtworkQuality.fromWireValue(this[Keys.ARTWORK_QUALITY]),
        artworkCornerStyle = ArtworkCornerStyle.fromWireValue(this[Keys.ARTWORK_CORNER_STYLE]),
        glassRefractionEnabled = this[Keys.GLASS_REFRACTION_ENABLED] ?: true,
        refractionStrength = this[Keys.REFRACTION_STRENGTH] ?: 1.0f,
        glassBlur = this[Keys.GLASS_BLUR] ?: 1.2f,
        glassTint = this[Keys.GLASS_TINT] ?: 0.5f,
        adaptiveColor = this[Keys.ADAPTIVE_COLOR] ?: true,
        hdrHighlights = this[Keys.HDR_HIGHLIGHTS] ?: false,
        reducedTransparency = this[Keys.REDUCED_TRANSPARENCY] ?: false,
        fontScale = this[Keys.FONT_SCALE] ?: 1.0f,
        boldText = this[Keys.BOLD_TEXT] ?: false,
        reduceParallax = this[Keys.REDUCE_PARALLAX] ?: false,
        reduceMotion = this[Keys.REDUCE_MOTION] ?: false,
        hapticsEnabled = this[Keys.HAPTICS_ENABLED] ?: true,
        strongHaptics = this[Keys.STRONG_HAPTICS] ?: false,
        autoplay = this[Keys.AUTOPLAY] ?: false,
        rememberPlayback = this[Keys.REMEMBER_PLAYBACK] ?: true,
        playbackSpeed = this[Keys.PLAYBACK_SPEED] ?: 1.0f,
        crossfadeEnabled = this[Keys.CROSSFADE_ENABLED] ?: false,
        crossfadeDurationSec = this[Keys.CROSSFADE_DURATION_SEC] ?: 3.5f,
        sleepTimerMode = SleepTimerMode.fromWireValue(this[Keys.SLEEP_TIMER_MODE]),
        seekIncrementSec = (this[Keys.SEEK_INCREMENT_SEC] ?: 10).coerceIn(5, 60),
        audioQuality = AudioQuality.fromWireValue(this[Keys.AUDIO_QUALITY]),
        pauseOnBluetoothDisconnect = this[Keys.PAUSE_ON_BT_DISCONNECT] ?: true,
        autoHeadroomEnabled = this[Keys.AUTO_HEADROOM_ENABLED] ?: true,
        equalizerEnabled = this[Keys.EQ_ENABLED] ?: false,
        equalizerPreset = EqualizerPreset.fromWireValue(this[Keys.EQ_PRESET]),
        equalizerBandLevelsMb = this[Keys.EQ_BAND_LEVELS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: emptyList(),
        equalizerPreampMb = (this[Keys.EQ_PREAMP_MB] ?: 0).coerceIn(-1200, 1200),
        bassBoostEnabled = this[Keys.BASS_BOOST_ENABLED] ?: false,
        bassBoostStrength = (this[Keys.BASS_BOOST_STRENGTH] ?: 0).coerceIn(0, 1000),
        loudnessEnhancerEnabled = this[Keys.LOUDNESS_ENABLED] ?: false,
        loudnessTargetGainMb = (this[Keys.LOUDNESS_TARGET_GAIN_MB] ?: 0).coerceIn(0, MAX_SAFE_LOUDNESS_GAIN_MB),
        virtualizerEnabled = this[Keys.VIRTUALIZER_ENABLED] ?: false,
        virtualizerStrength = (this[Keys.VIRTUALIZER_STRENGTH] ?: 0).coerceIn(0, 1000),
        spatialReverbPreset = SpatialReverbPreset.fromWireValue(this[Keys.SPATIAL_REVERB_PRESET]),
        autoFetchLyrics = this[Keys.AUTO_FETCH_LYRICS] ?: true,
        lyricsFontSizeSp = (this[Keys.LYRICS_FONT_SIZE_SP] ?: 23).coerceIn(16, 36),
        lyricsAlignment = LyricsAlignment.fromWireValue(this[Keys.LYRICS_ALIGNMENT]),
        keepScreenOnLyrics = this[Keys.KEEP_SCREEN_ON_LYRICS] ?: true,
        lyricsAutoResumeSec = (this[Keys.LYRICS_AUTO_RESUME_SEC] ?: 3.5f).coerceIn(1.5f, 10f),
        lyricsTimingPolicy = LyricsTimingPolicy.fromWireValue(this[Keys.LYRICS_TIMING_POLICY]),
        audioCacheMaxMb = (this[Keys.AUDIO_CACHE_MAX_MB] ?: 512).coerceIn(64, 4096),
        wifiOnlyStreaming = this[Keys.WIFI_ONLY_STREAMING] ?: false,
        wifiOnlyDownload = this[Keys.WIFI_ONLY_DOWNLOAD] ?: false,
        cacheArtworkOffline = this[Keys.CACHE_ARTWORK_OFFLINE] ?: true,
        maxPlayHistoryCount = (this[Keys.MAX_PLAY_HISTORY_COUNT] ?: 60).coerceIn(10, 500),
        maxSearchHistoryCount = (this[Keys.MAX_SEARCH_HISTORY_COUNT] ?: 8).coerceIn(4, 50),
        dynamicShortcutsEnabled = this[Keys.DYNAMIC_SHORTCUTS_ENABLED] ?: true,
        autoUpdateCheckEnabled = this[Keys.AUTO_UPDATE_CHECK] ?: true,
        updateCheckFrequency = UpdateCheckFrequency.fromWireValue(this[Keys.UPDATE_CHECK_FREQUENCY]),
        skippedUpdateVersion = this[Keys.SKIPPED_UPDATE_VERSION].orEmpty(),
        lastUpdateCheckEpochMs = this[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
    )

    private fun decodeCollapsedMap(raw: String?): Map<String, Boolean> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Boolean>>(raw) }.getOrDefault(emptyMap())
    }

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val PROFILE_AVATAR_COLOR_HEX = stringPreferencesKey("profile_avatar_color_hex")
        val NAVIGATION_MODE = stringPreferencesKey("navigation_mode")
        val STARTUP_TAB = stringPreferencesKey("startup_tab")
        val COLLAPSED_SECTIONS_JSON = stringPreferencesKey("collapsed_sections_json")

        val DEFAULT_SEARCH_SOURCE = stringPreferencesKey("default_search_source")
        val YT_PREFERRED_CLIENT = stringPreferencesKey("yt_preferred_client")
        val YT_AUTO_ROTATE_CLIENTS = booleanPreferencesKey("yt_auto_rotate_clients")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val JAMENDO_CLIENT_ID = stringPreferencesKey("jamendo_client_id")

        val APPEARANCE = stringPreferencesKey("appearance")
        val ACCENT_HEX = stringPreferencesKey("accent_hex")
        val ARTWORK_QUALITY = stringPreferencesKey("artwork_quality")
        val ARTWORK_CORNER_STYLE = stringPreferencesKey("artwork_corner_style")

        val GLASS_REFRACTION_ENABLED = booleanPreferencesKey("glass_refraction_enabled")
        val REFRACTION_STRENGTH = floatPreferencesKey("refraction_strength")
        val GLASS_BLUR = floatPreferencesKey("glass_blur")
        val GLASS_TINT = floatPreferencesKey("glass_tint")
        val ADAPTIVE_COLOR = booleanPreferencesKey("adaptive_color")
        val HDR_HIGHLIGHTS = booleanPreferencesKey("hdr_highlights")
        val REDUCED_TRANSPARENCY = booleanPreferencesKey("reduced_transparency")

        val FONT_SCALE = floatPreferencesKey("font_scale")
        val BOLD_TEXT = booleanPreferencesKey("bold_text")
        val REDUCE_PARALLAX = booleanPreferencesKey("reduce_parallax")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val STRONG_HAPTICS = booleanPreferencesKey("strong_haptics")

        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val REMEMBER_PLAYBACK = booleanPreferencesKey("remember_playback")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
        val CROSSFADE_DURATION_SEC = floatPreferencesKey("crossfade_duration_sec")
        val SLEEP_TIMER_MODE = stringPreferencesKey("sleep_timer_mode")
        val SEEK_INCREMENT_SEC = intPreferencesKey("seek_increment_sec")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val PAUSE_ON_BT_DISCONNECT = booleanPreferencesKey("pause_on_bt_disconnect")

        val AUTO_HEADROOM_ENABLED = booleanPreferencesKey("auto_headroom_enabled")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels")
        val EQ_PREAMP_MB = intPreferencesKey("eq_preamp_mb")
        val BASS_BOOST_ENABLED = booleanPreferencesKey("bass_boost_enabled")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val LOUDNESS_ENABLED = booleanPreferencesKey("loudness_enabled")
        val LOUDNESS_TARGET_GAIN_MB = intPreferencesKey("loudness_target_gain_mb")
        val VIRTUALIZER_ENABLED = booleanPreferencesKey("virtualizer_enabled")
        val VIRTUALIZER_STRENGTH = intPreferencesKey("virtualizer_strength")
        val SPATIAL_REVERB_PRESET = stringPreferencesKey("spatial_reverb_preset")

        val AUTO_FETCH_LYRICS = booleanPreferencesKey("auto_fetch_lyrics")
        val LYRICS_FONT_SIZE_SP = intPreferencesKey("lyrics_font_size_sp")
        val LYRICS_ALIGNMENT = stringPreferencesKey("lyrics_alignment")
        val KEEP_SCREEN_ON_LYRICS = booleanPreferencesKey("keep_screen_on_lyrics")
        val LYRICS_AUTO_RESUME_SEC = floatPreferencesKey("lyrics_auto_resume_sec")
        val LYRICS_TIMING_POLICY = stringPreferencesKey("lyrics_timing_policy")

        val AUDIO_CACHE_MAX_MB = intPreferencesKey("audio_cache_max_mb")
        val WIFI_ONLY_STREAMING = booleanPreferencesKey("wifi_only_streaming")
        val WIFI_ONLY_DOWNLOAD = booleanPreferencesKey("wifi_only_download")
        val CACHE_ARTWORK_OFFLINE = booleanPreferencesKey("cache_artwork_offline")
        val MAX_PLAY_HISTORY_COUNT = intPreferencesKey("max_play_history_count")
        val MAX_SEARCH_HISTORY_COUNT = intPreferencesKey("max_search_history_count")

        val DYNAMIC_SHORTCUTS_ENABLED = booleanPreferencesKey("dynamic_shortcuts_enabled")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val UPDATE_CHECK_FREQUENCY = stringPreferencesKey("update_check_frequency")
        val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")

        val RESUME_STATE_JSON = stringPreferencesKey("resume_state_json")
        val YT_INSTANCES_JSON = stringPreferencesKey("yt_instances_json")
    }

    companion object {
        const val MAX_SAFE_LOUDNESS_GAIN_MB = 600
        private val VALID_STARTUP_TABS = setOf("home", "new", "radio", "library")

        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun create(context: Context): SettingsDataStore =
            SettingsDataStore(context.applicationContext.liquidMusicPreferencesDataStore)
    }
}
