package com.amiami.liquidmusic.playback.audiofx

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.media3.common.C
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal data class EqCapabilities(
    val minBandLevelMb: Int,
    val maxBandLevelMb: Int,
    val centerFreqsHz: List<Int>,
)

internal interface AudioEffectBackend {
    fun acquireEqualizer(sessionId: Int): EqCapabilities?
    fun setEqBandLevel(bandIndex: Int, levelMb: Int)
    fun setEqEnabled(enabled: Boolean)
    fun releaseEqualizer()

    fun acquireBassBoost(sessionId: Int): Boolean
    val isBassStrengthSupported: Boolean
    fun setBassStrength(strength: Int)
    fun setBassEnabled(enabled: Boolean)
    fun releaseBassBoost()

    fun acquireLoudness(sessionId: Int): Boolean
    fun setLoudnessGain(gainMb: Int)
    fun setLoudnessEnabled(enabled: Boolean)
    fun releaseLoudness()

    fun acquireVirtualizer(sessionId: Int): Boolean
    val isVirtualizerStrengthSupported: Boolean
    fun setVirtualizerStrength(strength: Int)
    fun setVirtualizerEnabled(enabled: Boolean)
    fun releaseVirtualizer()

    fun releaseAll()
}

/**
 * Clean-by-default lazy Android AudioEffect backend.
 *
 * Constructs ZERO AudioEffect objects until the user actively enables a specific effect with a
 * non-zero parameter. Never instantiates `DynamicsProcessing` or global-mix `PresetReverb(0, 0)`
 * so ExoPlayer stays on the fast, direct, glitch-free audio path whenever effects are unused.
 */
private class PlatformAudioEffectBackend(
    private val logger: DiagnosticsLogger?,
) : AudioEffectBackend {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    @Suppress("DEPRECATION")
    private var virtualizer: Virtualizer? = null

    override var isBassStrengthSupported: Boolean = false
        private set

    override var isVirtualizerStrengthSupported: Boolean = false
        private set

    override fun acquireEqualizer(sessionId: Int): EqCapabilities? {
        equalizer?.let { existing ->
            return runCatching { extractEqCapabilities(existing) }.getOrNull()
        }
        return runCatching {
            val eq = Equalizer(0, sessionId)
            val caps = extractEqCapabilities(eq)
            equalizer = eq
            logger?.info("Equalizer acquired lazily (session=$sessionId, bands=${caps.centerFreqsHz.size})")
            caps
        }.onFailure { error ->
            runCatching { equalizer?.release() }
            equalizer = null
            logger?.warn("Equalizer unavailable on session $sessionId", error)
        }.getOrNull()
    }

    private fun extractEqCapabilities(eq: Equalizer): EqCapabilities {
        val range = eq.bandLevelRange
        val minMb = range.getOrNull(0)?.toInt() ?: -1500
        val maxMb = range.getOrNull(1)?.toInt() ?: 1500
        val bandCount = eq.numberOfBands.toInt()
        val freqs = (0 until bandCount).map { idx -> eq.getCenterFreq(idx.toShort()) / 1000 }
        return EqCapabilities(minBandLevelMb = minMb, maxBandLevelMb = maxMb, centerFreqsHz = freqs)
    }

    override fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        runCatching { equalizer?.setBandLevel(bandIndex.toShort(), levelMb.toShort()) }
            .onFailure { logger?.warn("Failed to set EQ band $bandIndex to $levelMb mB", it) }
    }

    override fun setEqEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle Equalizer", it) }
    }

    override fun releaseEqualizer() {
        equalizer?.let { eq ->
            runCatching { eq.enabled = false }
            runCatching { eq.release() }
            logger?.info("Equalizer released (clean pass-through)")
        }
        equalizer = null
    }

    override fun acquireBassBoost(sessionId: Int): Boolean {
        if (bassBoost != null) return true
        return runCatching {
            val bb = BassBoost(0, sessionId)
            isBassStrengthSupported = bb.strengthSupported
            bassBoost = bb
            logger?.info("BassBoost acquired lazily (session=$sessionId, strengthSupported=$isBassStrengthSupported)")
            true
        }.onFailure { error ->
            runCatching { bassBoost?.release() }
            bassBoost = null
            isBassStrengthSupported = false
            logger?.warn("BassBoost unavailable on session $sessionId", error)
        }.getOrDefault(false)
    }

    override fun setBassStrength(strength: Int) {
        runCatching {
            val bb = bassBoost
            if (bb != null && isBassStrengthSupported) {
                bb.setStrength(strength.toShort())
            }
        }.onFailure { logger?.warn("Failed to set BassBoost strength $strength", it) }
    }

    override fun setBassEnabled(enabled: Boolean) {
        runCatching { bassBoost?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle BassBoost", it) }
    }

    override fun releaseBassBoost() {
        bassBoost?.let { bb ->
            runCatching { bb.enabled = false }
            runCatching { bb.release() }
            logger?.info("BassBoost released (clean pass-through)")
        }
        bassBoost = null
        isBassStrengthSupported = false
    }

    override fun acquireLoudness(sessionId: Int): Boolean {
        if (loudnessEnhancer != null) return true
        return runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
            logger?.info("LoudnessEnhancer acquired lazily (session=$sessionId)")
            true
        }.onFailure { error ->
            runCatching { loudnessEnhancer?.release() }
            loudnessEnhancer = null
            logger?.warn("LoudnessEnhancer unavailable on session $sessionId", error)
        }.getOrDefault(false)
    }

    override fun setLoudnessGain(gainMb: Int) {
        runCatching { loudnessEnhancer?.setTargetGain(gainMb) }
            .onFailure { logger?.warn("Failed to set LoudnessEnhancer gain $gainMb mB", it) }
    }

    override fun setLoudnessEnabled(enabled: Boolean) {
        runCatching { loudnessEnhancer?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle LoudnessEnhancer", it) }
    }

    override fun releaseLoudness() {
        loudnessEnhancer?.let { le ->
            runCatching { le.enabled = false }
            runCatching { le.release() }
            logger?.info("LoudnessEnhancer released (clean pass-through)")
        }
        loudnessEnhancer = null
    }

    @Suppress("DEPRECATION")
    override fun acquireVirtualizer(sessionId: Int): Boolean {
        if (virtualizer != null) return true
        return runCatching {
            val v = Virtualizer(0, sessionId)
            isVirtualizerStrengthSupported = v.strengthSupported
            virtualizer = v
            logger?.info("Virtualizer acquired lazily (session=$sessionId, strengthSupported=$isVirtualizerStrengthSupported)")
            true
        }.onFailure { error ->
            runCatching { virtualizer?.release() }
            virtualizer = null
            isVirtualizerStrengthSupported = false
            logger?.warn("Virtualizer unavailable on session $sessionId", error)
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    override fun setVirtualizerStrength(strength: Int) {
        runCatching {
            val v = virtualizer
            if (v != null && isVirtualizerStrengthSupported) {
                v.setStrength(strength.toShort())
            }
        }.onFailure { logger?.warn("Failed to set Virtualizer strength $strength", it) }
    }

    @Suppress("DEPRECATION")
    override fun setVirtualizerEnabled(enabled: Boolean) {
        runCatching { virtualizer?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle Virtualizer", it) }
    }

    @Suppress("DEPRECATION")
    override fun releaseVirtualizer() {
        virtualizer?.let { v ->
            runCatching { v.enabled = false }
            runCatching { v.release() }
            logger?.info("Virtualizer released (clean pass-through)")
        }
        virtualizer = null
        isVirtualizerStrengthSupported = false
    }

    override fun releaseAll() {
        releaseEqualizer()
        releaseBassBoost()
        releaseLoudness()
        releaseVirtualizer()
    }
}

/**
 * Manages optional Android DSP effects (`Equalizer`, `BassBoost`, `LoudnessEnhancer`,
 * `Virtualizer`) bound strictly to ExoPlayer's `audioSessionId`.
 *
 * Clean-by-default pass-through lifecycle:
 * - When effects are OFF or set to `0` / Flat, **zero** `AudioEffect` objects exist and ExoPlayer
 *   streams directly without any AudioFlinger DSP overhead, `DynamicsProcessing`, or aux-bus
 *   reverb redirection.
 * - Each effect is lazily acquired **only** when toggled ON with a non-zero value.
 * - Turning an active effect OFF (or returning it to `0` / Flat) smoothly ramps parameters to `0`,
 *   ducks playback volume to silence for ~200ms to drain AudioTrack/HAL buffers pop-free, disables
 *   and **releases** the hardware node, waits ~120ms, and reliably restores volume inside
 *   `NonCancellable`.
 */
class AudioEffectController internal constructor(
    private val settingsDataStore: SettingsDataStore,
    private val logger: DiagnosticsLogger?,
    private val scope: CoroutineScope,
    private val backendFactory: () -> AudioEffectBackend,
    private val rampStepDelayMs: Long,
    private val duckSettleBeforeMs: Long,
    private val duckSettleAfterMs: Long,
) {
    constructor(
        settingsDataStore: SettingsDataStore,
        logger: DiagnosticsLogger? = null,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ) : this(
        settingsDataStore = settingsDataStore,
        logger = logger,
        scope = scope,
        backendFactory = { PlatformAudioEffectBackend(logger) },
        rampStepDelayMs = DEFAULT_RAMP_STEP_DELAY_MS,
        duckSettleBeforeMs = DEFAULT_DUCK_SETTLE_BEFORE_MS,
        duckSettleAfterMs = DEFAULT_DUCK_SETTLE_AFTER_MS,
    )

    private val lock = Any()
    private val transitionMutex = Mutex()
    private var activeTransitionJob: Job? = null
    private var backend: AudioEffectBackend = backendFactory()
    private var currentSessionId: Int = 0
    private var cachedSettings: AppSettings = AppSettings()
    private var hasUserMutated: Boolean = false
    private var hydratedFromDataStore: Boolean = false

    private var eqSupported: Boolean = true
    private var bassSupported: Boolean = true
    private var loudnessSupported: Boolean = true
    private var virtualizerSupported: Boolean = true

    private var desiredEqEnabled: Boolean = false
    private var desiredBassEnabled: Boolean = false
    private var desiredLoudnessEnabled: Boolean = false
    private var desiredVirtualizerEnabled: Boolean = false

    private var eqAttached: Boolean = false
    private var bassAttached: Boolean = false
    private var loudnessAttached: Boolean = false
    private var virtualizerAttached: Boolean = false

    private var appliedEqLevelsMb: List<Int> = emptyList()
    private var appliedBassStrength: Int = 0
    private var appliedLoudnessGainMb: Int = 0
    private var appliedVirtualizerStrength: Int = 0

    @Volatile
    private var volumeDuckCallback: ((Float) -> Unit)? = null

    private val _state = MutableStateFlow(AudioEffectState())
    val state: StateFlow<AudioEffectState> = _state.asStateFlow()

    init {
        scope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                var scheduleAfterHydrate = false
                synchronized(lock) {
                    cachedSettings = settings
                    if (!hasUserMutated && !hydratedFromDataStore) {
                        hydratedFromDataStore = true
                        if (currentSessionId > 0) {
                            applyHydratedSettingsLocked(settings)
                            scheduleAfterHydrate = anyEffectNeedsHardwareLocked()
                        }
                    }
                }
                if (scheduleAfterHydrate) {
                    scheduleEffectTransition()
                }
            }
        }
    }

    fun setVolumeDuckCallback(callback: ((Float) -> Unit)?) {
        volumeDuckCallback = callback
    }

    fun attachToAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return

        val jobToCancel: Job?
        val shouldSchedule: Boolean
        synchronized(lock) {
            if (sessionId == currentSessionId) {
                return
            }
            jobToCancel = activeTransitionJob
            activeTransitionJob = null
            releaseActiveEffectsLocked()
            currentSessionId = sessionId

            val settings = cachedSettings
            if (!hasUserMutated) {
                applyHydratedSettingsLocked(settings)
            } else {
                _state.value = _state.value.copy(
                    audioSessionId = sessionId,
                    equalizerSupported = eqSupported,
                    isExtendedBandEngine = false,
                    preampSupported = false,
                    preampMb = 0,
                    bassBoostSupported = bassSupported,
                    loudnessSupported = loudnessSupported,
                    virtualizerSupported = virtualizerSupported,
                    reverbSupported = false,
                    reverbPreset = SpatialReverbPreset.NONE,
                )
            }
            // Acquire ZERO AudioEffects here if all effects are OFF or zero/Flat!
            shouldSchedule = anyEffectNeedsHardwareLocked()
        }
        jobToCancel?.cancel()
        volumeDuckCallback?.invoke(1.0f)
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            if (enabled && !eqSupported) return
            desiredEqEnabled = enabled
            cachedSettings = cachedSettings.copy(equalizerEnabled = enabled)
            _state.value = _state.value.copy(equalizerEnabled = enabled)
            shouldSchedule = currentSessionId > 0
        }
        scope.launch { settingsDataStore.updateEqualizer(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        val persistedLevels: List<Int>
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            val current = _state.value
            val bands = current.bands.ifEmpty { buildDefaultBands() }
            val freqs = bands.map { it.centerFreqHz }
            val newLevels = if (preset == EqualizerPreset.CUSTOM) {
                bands.map { it.levelMb }
            } else {
                EqualizerPresetCalculator.computePresetLevelsMb(
                    preset = preset,
                    bandFrequenciesHz = freqs,
                    minLevelMb = current.minBandLevelMb,
                    maxLevelMb = current.maxBandLevelMb,
                )
            }
            val updatedBands = bands.mapIndexed { idx, band ->
                band.copy(levelMb = newLevels.getOrElse(idx) { 0 }.coerceIn(current.minBandLevelMb, current.maxBandLevelMb))
            }
            val needsHw = desiredEqEnabled && updatedBands.any { it.levelMb != 0 } && eqSupported
            val pushLive = eqAttached && needsHw
            if (pushLive) {
                updatedBands.forEach { band ->
                    backend.setEqBandLevel(band.index, band.levelMb)
                }
                appliedEqLevelsMb = updatedBands.map { it.levelMb }
            }
            persistedLevels = updatedBands.map { it.levelMb }
            cachedSettings = cachedSettings.copy(
                equalizerPreset = preset,
                equalizerBandLevelsMb = persistedLevels,
            )
            _state.value = current.copy(
                preset = preset,
                bands = updatedBands,
            )
            shouldSchedule = currentSessionId > 0 && (needsHw != eqAttached)
        }
        scope.launch {
            settingsDataStore.updateEqualizer(preset = preset, bandLevelsMb = persistedLevels)
        }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val persistedLevels: List<Int>
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            val current = _state.value
            val bands = current.bands.ifEmpty { buildDefaultBands() }
            if (bandIndex !in bands.indices) return
            val clamped = levelMb.coerceIn(current.minBandLevelMb, current.maxBandLevelMb)
            val updatedBands = bands.map { band ->
                if (band.index == bandIndex) band.copy(levelMb = clamped) else band
            }
            val needsHw = desiredEqEnabled && updatedBands.any { it.levelMb != 0 } && eqSupported
            val pushLive = eqAttached && needsHw
            if (pushLive) {
                backend.setEqBandLevel(bandIndex, clamped)
                appliedEqLevelsMb = updatedBands.map { it.levelMb }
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
            shouldSchedule = currentSessionId > 0 && (needsHw != eqAttached)
        }
        scope.launch {
            settingsDataStore.updateEqualizer(
                preset = EqualizerPreset.CUSTOM,
                bandLevelsMb = persistedLevels,
            )
        }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    /**
     * Kept for UI binary/source compatibility while `DynamicsProcessing` is disabled.
     */
    @Suppress("UNUSED_PARAMETER")
    fun setPreampGain(gainMb: Int) {
        synchronized(lock) {
            if (_state.value.preampMb != 0) {
                _state.value = _state.value.copy(preampMb = 0)
            }
        }
    }

    fun resetEqualizer() {
        setEqualizerPreset(EqualizerPreset.FLAT)
    }

    fun setBassBoostEnabled(enabled: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            if (enabled && !bassSupported) return
            desiredBassEnabled = enabled
            cachedSettings = cachedSettings.copy(bassBoostEnabled = enabled)
            _state.value = _state.value.copy(bassBoostEnabled = enabled)
            shouldSchedule = currentSessionId > 0
        }
        scope.launch { settingsDataStore.updateBassBoost(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, MAX_BASS_STRENGTH)
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            val needsHw = desiredBassEnabled && clamped > 0 && bassSupported
            if (bassAttached && needsHw) {
                backend.setBassStrength(clamped)
                appliedBassStrength = clamped
            }
            cachedSettings = cachedSettings.copy(bassBoostStrength = clamped)
            _state.value = _state.value.copy(bassBoostStrength = clamped)
            shouldSchedule = currentSessionId > 0 && (needsHw != bassAttached)
        }
        scope.launch { settingsDataStore.updateBassBoost(strength = clamped) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            if (enabled && !loudnessSupported) return
            desiredLoudnessEnabled = enabled
            cachedSettings = cachedSettings.copy(loudnessEnhancerEnabled = enabled)
            _state.value = _state.value.copy(loudnessEnabled = enabled)
            shouldSchedule = currentSessionId > 0
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setLoudnessTargetGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            val needsHw = desiredLoudnessEnabled && clamped > 0 && loudnessSupported
            if (loudnessAttached && needsHw) {
                backend.setLoudnessGain(clamped)
                appliedLoudnessGainMb = clamped
            }
            cachedSettings = cachedSettings.copy(loudnessTargetGainMb = clamped)
            _state.value = _state.value.copy(loudnessTargetGainMb = clamped)
            shouldSchedule = currentSessionId > 0 && (needsHw != loudnessAttached)
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(targetGainMb = clamped) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setVirtualizerEnabled(enabled: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            if (enabled && !virtualizerSupported) return
            desiredVirtualizerEnabled = enabled
            cachedSettings = cachedSettings.copy(virtualizerEnabled = enabled)
            _state.value = _state.value.copy(virtualizerEnabled = enabled)
            shouldSchedule = currentSessionId > 0
        }
        scope.launch { settingsDataStore.updateVirtualizer(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setVirtualizerStrength(strength: Int) {
        val clamped = strength.coerceIn(0, MAX_VIRTUALIZER_STRENGTH)
        val shouldSchedule: Boolean
        synchronized(lock) {
            hasUserMutated = true
            val needsHw = desiredVirtualizerEnabled && clamped > 0 && virtualizerSupported
            if (virtualizerAttached && needsHw) {
                backend.setVirtualizerStrength(clamped)
                appliedVirtualizerStrength = clamped
            }
            cachedSettings = cachedSettings.copy(virtualizerStrength = clamped)
            _state.value = _state.value.copy(virtualizerStrength = clamped)
            shouldSchedule = currentSessionId > 0 && (needsHw != virtualizerAttached)
        }
        scope.launch { settingsDataStore.updateVirtualizer(strength = clamped) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    /**
     * Global session-0 `PresetReverb` + `ExoPlayer.setAuxEffectInfo` was removed because it routes
     * AudioTrack through AudioFlinger's aux bus and causes crackling/stuttering across devices.
     */
    @Suppress("UNUSED_PARAMETER")
    fun setSpatialReverbPreset(preset: SpatialReverbPreset) {
        synchronized(lock) {
            if (_state.value.reverbPreset != SpatialReverbPreset.NONE || _state.value.reverbSupported) {
                _state.value = _state.value.copy(
                    reverbSupported = false,
                    reverbPreset = SpatialReverbPreset.NONE,
                )
            }
        }
    }

    fun release() {
        val jobToCancel: Job?
        synchronized(lock) {
            jobToCancel = activeTransitionJob
            activeTransitionJob = null
            releaseActiveEffectsLocked()
            currentSessionId = 0
            _state.value = _state.value.copy(audioSessionId = 0)
        }
        jobToCancel?.cancel()
        volumeDuckCallback?.invoke(1.0f)
    }

    private fun applyHydratedSettingsLocked(settings: AppSettings) {
        val minMb = _state.value.minBandLevelMb
        val maxMb = _state.value.maxBandLevelMb
        val freqs = _state.value.bands.map { it.centerFreqHz }
            .ifEmpty { EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ }
        val configuredLevels = resolveInitialBandLevels(settings, freqs, minMb, maxMb)
        val bandInfos = freqs.mapIndexed { idx, hz ->
            EqualizerBandInfo(
                index = idx,
                centerFreqHz = hz,
                label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
                levelMb = configuredLevels.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb),
            )
        }

        desiredEqEnabled = settings.equalizerEnabled && eqSupported
        desiredBassEnabled = settings.bassBoostEnabled && bassSupported
        desiredLoudnessEnabled = settings.loudnessEnhancerEnabled && loudnessSupported
        desiredVirtualizerEnabled = settings.virtualizerEnabled && virtualizerSupported

        _state.value = AudioEffectState(
            audioSessionId = currentSessionId,
            equalizerSupported = eqSupported,
            equalizerEnabled = desiredEqEnabled,
            isExtendedBandEngine = false,
            preset = settings.equalizerPreset,
            minBandLevelMb = minMb,
            maxBandLevelMb = maxMb,
            bands = bandInfos,
            preampSupported = false,
            preampMb = 0,
            bassBoostSupported = bassSupported,
            bassBoostEnabled = desiredBassEnabled,
            bassBoostStrength = settings.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH),
            loudnessSupported = loudnessSupported,
            loudnessEnabled = desiredLoudnessEnabled,
            loudnessTargetGainMb = settings.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB),
            virtualizerSupported = virtualizerSupported,
            virtualizerEnabled = desiredVirtualizerEnabled,
            virtualizerStrength = settings.virtualizerStrength.coerceIn(0, MAX_VIRTUALIZER_STRENGTH),
            reverbSupported = false,
            reverbPreset = SpatialReverbPreset.NONE,
        )
    }

    private fun anyEffectNeedsHardwareLocked(): Boolean =
        eqNeedsHardwareLocked() ||
            bassNeedsHardwareLocked() ||
            loudnessNeedsHardwareLocked() ||
            virtualizerNeedsHardwareLocked()

    private fun eqNeedsHardwareLocked(): Boolean =
        eqSupported && desiredEqEnabled && _state.value.bands.any { it.levelMb != 0 }

    private fun bassNeedsHardwareLocked(): Boolean =
        bassSupported && desiredBassEnabled && _state.value.bassBoostStrength > 0

    private fun loudnessNeedsHardwareLocked(): Boolean =
        loudnessSupported && desiredLoudnessEnabled && _state.value.loudnessTargetGainMb > 0

    private fun virtualizerNeedsHardwareLocked(): Boolean =
        virtualizerSupported && desiredVirtualizerEnabled && _state.value.virtualizerStrength > 0

    private fun scheduleEffectTransition() {
        synchronized(lock) {
            if (activeTransitionJob?.isActive == true) return
            activeTransitionJob = scope.launch {
                runPendingTransitions()
            }
        }
    }

    private suspend fun runPendingTransitions() {
        transitionMutex.withLock {
            try {
                while (true) {
                    val plan = synchronized(lock) {
                        val sid = currentSessionId
                        if (sid <= 0) return@synchronized null
                        val eqNeed = eqNeedsHardwareLocked()
                        val bassNeed = bassNeedsHardwareLocked()
                        val loudNeed = loudnessNeedsHardwareLocked()
                        val virtNeed = virtualizerNeedsHardwareLocked()

                        val enableEq = eqNeed && !eqAttached
                        val disableEq = !eqNeed && eqAttached
                        val enableBass = bassNeed && !bassAttached
                        val disableBass = !bassNeed && bassAttached
                        val enableLoud = loudNeed && !loudnessAttached
                        val disableLoud = !loudNeed && loudnessAttached
                        val enableVirt = virtNeed && !virtualizerAttached
                        val disableVirt = !virtNeed && virtualizerAttached

                        if (!enableEq && !disableEq &&
                            !enableBass && !disableBass &&
                            !enableLoud && !disableLoud &&
                            !enableVirt && !disableVirt
                        ) {
                            return@synchronized null
                        }
                        TransitionPlan(
                            sessionId = sid,
                            enableEq = enableEq,
                            disableEq = disableEq,
                            fromEqLevels = appliedEqLevelsMb,
                            targetEqLevels = _state.value.bands.map { it.levelMb },
                            enableBass = enableBass,
                            disableBass = disableBass,
                            fromBassStrength = appliedBassStrength,
                            targetBassStrength = _state.value.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH),
                            enableLoud = enableLoud,
                            disableLoud = disableLoud,
                            fromLoudGain = appliedLoudnessGainMb,
                            targetLoudGain = _state.value.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB),
                            enableVirt = enableVirt,
                            disableVirt = disableVirt,
                            fromVirtStrength = appliedVirtualizerStrength,
                            targetVirtStrength = _state.value.virtualizerStrength.coerceIn(0, MAX_VIRTUALIZER_STRENGTH),
                        )
                    } ?: break

                    // 1. Lazily acquire & ramp UP any newly enabled non-zero effects
                    handleEnablePhase(plan)

                    // 2. Smoothly ramp DOWN to 0, duck to silence, disable & RELEASE deactivated effects
                    handleDisablePhase(plan)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                synchronized(lock) {
                    activeTransitionJob = null
                }
            }
        }
    }

    private suspend fun handleEnablePhase(plan: TransitionPlan) {
        if (!plan.enableEq && !plan.enableBass && !plan.enableLoud && !plan.enableVirt) return

        var eqReadyLevels: List<Int>? = null
        var bassReady = false
        var bassUseStrength = false
        var loudReady = false
        var virtReady = false
        var virtUseStrength = false

        if (plan.enableEq) {
            val caps = backend.acquireEqualizer(plan.sessionId)
            if (caps == null) {
                synchronized(lock) {
                    eqSupported = false
                    desiredEqEnabled = false
                    _state.value = _state.value.copy(equalizerSupported = false, equalizerEnabled = false)
                }
                scope.launch { settingsDataStore.updateEqualizer(enabled = false) }
            } else {
                val resolvedLevels = synchronized(lock) {
                    val settings = cachedSettings
                    val levels = resolveInitialBandLevels(
                        settings = settings,
                        freqsHz = caps.centerFreqsHz,
                        minMb = caps.minBandLevelMb,
                        maxMb = caps.maxBandLevelMb,
                    )
                    val updatedBands = caps.centerFreqsHz.mapIndexed { idx, hz ->
                        EqualizerBandInfo(
                            index = idx,
                            centerFreqHz = hz,
                            label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
                            levelMb = levels.getOrElse(idx) { 0 }.coerceIn(caps.minBandLevelMb, caps.maxBandLevelMb),
                        )
                    }
                    _state.value = _state.value.copy(
                        minBandLevelMb = caps.minBandLevelMb,
                        maxBandLevelMb = caps.maxBandLevelMb,
                        bands = updatedBands,
                    )
                    updatedBands.map { it.levelMb }
                }
                if (resolvedLevels.any { it != 0 }) {
                    resolvedLevels.indices.forEach { idx -> backend.setEqBandLevel(idx, 0) }
                    backend.setEqEnabled(true)
                    eqReadyLevels = resolvedLevels
                    synchronized(lock) {
                        eqAttached = true
                        appliedEqLevelsMb = List(resolvedLevels.size) { 0 }
                    }
                } else {
                    backend.releaseEqualizer()
                }
            }
        }

        if (plan.enableBass) {
            if (!backend.acquireBassBoost(plan.sessionId)) {
                synchronized(lock) {
                    bassSupported = false
                    desiredBassEnabled = false
                    _state.value = _state.value.copy(bassBoostSupported = false, bassBoostEnabled = false)
                }
                scope.launch { settingsDataStore.updateBassBoost(enabled = false) }
            } else {
                bassUseStrength = backend.isBassStrengthSupported
                if (bassUseStrength) {
                    backend.setBassStrength(0)
                }
                backend.setBassEnabled(true)
                bassReady = true
                synchronized(lock) {
                    bassAttached = true
                    appliedBassStrength = if (bassUseStrength) 0 else plan.targetBassStrength
                }
            }
        }

        if (plan.enableLoud) {
            if (!backend.acquireLoudness(plan.sessionId)) {
                synchronized(lock) {
                    loudnessSupported = false
                    desiredLoudnessEnabled = false
                    _state.value = _state.value.copy(loudnessSupported = false, loudnessEnabled = false)
                }
                scope.launch { settingsDataStore.updateLoudnessEnhancer(enabled = false) }
            } else {
                backend.setLoudnessGain(0)
                backend.setLoudnessEnabled(true)
                loudReady = true
                synchronized(lock) {
                    loudnessAttached = true
                    appliedLoudnessGainMb = 0
                }
            }
        }

        if (plan.enableVirt) {
            if (!backend.acquireVirtualizer(plan.sessionId)) {
                synchronized(lock) {
                    virtualizerSupported = false
                    desiredVirtualizerEnabled = false
                    _state.value = _state.value.copy(virtualizerSupported = false, virtualizerEnabled = false)
                }
                scope.launch { settingsDataStore.updateVirtualizer(enabled = false) }
            } else {
                virtUseStrength = backend.isVirtualizerStrengthSupported
                if (virtUseStrength) {
                    backend.setVirtualizerStrength(0)
                }
                backend.setVirtualizerEnabled(true)
                virtReady = true
                synchronized(lock) {
                    virtualizerAttached = true
                    appliedVirtualizerStrength = if (virtUseStrength) 0 else plan.targetVirtStrength
                }
            }
        }

        val needsRamp = eqReadyLevels != null ||
            (bassReady && bassUseStrength) ||
            loudReady ||
            (virtReady && virtUseStrength)
        if (!needsRamp) return

        for (step in 1..RAMP_STEPS) {
            val t = step.toFloat() / RAMP_STEPS.toFloat()
            eqReadyLevels?.forEachIndexed { idx, target ->
                backend.setEqBandLevel(idx, (target * t).roundToInt())
            }
            if (bassReady && bassUseStrength) {
                backend.setBassStrength((plan.targetBassStrength * t).roundToInt())
            }
            if (loudReady) {
                backend.setLoudnessGain((plan.targetLoudGain * t).roundToInt())
            }
            if (virtReady && virtUseStrength) {
                backend.setVirtualizerStrength((plan.targetVirtStrength * t).roundToInt())
            }
            delayRampStep()
        }

        synchronized(lock) {
            eqReadyLevels?.let { appliedEqLevelsMb = it }
            if (bassReady && bassUseStrength) appliedBassStrength = plan.targetBassStrength
            if (loudReady) appliedLoudnessGainMb = plan.targetLoudGain
            if (virtReady && virtUseStrength) appliedVirtualizerStrength = plan.targetVirtStrength
        }
    }

    private suspend fun handleDisablePhase(plan: TransitionPlan) {
        if (!plan.disableEq && !plan.disableBass && !plan.disableLoud && !plan.disableVirt) return

        val rampBassDown = plan.disableBass && backend.isBassStrengthSupported
        val rampVirtDown = plan.disableVirt && backend.isVirtualizerStrengthSupported

        // Ramp parameters smoothly down to unity 0 before ducking & tearing down DSP nodes
        if (plan.disableEq || rampBassDown || plan.disableLoud || rampVirtDown) {
            for (step in 1..RAMP_STEPS) {
                val t = 1f - (step.toFloat() / RAMP_STEPS.toFloat())
                if (plan.disableEq) {
                    plan.fromEqLevels.forEachIndexed { idx, from ->
                        backend.setEqBandLevel(idx, (from * t).roundToInt())
                    }
                }
                if (rampBassDown) {
                    backend.setBassStrength((plan.fromBassStrength * t).roundToInt())
                }
                if (plan.disableLoud) {
                    backend.setLoudnessGain((plan.fromLoudGain * t).roundToInt())
                }
                if (rampVirtDown) {
                    backend.setVirtualizerStrength((plan.fromVirtStrength * t).roundToInt())
                }
                delayRampStep()
            }
        }

        var completedNormally = false
        try {
            for (step in DUCK_DOWN_STEPS) {
                volumeDuckCallback?.invoke(step)
                delayRampStep()
            }
            if (duckSettleBeforeMs > 0L) {
                delay(duckSettleBeforeMs)
            }
            if (plan.disableEq) backend.releaseEqualizer()
            if (plan.disableBass) backend.releaseBassBoost()
            if (plan.disableLoud) backend.releaseLoudness()
            if (plan.disableVirt) backend.releaseVirtualizer()
            if (duckSettleAfterMs > 0L) {
                delay(duckSettleAfterMs)
            }
            synchronized(lock) {
                if (plan.disableEq) {
                    eqAttached = false
                    appliedEqLevelsMb = emptyList()
                }
                if (plan.disableBass) {
                    bassAttached = false
                    appliedBassStrength = 0
                }
                if (plan.disableLoud) {
                    loudnessAttached = false
                    appliedLoudnessGainMb = 0
                }
                if (plan.disableVirt) {
                    virtualizerAttached = false
                    appliedVirtualizerStrength = 0
                }
            }
            completedNormally = true
        } finally {
            if (completedNormally) {
                withContext(NonCancellable) {
                    for (step in DUCK_UP_STEPS) {
                        volumeDuckCallback?.invoke(step)
                        delayRampStep()
                    }
                }
            } else {
                volumeDuckCallback?.invoke(1.0f)
            }
        }
    }

    private suspend fun delayRampStep() {
        if (rampStepDelayMs > 0L) {
            delay(rampStepDelayMs)
        }
    }

    private fun releaseActiveEffectsLocked() {
        backend.releaseAll()
        eqAttached = false
        bassAttached = false
        loudnessAttached = false
        virtualizerAttached = false
        appliedEqLevelsMb = emptyList()
        appliedBassStrength = 0
        appliedLoudnessGainMb = 0
        appliedVirtualizerStrength = 0
    }

    private fun buildDefaultBands(): List<EqualizerBandInfo> =
        EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ.mapIndexed { idx, hz ->
            EqualizerBandInfo(
                index = idx,
                centerFreqHz = hz,
                label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
                levelMb = 0,
            )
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

    private data class TransitionPlan(
        val sessionId: Int,
        val enableEq: Boolean,
        val disableEq: Boolean,
        val fromEqLevels: List<Int>,
        val targetEqLevels: List<Int>,
        val enableBass: Boolean,
        val disableBass: Boolean,
        val fromBassStrength: Int,
        val targetBassStrength: Int,
        val enableLoud: Boolean,
        val disableLoud: Boolean,
        val fromLoudGain: Int,
        val targetLoudGain: Int,
        val enableVirt: Boolean,
        val disableVirt: Boolean,
        val fromVirtStrength: Int,
        val targetVirtStrength: Int,
    )

    companion object {
        const val MIN_PREAMP_MB = -1200
        const val MAX_PREAMP_MB = 1200
        const val MAX_BASS_STRENGTH = 1000
        const val MAX_LOUDNESS_GAIN_MB = 1000
        const val MAX_VIRTUALIZER_STRENGTH = 1000
        const val RAMP_STEPS = 8
        const val DEFAULT_RAMP_STEP_DELAY_MS = 10L
        const val DEFAULT_DUCK_SETTLE_BEFORE_MS = 200L
        const val DEFAULT_DUCK_SETTLE_AFTER_MS = 120L
        private val DUCK_DOWN_STEPS = floatArrayOf(0.65f, 0.30f, 0.0f)
        private val DUCK_UP_STEPS = floatArrayOf(0.30f, 0.65f, 1.0f)
    }
}
