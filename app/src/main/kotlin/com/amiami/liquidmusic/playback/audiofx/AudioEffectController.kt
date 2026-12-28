package com.amiami.liquidmusic.playback.audiofx

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.C
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages Android platform DSP effects (`Equalizer`, `BassBoost`, `LoudnessEnhancer`)
 * bound to ExoPlayer's `audioSessionId`.
 *
 * - Safely recreates and releases effects on `onAudioSessionIdChanged`.
 * - Respects bypass toggles (`enabled = false`) while preserving user-configured parameters.
 * - Persists all changes to [SettingsDataStore].
 */
class AudioEffectController(
    private val settingsDataStore: SettingsDataStore,
    private val logger: DiagnosticsLogger? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val lock = Any()
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0
    private var cachedSettings: AppSettings = AppSettings()

    private val _state = MutableStateFlow(AudioEffectState())
    val state: StateFlow<AudioEffectState> = _state.asStateFlow()

    init {
        scope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                cachedSettings = settings
            }
        }
    }

    fun attachToAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return

        synchronized(lock) {
            if (sessionId == currentSessionId && (equalizer != null || bassBoost != null || loudnessEnhancer != null)) {
                return
            }
            releaseInternal()
            currentSessionId = sessionId

            val settings = cachedSettings
            var eqSupported = false
            var minMb = -1500
            var maxMb = 1500
            var bandInfos: List<EqualizerBandInfo> = emptyList()

            runCatching {
                val eq = Equalizer(0, sessionId)
                val range = eq.bandLevelRange
                minMb = range.getOrNull(0)?.toInt() ?: -1500
                maxMb = range.getOrNull(1)?.toInt() ?: 1500
                val bandCount = eq.numberOfBands.toInt()
                val freqsHz = (0 until bandCount).map { idx ->
                    eq.getCenterFreq(idx.toShort()) / 1000
                }
                val desiredLevels = resolveInitialBandLevels(settings, freqsHz, minMb, maxMb)
                bandInfos = freqsHz.mapIndexed { idx, hz ->
                    val level = desiredLevels.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
                    runCatching { eq.setBandLevel(idx.toShort(), level.toShort()) }
                    EqualizerBandInfo(
                        index = idx,
                        centerFreqHz = hz,
                        label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
                        levelMb = level,
                    )
                }
                eq.enabled = settings.equalizerEnabled
                equalizer = eq
                eqSupported = true
                logger?.info("Equalizer attached (session=$sessionId, bands=$bandCount, enabled=${settings.equalizerEnabled})")
            }.onFailure { error ->
                logger?.warn("Equalizer unavailable on session $sessionId", error)
            }

            var bassSupported = false
            runCatching {
                val bb = BassBoost(0, sessionId)
                val strength = settings.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH)
                if (bb.strengthSupported) {
                    bb.setStrength(strength.toShort())
                }
                bb.enabled = settings.bassBoostEnabled
                bassBoost = bb
                bassSupported = true
                logger?.info("BassBoost attached (session=$sessionId, enabled=${settings.bassBoostEnabled}, strength=$strength)")
            }.onFailure { error ->
                logger?.warn("BassBoost unavailable on session $sessionId", error)
            }

            var loudSupported = false
            runCatching {
                val le = LoudnessEnhancer(sessionId)
                val gain = settings.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
                le.setTargetGain(gain)
                le.enabled = settings.loudnessEnhancerEnabled
                loudnessEnhancer = le
                loudSupported = true
                logger?.info("LoudnessEnhancer attached (session=$sessionId, enabled=${settings.loudnessEnhancerEnabled}, gain=${gain}mB)")
            }.onFailure { error ->
                logger?.warn("LoudnessEnhancer unavailable on session $sessionId", error)
            }

            _state.value = AudioEffectState(
                audioSessionId = sessionId,
                equalizerSupported = eqSupported,
                equalizerEnabled = settings.equalizerEnabled,
                preset = settings.equalizerPreset,
                minBandLevelMb = minMb,
                maxBandLevelMb = maxMb,
                bands = bandInfos,
                bassBoostSupported = bassSupported,
                bassBoostEnabled = settings.bassBoostEnabled,
                bassBoostStrength = settings.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH),
                loudnessSupported = loudSupported,
                loudnessEnabled = settings.loudnessEnhancerEnabled,
                loudnessTargetGainMb = settings.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB),
            )
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        synchronized(lock) {
            runCatching { equalizer?.enabled = enabled }
                .onFailure { logger?.warn("Failed to toggle Equalizer", it) }
            cachedSettings = cachedSettings.copy(equalizerEnabled = enabled)
            _state.value = _state.value.copy(equalizerEnabled = enabled)
        }
        scope.launch { settingsDataStore.updateEqualizer(enabled = enabled) }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        val persistedLevels: List<Int>
        synchronized(lock) {
            val current = _state.value
            val freqs = current.bands.map { it.centerFreqHz }
                .ifEmpty { EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ }
            val newLevels = if (preset == EqualizerPreset.CUSTOM) {
                current.bands.map { it.levelMb }
                    .ifEmpty { List(freqs.size) { 0 } }
            } else {
                EqualizerPresetCalculator.computePresetLevelsMb(
                    preset = preset,
                    bandFrequenciesHz = freqs,
                    minLevelMb = current.minBandLevelMb,
                    maxLevelMb = current.maxBandLevelMb,
                )
            }

            val updatedBands = current.bands.mapIndexed { idx, band ->
                val level = newLevels.getOrElse(idx) { 0 }
                runCatching { equalizer?.setBandLevel(idx.toShort(), level.toShort()) }
                band.copy(levelMb = level)
            }
            persistedLevels = newLevels
            cachedSettings = cachedSettings.copy(
                equalizerPreset = preset,
                equalizerBandLevelsMb = persistedLevels,
            )
            _state.value = current.copy(
                preset = preset,
                bands = updatedBands,
            )
        }
        scope.launch {
            settingsDataStore.updateEqualizer(preset = preset, bandLevelsMb = persistedLevels)
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val persistedLevels: List<Int>
        synchronized(lock) {
            val current = _state.value
            if (bandIndex !in current.bands.indices) return
            val clamped = levelMb.coerceIn(current.minBandLevelMb, current.maxBandLevelMb)
            runCatching { equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort()) }
                .onFailure { logger?.warn("Failed to set EQ band $bandIndex to $clamped mB", it) }

            val updatedBands = current.bands.map { band ->
                if (band.index == bandIndex) band.copy(levelMb = clamped) else band
            }
            persistedLevels = updatedBands.map { it.levelMb }
            cachedSettings = cachedSettings.copy(
                equalizerPreset = EqualizerPreset.CUSTOM,
                equalizerBandLevelsMb = persistedLevels,
            )
            _state.value = current.copy(
                preset = EqualizerPreset.CUSTOM,
                bands = updatedBands,
            )
        }
        scope.launch {
            settingsDataStore.updateEqualizer(
                preset = EqualizerPreset.CUSTOM,
                bandLevelsMb = persistedLevels,
            )
        }
    }

    fun resetEqualizer() {
        setEqualizerPreset(EqualizerPreset.FLAT)
    }

    fun setBassBoostEnabled(enabled: Boolean) {
        synchronized(lock) {
            runCatching { bassBoost?.enabled = enabled }
                .onFailure { logger?.warn("Failed to toggle BassBoost", it) }
            cachedSettings = cachedSettings.copy(bassBoostEnabled = enabled)
            _state.value = _state.value.copy(bassBoostEnabled = enabled)
        }
        scope.launch { settingsDataStore.updateBassBoost(enabled = enabled) }
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, MAX_BASS_STRENGTH)
        synchronized(lock) {
            runCatching {
                val bb = bassBoost
                if (bb != null && bb.strengthSupported) {
                    bb.setStrength(clamped.toShort())
                }
            }.onFailure { logger?.warn("Failed to set BassBoost strength $clamped", it) }
            cachedSettings = cachedSettings.copy(bassBoostStrength = clamped)
            _state.value = _state.value.copy(bassBoostStrength = clamped)
        }
        scope.launch { settingsDataStore.updateBassBoost(strength = clamped) }
    }

    fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        synchronized(lock) {
            runCatching { loudnessEnhancer?.enabled = enabled }
                .onFailure { logger?.warn("Failed to toggle LoudnessEnhancer", it) }
            cachedSettings = cachedSettings.copy(loudnessEnhancerEnabled = enabled)
            _state.value = _state.value.copy(loudnessEnabled = enabled)
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(enabled = enabled) }
    }

    fun setLoudnessTargetGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
        synchronized(lock) {
            runCatching { loudnessEnhancer?.setTargetGain(clamped) }
                .onFailure { logger?.warn("Failed to set LoudnessEnhancer gain $clamped mB", it) }
            cachedSettings = cachedSettings.copy(loudnessTargetGainMb = clamped)
            _state.value = _state.value.copy(loudnessTargetGainMb = clamped)
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(targetGainMb = clamped) }
    }

    fun release() {
        synchronized(lock) {
            releaseInternal()
            _state.value = _state.value.copy(
                audioSessionId = 0,
                equalizerSupported = false,
                bassBoostSupported = false,
                loudnessSupported = false,
            )
        }
    }

    private fun releaseInternal() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        currentSessionId = 0
    }

    private fun resolveInitialBandLevels(
        settings: AppSettings,
        freqsHz: List<Int>,
        minMb: Int,
        maxMb: Int,
    ): List<Int> =
        if (settings.equalizerPreset == EqualizerPreset.CUSTOM &&
            settings.equalizerBandLevelsMb.size == freqsHz.size
        ) {
            settings.equalizerBandLevelsMb.map { it.coerceIn(minMb, maxMb) }
        } else {
            EqualizerPresetCalculator.computePresetLevelsMb(
                preset = settings.equalizerPreset,
                bandFrequenciesHz = freqsHz,
                minLevelMb = minMb,
                maxLevelMb = maxMb,
            )
        }

    companion object {
        const val MAX_BASS_STRENGTH = 1000
        const val MAX_LOUDNESS_GAIN_MB = 1000
    }
}
