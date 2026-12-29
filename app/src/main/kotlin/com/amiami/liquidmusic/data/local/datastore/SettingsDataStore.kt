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
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.NavigationMode
import com.amiami.liquidmusic.domain.model.ResumeState
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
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

    suspend fun updateNavigationMode(mode: NavigationMode) {
        dataStore.edit { prefs ->
            prefs[Keys.NAVIGATION_MODE] = mode.wireValue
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
    ) {
        dataStore.edit { prefs ->
            autoplay?.let { prefs[Keys.AUTOPLAY] = it }
            rememberPlayback?.let { prefs[Keys.REMEMBER_PLAYBACK] = it }
            playbackSpeed?.let { prefs[Keys.PLAYBACK_SPEED] = it.coerceIn(0.5f, 2.5f) }
            crossfadeEnabled?.let { prefs[Keys.CROSSFADE_ENABLED] = it }
            crossfadeDurationSec?.let { prefs[Keys.CROSSFADE_DURATION_SEC] = it.coerceIn(1f, 12f) }
            sleepTimerMode?.let { prefs[Keys.SLEEP_TIMER_MODE] = it.toWireValue() }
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
            targetGainMb?.let { prefs[Keys.LOUDNESS_TARGET_GAIN_MB] = it.coerceIn(0, 1000) }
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

    suspend fun updateCacheAndUpdates(
        audioCacheMaxMb: Int? = null,
        autoUpdateCheckEnabled: Boolean? = null,
        skippedUpdateVersion: String? = null,
        lastUpdateCheckEpochMs: Long? = null,
    ) {
        dataStore.edit { prefs ->
            audioCacheMaxMb?.let { prefs[Keys.AUDIO_CACHE_MAX_MB] = it.coerceIn(64, 4096) }
            autoUpdateCheckEnabled?.let { prefs[Keys.AUTO_UPDATE_CHECK] = it }
            skippedUpdateVersion?.let { prefs[Keys.SKIPPED_UPDATE_VERSION] = it }
            lastUpdateCheckEpochMs?.let { prefs[Keys.LAST_UPDATE_CHECK_MS] = it }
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
    ) {
        dataStore.edit { prefs ->
            userName?.let { prefs[Keys.USER_NAME] = it.take(30) }
            appearance?.let { prefs[Keys.APPEARANCE] = it.wireValue }
            accentHex?.takeIf { AppSettings.HEX_COLOR_REGEX.matches(it) }?.let {
                prefs[Keys.ACCENT_HEX] = it.lowercase()
            }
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
            equalizerEnabled?.let { prefs[Keys.EQ_ENABLED] = it }
            equalizerPreset?.let { prefs[Keys.EQ_PRESET] = it.wireValue }
            equalizerBandLevelsMb?.let { prefs[Keys.EQ_BAND_LEVELS] = it.joinToString(",") }
            bassBoostEnabled?.let { prefs[Keys.BASS_BOOST_ENABLED] = it }
            bassBoostStrength?.let { prefs[Keys.BASS_BOOST_STRENGTH] = it.coerceIn(0, 1000) }
            loudnessEnhancerEnabled?.let { prefs[Keys.LOUDNESS_ENABLED] = it }
            loudnessTargetGainMb?.let { prefs[Keys.LOUDNESS_TARGET_GAIN_MB] = it.coerceIn(0, 1000) }
        }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        userName = this[Keys.USER_NAME].orEmpty(),
        navigationMode = NavigationMode.fromWireValue(this[Keys.NAVIGATION_MODE]),
        collapsedSections = decodeCollapsedMap(this[Keys.COLLAPSED_SECTIONS_JSON]),
        defaultSearchSource = SearchSource.fromWireValue(this[Keys.DEFAULT_SEARCH_SOURCE]),
        youtubeApiKey = this[Keys.YOUTUBE_API_KEY].orEmpty(),
        jamendoClientId = this[Keys.JAMENDO_CLIENT_ID].orEmpty(),
        appearance = AppearanceMode.fromWireValue(this[Keys.APPEARANCE]),
        accentHex = this[Keys.ACCENT_HEX] ?: AppSettings.DEFAULT_ACCENT_HEX,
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
        equalizerEnabled = this[Keys.EQ_ENABLED] ?: false,
        equalizerPreset = EqualizerPreset.fromWireValue(this[Keys.EQ_PRESET]),
        equalizerBandLevelsMb = this[Keys.EQ_BAND_LEVELS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?: emptyList(),
        equalizerPreampMb = (this[Keys.EQ_PREAMP_MB] ?: 0).coerceIn(-1200, 1200),
        bassBoostEnabled = this[Keys.BASS_BOOST_ENABLED] ?: false,
        bassBoostStrength = this[Keys.BASS_BOOST_STRENGTH] ?: 0,
        loudnessEnhancerEnabled = this[Keys.LOUDNESS_ENABLED] ?: false,
        loudnessTargetGainMb = this[Keys.LOUDNESS_TARGET_GAIN_MB] ?: 0,
        virtualizerEnabled = this[Keys.VIRTUALIZER_ENABLED] ?: false,
        virtualizerStrength = (this[Keys.VIRTUALIZER_STRENGTH] ?: 0).coerceIn(0, 1000),
        spatialReverbPreset = SpatialReverbPreset.fromWireValue(this[Keys.SPATIAL_REVERB_PRESET]),
        audioCacheMaxMb = this[Keys.AUDIO_CACHE_MAX_MB] ?: 512,
        autoUpdateCheckEnabled = this[Keys.AUTO_UPDATE_CHECK] ?: true,
        skippedUpdateVersion = this[Keys.SKIPPED_UPDATE_VERSION].orEmpty(),
        lastUpdateCheckEpochMs = this[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
    )

    private fun decodeCollapsedMap(raw: String?): Map<String, Boolean> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Boolean>>(raw) }.getOrDefault(emptyMap())
    }

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val NAVIGATION_MODE = stringPreferencesKey("navigation_mode")
        val COLLAPSED_SECTIONS_JSON = stringPreferencesKey("collapsed_sections_json")

        val DEFAULT_SEARCH_SOURCE = stringPreferencesKey("default_search_source")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val JAMENDO_CLIENT_ID = stringPreferencesKey("jamendo_client_id")

        val APPEARANCE = stringPreferencesKey("appearance")
        val ACCENT_HEX = stringPreferencesKey("accent_hex")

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

        val AUDIO_CACHE_MAX_MB = intPreferencesKey("audio_cache_max_mb")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")

        val RESUME_STATE_JSON = stringPreferencesKey("resume_state_json")
        val YT_INSTANCES_JSON = stringPreferencesKey("yt_instances_json")
    }

    companion object {
        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun create(context: Context): SettingsDataStore =
            SettingsDataStore(context.applicationContext.liquidMusicPreferencesDataStore)
    }
}
