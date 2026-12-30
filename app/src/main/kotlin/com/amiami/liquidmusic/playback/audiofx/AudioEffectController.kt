package com.amiami.liquidmusic.playback.audiofx

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Pure-Kotlin DSP state controller owning [LiquidMusicDspAudioProcessor].
 *
 * Replaces platform `android.media.audiofx.*` (`Equalizer`, `BassBoost`, `LoudnessEnhancer`,
 * `Virtualizer`, `PresetReverb`, `DynamicsProcessing`) completely so all EQ, bass boost, stereo
 * widening, loudness boost, auto-headroom attenuation, and soft limiting run synchronously in a
 * single sample-accurate PCM processing loop inside ExoPlayer's `DefaultAudioSink` — eliminating
 * asynchronous HAL buffer-delay volume jumps permanently.
 */
class AudioEffectController internal constructor(
    private val settingsDataStore: SettingsDataStore,
    private val logger: DiagnosticsLogger?,
    private val scope: CoroutineScope,
    val dspAudioProcessor: LiquidMusicDspAudioProcessor,
) {
    constructor(
        settingsDataStore: SettingsDataStore,
        logger: DiagnosticsLogger? = null,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ) : this(
        settingsDataStore = settingsDataStore,
        logger = logger,
        scope = scope,
        dspAudioProcessor = LiquidMusicDspAudioProcessor(),
    )

    private val lock = Any()
    private var cachedSettings: AppSettings = AppSettings()
    private var hasUserMutated: Boolean = false
    private var hydratedFromDataStore: Boolean = false

    private var autoHeadroomEnabled: Boolean = true
    private var eqEnabled: Boolean = false
    private var preset: EqualizerPreset = EqualizerPreset.FLAT
    private var bandLevelsMb: List<Int> = List(LiquidMusicDspAudioProcessor.BAND_COUNT) { 0 }
    private var bassBoostEnabled: Boolean = false
    private var bassBoostStrength: Int = 0
    private var loudnessEnabled: Boolean = false
    private var loudnessTargetGainMb: Int = 0
    private var virtualizerEnabled: Boolean = false
    private var virtualizerStrength: Int = 0

    private val _state = MutableStateFlow(buildStateSnapshotLocked())
    val state: StateFlow<AudioEffectState> = _state.asStateFlow()

    init {
        pushDspConfigLocked()
        logger?.info("AudioEffectController initialized with pure-Kotlin LiquidMusicDspAudioProcessor")

        scope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                synchronized(lock) {
                    cachedSettings = settings
                    if (!hasUserMutated && !hydratedFromDataStore) {
                        hydratedFromDataStore = true
                        applySettingsLocked(settings)
                        pushDspConfigLocked()
                    } else if (hasUserMutated && autoHeadroomEnabled != settings.autoHeadroomEnabled) {
                        // Sync external Settings screen toggle for Auto-Headroom
                        autoHeadroomEnabled = settings.autoHeadroomEnabled
                        _state.value = buildStateSnapshotLocked()
                        pushDspConfigLocked()
                    }
                }
            }
        }
    }

    fun setAutoHeadroomEnabled(enabled: Boolean) {
        synchronized(lock) {
            hasUserMutated = true
            if (autoHeadroomEnabled == enabled) return
            autoHeadroomEnabled = enabled
            cachedSettings = cachedSettings.copy(autoHeadroomEnabled = enabled)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        scope.launch { settingsDataStore.updateAutoHeadroomEnabled(enabled) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        synchronized(lock) {
            hasUserMutated = true
            eqEnabled = enabled
            cachedSettings = cachedSettings.copy(equalizerEnabled = enabled)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        scope.launch { settingsDataStore.updateEqualizer(enabled = enabled) }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        val persistedLevels: List<Int>
        synchronized(lock) {
            hasUserMutated = true
            val newLevels = if (preset == EqualizerPreset.CUSTOM) {
                bandLevelsMb
            } else {
                EqualizerPresetCalculator.computePresetLevelsMb(
                    preset = preset,
                    bandFrequenciesHz = EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ,
                    minLevelMb = MIN_BAND_LEVEL_MB,
                    maxLevelMb = MAX_BAND_LEVEL_MB,
                )
            }
            this.preset = preset
            bandLevelsMb = newLevels.map { it.coerceIn(MIN_BAND_LEVEL_MB, MAX_BAND_LEVEL_MB) }
            persistedLevels = bandLevelsMb
            cachedSettings = cachedSettings.copy(
                equalizerPreset = preset,
                equalizerBandLevelsMb = persistedLevels,
            )
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        scope.launch {
            settingsDataStore.updateEqualizer(preset = preset, bandLevelsMb = persistedLevels)
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int, persist: Boolean = true) {
        val persistedLevels: List<Int>
        synchronized(lock) {
            hasUserMutated = true
            if (bandIndex !in bandLevelsMb.indices) return
            val clamped = levelMb.coerceIn(MIN_BAND_LEVEL_MB, MAX_BAND_LEVEL_MB)
            val updated = bandLevelsMb.toMutableList()
            updated[bandIndex] = clamped
            bandLevelsMb = updated
            preset = EqualizerPreset.CUSTOM
            persistedLevels = updated
            cachedSettings = cachedSettings.copy(
                equalizerPreset = EqualizerPreset.CUSTOM,
                equalizerBandLevelsMb = persistedLevels,
            )
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        if (persist) {
            scope.launch {
                settingsDataStore.updateEqualizer(
                    preset = EqualizerPreset.CUSTOM,
                    bandLevelsMb = persistedLevels,
                )
            }
        }
    }

    /** Kept for source compatibility; preamp remains disabled in favor of 5-band PCM DSP. */
    @Suppress("UNUSED_PARAMETER")
    fun setPreampGain(gainMb: Int) = Unit

    fun resetEqualizer() {
        setEqualizerPreset(EqualizerPreset.FLAT)
    }

    fun setBassBoostEnabled(enabled: Boolean) {
        synchronized(lock) {
            hasUserMutated = true
            bassBoostEnabled = enabled
            cachedSettings = cachedSettings.copy(bassBoostEnabled = enabled)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        scope.launch { settingsDataStore.updateBassBoost(enabled = enabled) }
    }

    fun setBassBoostStrength(strength: Int, persist: Boolean = true) {
        val clamped = strength.coerceIn(0, MAX_BASS_STRENGTH)
        synchronized(lock) {
            hasUserMutated = true
            bassBoostStrength = clamped
            cachedSettings = cachedSettings.copy(bassBoostStrength = clamped)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        if (persist) {
            scope.launch { settingsDataStore.updateBassBoost(strength = clamped) }
        }
    }

    fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        synchronized(lock) {
            hasUserMutated = true
            loudnessEnabled = enabled
            cachedSettings = cachedSettings.copy(loudnessEnhancerEnabled = enabled)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(enabled = enabled) }
    }

    fun setLoudnessTargetGain(gainMb: Int, persist: Boolean = true) {
        val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
        synchronized(lock) {
            hasUserMutated = true
            loudnessTargetGainMb = clamped
            cachedSettings = cachedSettings.copy(loudnessTargetGainMb = clamped)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        if (persist) {
            scope.launch { settingsDataStore.updateLoudnessEnhancer(targetGainMb = clamped) }
        }
    }

    fun setVirtualizerEnabled(enabled: Boolean) {
        synchronized(lock) {
            hasUserMutated = true
            virtualizerEnabled = enabled
            cachedSettings = cachedSettings.copy(virtualizerEnabled = enabled)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        scope.launch { settingsDataStore.updateVirtualizer(enabled = enabled) }
    }

    fun setVirtualizerStrength(strength: Int, persist: Boolean = true) {
        val clamped = strength.coerceIn(0, MAX_VIRTUALIZER_STRENGTH)
        synchronized(lock) {
            hasUserMutated = true
            virtualizerStrength = clamped
            cachedSettings = cachedSettings.copy(virtualizerStrength = clamped)
            _state.value = buildStateSnapshotLocked()
            pushDspConfigLocked()
        }
        if (persist) {
            scope.launch { settingsDataStore.updateVirtualizer(strength = clamped) }
        }
    }

    /**
     * Persists the latest in-memory EQ, BassBoost, Loudness, and Virtualizer settings once
     * (called from `onValueChangeFinished` after slider dragging completes to avoid 60Hz disk I/O).
     */
    fun persistCurrentEffects() {
        val snapEqEnabled: Boolean
        val snapPreset: EqualizerPreset
        val snapBands: List<Int>
        val snapBassEnabled: Boolean
        val snapBassStrength: Int
        val snapLoudEnabled: Boolean
        val snapLoudGain: Int
        val snapVirtEnabled: Boolean
        val snapVirtStrength: Int
        synchronized(lock) {
            snapEqEnabled = eqEnabled
            snapPreset = preset
            snapBands = bandLevelsMb.toList()
            snapBassEnabled = bassBoostEnabled
            snapBassStrength = bassBoostStrength
            snapLoudEnabled = loudnessEnabled
            snapLoudGain = loudnessTargetGainMb
            snapVirtEnabled = virtualizerEnabled
            snapVirtStrength = virtualizerStrength
        }
        scope.launch {
            settingsDataStore.updateEqualizer(
                enabled = snapEqEnabled,
                preset = snapPreset,
                bandLevelsMb = snapBands,
            )
            settingsDataStore.updateBassBoost(enabled = snapBassEnabled, strength = snapBassStrength)
            settingsDataStore.updateLoudnessEnhancer(enabled = snapLoudEnabled, targetGainMb = snapLoudGain)
            settingsDataStore.updateVirtualizer(enabled = snapVirtEnabled, strength = snapVirtStrength)
        }
    }

    /** Kept for source compatibility; spatial aux-bus reverb remains permanently removed. */
    @Suppress("UNUSED_PARAMETER")
    fun setSpatialReverbPreset(preset: SpatialReverbPreset) = Unit

    private fun applySettingsLocked(settings: AppSettings) {
        val freqs = EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ
        val resolved = if (settings.equalizerPreset == EqualizerPreset.CUSTOM &&
            settings.equalizerBandLevelsMb.size == freqs.size
        ) {
            settings.equalizerBandLevelsMb.map { it.coerceIn(MIN_BAND_LEVEL_MB, MAX_BAND_LEVEL_MB) }
        } else {
            EqualizerPresetCalculator.computePresetLevelsMb(
                preset = settings.equalizerPreset,
                bandFrequenciesHz = freqs,
                minLevelMb = MIN_BAND_LEVEL_MB,
                maxLevelMb = MAX_BAND_LEVEL_MB,
            )
        }

        autoHeadroomEnabled = settings.autoHeadroomEnabled
        eqEnabled = settings.equalizerEnabled
        preset = settings.equalizerPreset
        bandLevelsMb = resolved
        bassBoostEnabled = settings.bassBoostEnabled
        bassBoostStrength = settings.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH)
        loudnessEnabled = settings.loudnessEnhancerEnabled
        loudnessTargetGainMb = settings.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
        virtualizerEnabled = settings.virtualizerEnabled
        virtualizerStrength = settings.virtualizerStrength.coerceIn(0, MAX_VIRTUALIZER_STRENGTH)
        _state.value = buildStateSnapshotLocked()
    }

    private fun buildStateSnapshotLocked(): AudioEffectState {
        val bands = EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ.mapIndexed { idx, hz ->
            EqualizerBandInfo(
                index = idx,
                centerFreqHz = hz,
                label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
                levelMb = bandLevelsMb.getOrElse(idx) { 0 }.coerceIn(MIN_BAND_LEVEL_MB, MAX_BAND_LEVEL_MB),
            )
        }
        val headroom = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = autoHeadroomEnabled,
            equalizerEnabled = eqEnabled,
            bandLevelsMb = bandLevelsMb,
            bassBoostEnabled = bassBoostEnabled,
            bassBoostStrength = bassBoostStrength,
            virtualizerEnabled = virtualizerEnabled,
            virtualizerStrength = virtualizerStrength,
            loudnessEnabled = loudnessEnabled,
            loudnessTargetGainMb = loudnessTargetGainMb,
        )
        return AudioEffectState(
            audioSessionId = 0,
            autoHeadroomEnabled = autoHeadroomEnabled,
            headroomGain = headroom.linearGain,
            headroomAttenuationDb = headroom.attenuationDb,
            equalizerSupported = true,
            equalizerEnabled = eqEnabled,
            isExtendedBandEngine = false,
            preset = preset,
            minBandLevelMb = MIN_BAND_LEVEL_MB,
            maxBandLevelMb = MAX_BAND_LEVEL_MB,
            bands = bands,
            preampSupported = false,
            preampMb = 0,
            bassBoostSupported = true,
            bassBoostEnabled = bassBoostEnabled,
            bassBoostStrength = bassBoostStrength,
            loudnessSupported = true,
            loudnessEnabled = loudnessEnabled,
            loudnessTargetGainMb = loudnessTargetGainMb,
            virtualizerSupported = true,
            virtualizerEnabled = virtualizerEnabled,
            virtualizerStrength = virtualizerStrength,
            reverbSupported = false,
            reverbPreset = SpatialReverbPreset.NONE,
        )
    }

    private fun pushDspConfigLocked() {
        val current = _state.value
        dspAudioProcessor.updateConfig(
            DspTargetConfig(
                eqEnabled = eqEnabled,
                eqBandLevelsMb = bandLevelsMb.toList(),
                bassBoostEnabled = bassBoostEnabled,
                bassBoostStrength = bassBoostStrength,
                virtualizerEnabled = virtualizerEnabled,
                virtualizerStrength = virtualizerStrength,
                loudnessEnabled = loudnessEnabled,
                loudnessTargetGainMb = loudnessTargetGainMb,
                autoHeadroomEnabled = autoHeadroomEnabled,
                headroomLinearGain = current.headroomGain,
            ),
        )
    }

    companion object {
        const val MIN_BAND_LEVEL_MB = -1500
        const val MAX_BAND_LEVEL_MB = 1500
        const val MIN_PREAMP_MB = -1200
        const val MAX_PREAMP_MB = 1200
        const val MAX_BASS_STRENGTH = EqualizerPresetCalculator.MAX_BASS_STRENGTH
        const val MAX_LOUDNESS_GAIN_MB = EqualizerPresetCalculator.MAX_LOUDNESS_GAIN_MB
        const val MAX_VIRTUALIZER_STRENGTH = EqualizerPresetCalculator.MAX_VIRTUALIZER_STRENGTH
    }
}
