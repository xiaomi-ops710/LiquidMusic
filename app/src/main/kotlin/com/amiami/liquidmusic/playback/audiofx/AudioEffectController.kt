package com.amiami.liquidmusic.playback.audiofx

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.C
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.EqualizerPreset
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

internal interface AudioEffectBackend {
    val eqSupported: Boolean
    val minBandLevelMb: Int
    val maxBandLevelMb: Int
    val centerFreqsHz: List<Int>
    val bassSupported: Boolean
    val bassStrengthSupported: Boolean
    val loudnessSupported: Boolean

    fun setEqBandLevel(bandIndex: Int, levelMb: Int)
    fun setEqEnabled(enabled: Boolean)
    fun setBassStrength(strength: Int)
    fun setBassEnabled(enabled: Boolean)
    fun setLoudnessGain(gainMb: Int)
    fun setLoudnessEnabled(enabled: Boolean)
    fun release()
}

private class PlatformAudioEffectBackend(
    sessionId: Int,
    private val logger: DiagnosticsLogger?,
) : AudioEffectBackend {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    override var eqSupported: Boolean = false
        private set
    override var minBandLevelMb: Int = -1500
        private set
    override var maxBandLevelMb: Int = 1500
        private set
    override var centerFreqsHz: List<Int> = emptyList()
        private set
    override var bassSupported: Boolean = false
        private set
    override var bassStrengthSupported: Boolean = false
        private set
    override var loudnessSupported: Boolean = false
        private set

    init {
        runCatching {
            val eq = Equalizer(0, sessionId)
            val range = eq.bandLevelRange
            minBandLevelMb = range.getOrNull(0)?.toInt() ?: -1500
            maxBandLevelMb = range.getOrNull(1)?.toInt() ?: 1500
            val bandCount = eq.numberOfBands.toInt()
            centerFreqsHz = (0 until bandCount).map { idx ->
                eq.getCenterFreq(idx.toShort()) / 1000
            }
            equalizer = eq
            eqSupported = true
        }.onFailure { error ->
            logger?.warn("Equalizer unavailable on session $sessionId", error)
        }

        runCatching {
            val bb = BassBoost(0, sessionId)
            bassBoost = bb
            bassSupported = true
            bassStrengthSupported = bb.strengthSupported
        }.onFailure { error ->
            logger?.warn("BassBoost unavailable on session $sessionId", error)
        }

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
            loudnessSupported = true
        }.onFailure { error ->
            logger?.warn("LoudnessEnhancer unavailable on session $sessionId", error)
        }
    }

    override fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        runCatching { equalizer?.setBandLevel(bandIndex.toShort(), levelMb.toShort()) }
            .onFailure { logger?.warn("Failed to set EQ band $bandIndex to $levelMb mB", it) }
    }

    override fun setEqEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle Equalizer", it) }
    }

    override fun setBassStrength(strength: Int) {
        runCatching {
            val bb = bassBoost
            if (bb != null && bassStrengthSupported) {
                bb.setStrength(strength.toShort())
            }
        }.onFailure { logger?.warn("Failed to set BassBoost strength $strength", it) }
    }

    override fun setBassEnabled(enabled: Boolean) {
        runCatching { bassBoost?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle BassBoost", it) }
    }

    override fun setLoudnessGain(gainMb: Int) {
        runCatching { loudnessEnhancer?.setTargetGain(gainMb) }
            .onFailure { logger?.warn("Failed to set LoudnessEnhancer gain $gainMb mB", it) }
    }

    override fun setLoudnessEnabled(enabled: Boolean) {
        runCatching { loudnessEnhancer?.enabled = enabled }
            .onFailure { logger?.warn("Failed to toggle LoudnessEnhancer", it) }
    }

    override fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
    }
}

/**
 * Manages Android platform DSP effects (`Equalizer`, `BassBoost`, `LoudnessEnhancer`)
 * bound to ExoPlayer's `audioSessionId`.
 *
 * Pop-free bypass architecture:
 * - Toggling Android `AudioEffect.setEnabled(false)` during active playback tears down the DSP
 *   node in AudioFlinger and produces an audible hardware pop/click on many devices even when
 *   AudioTrack volume is ducked (due to 80-250ms AudioTrack/HAL pipeline latency).
 * - Instead, `Equalizer`, `LoudnessEnhancer`, and strength-capable `BassBoost` stay attached with
 *   `enabled = true` once initialized, and bypass (`enabled = false` in UI/settings) is performed
 *   as a unity-gain zero-teardown pass-through by smoothly interpolating bands/strength/gain to `0`
 *   over ~80ms (8 small steps) without ever tearing down the DSP node or muting playback.
 * - For rare hardware where `BassBoost.strengthSupported == false`, falls back to an extended
 *   buffer-draining silence duck (220ms settle before toggle, 140ms after) before toggling.
 */
class AudioEffectController internal constructor(
    private val settingsDataStore: SettingsDataStore,
    private val logger: DiagnosticsLogger?,
    private val scope: CoroutineScope,
    private val backendFactory: (Int) -> AudioEffectBackend,
    private val rampStepDelayMs: Long,
    private val fallbackDuckSettleBeforeMs: Long,
    private val fallbackDuckSettleAfterMs: Long,
) {
    constructor(
        settingsDataStore: SettingsDataStore,
        logger: DiagnosticsLogger? = null,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ) : this(
        settingsDataStore = settingsDataStore,
        logger = logger,
        scope = scope,
        backendFactory = { sid -> PlatformAudioEffectBackend(sid, logger) },
        rampStepDelayMs = DEFAULT_RAMP_STEP_DELAY_MS,
        fallbackDuckSettleBeforeMs = DEFAULT_FALLBACK_DUCK_BEFORE_MS,
        fallbackDuckSettleAfterMs = DEFAULT_FALLBACK_DUCK_AFTER_MS,
    )

    private val lock = Any()
    private val transitionMutex = Mutex()
    private var activeTransitionJob: Job? = null
    private var activeBackend: AudioEffectBackend? = null
    private var currentSessionId: Int = 0
    private var cachedSettings: AppSettings = AppSettings()

    private var desiredEqEnabled: Boolean = false
    private var desiredBassEnabled: Boolean = false
    private var desiredLoudnessEnabled: Boolean = false

    private var appliedEqEnabled: Boolean = false
    private var appliedBassEnabled: Boolean = false
    private var appliedLoudnessEnabled: Boolean = false

    private var appliedEqLevelsMb: List<Int> = emptyList()
    private var appliedBassStrength: Int = 0
    private var appliedLoudnessGainMb: Int = 0

    @Volatile
    private var volumeDuckCallback: ((Float) -> Unit)? = null

    private val _state = MutableStateFlow(AudioEffectState())
    val state: StateFlow<AudioEffectState> = _state.asStateFlow()

    init {
        scope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                cachedSettings = settings
            }
        }
    }

    fun setVolumeDuckCallback(callback: ((Float) -> Unit)?) {
        volumeDuckCallback = callback
    }

    fun attachToAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return

        val jobToCancel: Job?
        synchronized(lock) {
            if (sessionId == currentSessionId && activeBackend != null) {
                return
            }
            jobToCancel = activeTransitionJob
            activeTransitionJob = null
            releaseInternal()
            currentSessionId = sessionId

            val settings = cachedSettings
            val backend = backendFactory(sessionId)
            activeBackend = backend

            val minMb = backend.minBandLevelMb
            val maxMb = backend.maxBandLevelMb
            val freqsHz = backend.centerFreqsHz
            val configuredLevels = if (backend.eqSupported && freqsHz.isNotEmpty()) {
                resolveInitialBandLevels(settings, freqsHz, minMb, maxMb)
            } else {
                emptyList()
            }
            val bandInfos = freqsHz.mapIndexed { idx, hz ->
                val configured = configuredLevels.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
                EqualizerBandInfo(
                    index = idx,
                    centerFreqHz = hz,
                    label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
                    levelMb = configured,
                )
            }
            val initialHardwareEqLevels = if (settings.equalizerEnabled) {
                bandInfos.map { it.levelMb }
            } else {
                List(bandInfos.size) { 0 }
            }
            if (backend.eqSupported) {
                // Zero-teardown setup: write flat or configured levels first, then keep hardware enabled.
                initialHardwareEqLevels.forEachIndexed { idx, level ->
                    backend.setEqBandLevel(idx, level)
                }
                backend.setEqEnabled(true)
                logger?.info("Equalizer attached unity-ready (session=$sessionId, bands=${freqsHz.size}, active=${settings.equalizerEnabled})")
            }

            val bassStrength = settings.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH)
            val initialHardwareBass = if (settings.bassBoostEnabled) bassStrength else 0
            if (backend.bassSupported) {
                if (backend.bassStrengthSupported) {
                    backend.setBassStrength(initialHardwareBass)
                    backend.setBassEnabled(true)
                } else {
                    backend.setBassEnabled(settings.bassBoostEnabled)
                }
                logger?.info("BassBoost attached (session=$sessionId, active=${settings.bassBoostEnabled}, strength=$bassStrength)")
            }

            val loudGain = settings.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
            val initialHardwareLoud = if (settings.loudnessEnhancerEnabled) loudGain else 0
            if (backend.loudnessSupported) {
                backend.setLoudnessGain(initialHardwareLoud)
                backend.setLoudnessEnabled(true)
                logger?.info("LoudnessEnhancer attached unity-ready (session=$sessionId, active=${settings.loudnessEnhancerEnabled}, gain=${loudGain}mB)")
            }

            desiredEqEnabled = settings.equalizerEnabled
            desiredBassEnabled = settings.bassBoostEnabled
            desiredLoudnessEnabled = settings.loudnessEnhancerEnabled

            appliedEqEnabled = settings.equalizerEnabled
            appliedBassEnabled = settings.bassBoostEnabled
            appliedLoudnessEnabled = settings.loudnessEnhancerEnabled

            appliedEqLevelsMb = initialHardwareEqLevels
            appliedBassStrength = initialHardwareBass
            appliedLoudnessGainMb = initialHardwareLoud

            _state.value = AudioEffectState(
                audioSessionId = sessionId,
                equalizerSupported = backend.eqSupported,
                equalizerEnabled = settings.equalizerEnabled,
                preset = settings.equalizerPreset,
                minBandLevelMb = minMb,
                maxBandLevelMb = maxMb,
                bands = bandInfos,
                bassBoostSupported = backend.bassSupported,
                bassBoostEnabled = settings.bassBoostEnabled,
                bassBoostStrength = bassStrength,
                loudnessSupported = backend.loudnessSupported,
                loudnessEnabled = settings.loudnessEnhancerEnabled,
                loudnessTargetGainMb = loudGain,
            )
        }
        jobToCancel?.cancel()
        volumeDuckCallback?.invoke(1.0f)
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            desiredEqEnabled = enabled
            cachedSettings = cachedSettings.copy(equalizerEnabled = enabled)
            _state.value = _state.value.copy(equalizerEnabled = enabled)
            shouldSchedule = activeBackend != null
        }
        scope.launch { settingsDataStore.updateEqualizer(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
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

            val pushLive = appliedEqEnabled && desiredEqEnabled
            val updatedBands = current.bands.mapIndexed { idx, band ->
                val level = newLevels.getOrElse(idx) { 0 }
                if (pushLive) {
                    activeBackend?.setEqBandLevel(idx, level)
                }
                band.copy(levelMb = level)
            }
            if (pushLive) {
                appliedEqLevelsMb = updatedBands.map { it.levelMb }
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
            val pushLive = appliedEqEnabled && desiredEqEnabled
            if (pushLive) {
                activeBackend?.setEqBandLevel(bandIndex, clamped)
            }

            val updatedBands = current.bands.map { band ->
                if (band.index == bandIndex) band.copy(levelMb = clamped) else band
            }
            if (pushLive) {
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
        val shouldSchedule: Boolean
        synchronized(lock) {
            desiredBassEnabled = enabled
            cachedSettings = cachedSettings.copy(bassBoostEnabled = enabled)
            _state.value = _state.value.copy(bassBoostEnabled = enabled)
            shouldSchedule = activeBackend != null
        }
        scope.launch { settingsDataStore.updateBassBoost(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, MAX_BASS_STRENGTH)
        synchronized(lock) {
            val pushLive = appliedBassEnabled && desiredBassEnabled
            if (pushLive) {
                activeBackend?.setBassStrength(clamped)
                appliedBassStrength = clamped
            }
            cachedSettings = cachedSettings.copy(bassBoostStrength = clamped)
            _state.value = _state.value.copy(bassBoostStrength = clamped)
        }
        scope.launch { settingsDataStore.updateBassBoost(strength = clamped) }
    }

    fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        val shouldSchedule: Boolean
        synchronized(lock) {
            desiredLoudnessEnabled = enabled
            cachedSettings = cachedSettings.copy(loudnessEnhancerEnabled = enabled)
            _state.value = _state.value.copy(loudnessEnabled = enabled)
            shouldSchedule = activeBackend != null
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(enabled = enabled) }
        if (shouldSchedule) {
            scheduleEffectTransition()
        }
    }

    fun setLoudnessTargetGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
        synchronized(lock) {
            val pushLive = appliedLoudnessEnabled && desiredLoudnessEnabled
            if (pushLive) {
                activeBackend?.setLoudnessGain(clamped)
                appliedLoudnessGainMb = clamped
            }
            cachedSettings = cachedSettings.copy(loudnessTargetGainMb = clamped)
            _state.value = _state.value.copy(loudnessTargetGainMb = clamped)
        }
        scope.launch { settingsDataStore.updateLoudnessEnhancer(targetGainMb = clamped) }
    }

    fun release() {
        val jobToCancel: Job?
        synchronized(lock) {
            jobToCancel = activeTransitionJob
            activeTransitionJob = null
            releaseInternal()
            _state.value = _state.value.copy(
                audioSessionId = 0,
                equalizerSupported = false,
                bassBoostSupported = false,
                loudnessSupported = false,
            )
        }
        jobToCancel?.cancel()
        volumeDuckCallback?.invoke(1.0f)
    }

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
                    val snapshot = synchronized(lock) {
                        val backend = activeBackend ?: return
                        if (!hasPendingToggle()) return@synchronized null
                        TransitionSnapshot(
                            backend = backend,
                            toggleEq = desiredEqEnabled != appliedEqEnabled,
                            targetEqEnabled = desiredEqEnabled,
                            fromEqLevels = appliedEqLevelsMb,
                            toEqLevels = if (desiredEqEnabled) {
                                _state.value.bands.map { it.levelMb }
                            } else {
                                List(_state.value.bands.size) { 0 }
                            },
                            toggleBass = desiredBassEnabled != appliedBassEnabled,
                            targetBassEnabled = desiredBassEnabled,
                            fromBassStrength = appliedBassStrength,
                            toBassStrength = if (desiredBassEnabled) {
                                _state.value.bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH)
                            } else {
                                0
                            },
                            toggleLoud = desiredLoudnessEnabled != appliedLoudnessEnabled,
                            targetLoudEnabled = desiredLoudnessEnabled,
                            fromLoudGain = appliedLoudnessGainMb,
                            toLoudGain = if (desiredLoudnessEnabled) {
                                _state.value.loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
                            } else {
                                0
                            },
                        )
                    } ?: break

                    val eqSmooth = snapshot.toggleEq && snapshot.backend.eqSupported
                    val bassSmooth = snapshot.toggleBass && snapshot.backend.bassSupported && snapshot.backend.bassStrengthSupported
                    val bassFallbackToggle = snapshot.toggleBass && snapshot.backend.bassSupported && !snapshot.backend.bassStrengthSupported
                    val loudSmooth = snapshot.toggleLoud && snapshot.backend.loudnessSupported

                    // Smooth zero-teardown parameter crossfade (never toggles .enabled = false during audio!)
                    if (eqSmooth || bassSmooth || loudSmooth) {
                        for (step in 1..RAMP_STEPS) {
                            val t = step.toFloat() / RAMP_STEPS.toFloat()
                            if (eqSmooth) {
                                val count = maxOf(snapshot.fromEqLevels.size, snapshot.toEqLevels.size)
                                for (idx in 0 until count) {
                                    val from = snapshot.fromEqLevels.getOrElse(idx) { 0 }
                                    val to = snapshot.toEqLevels.getOrElse(idx) { 0 }
                                    val interpolated = (from + (to - from) * t).roundToInt()
                                    snapshot.backend.setEqBandLevel(idx, interpolated)
                                }
                            }
                            if (bassSmooth) {
                                val interpolated = (snapshot.fromBassStrength +
                                    (snapshot.toBassStrength - snapshot.fromBassStrength) * t).roundToInt()
                                snapshot.backend.setBassStrength(interpolated)
                            }
                            if (loudSmooth) {
                                val interpolated = (snapshot.fromLoudGain +
                                    (snapshot.toLoudGain - snapshot.fromLoudGain) * t).roundToInt()
                                snapshot.backend.setLoudnessGain(interpolated)
                            }
                            delayRampStep()
                        }
                        synchronized(lock) {
                            if (eqSmooth) {
                                appliedEqLevelsMb = snapshot.toEqLevels
                                appliedEqEnabled = snapshot.targetEqEnabled
                            }
                            if (bassSmooth) {
                                appliedBassStrength = snapshot.toBassStrength
                                appliedBassEnabled = snapshot.targetBassEnabled
                            }
                            if (loudSmooth) {
                                appliedLoudnessGainMb = snapshot.toLoudGain
                                appliedLoudnessEnabled = snapshot.targetLoudEnabled
                            }
                        }
                    }

                    // Mark unsupported toggles as applied cleanly
                    synchronized(lock) {
                        if (snapshot.toggleEq && !snapshot.backend.eqSupported) {
                            appliedEqEnabled = snapshot.targetEqEnabled
                        }
                        if (snapshot.toggleBass && !snapshot.backend.bassSupported) {
                            appliedBassEnabled = snapshot.targetBassEnabled
                        }
                        if (snapshot.toggleLoud && !snapshot.backend.loudnessSupported) {
                            appliedLoudnessEnabled = snapshot.targetLoudEnabled
                        }
                    }

                    // Rare fallback: BassBoost hardware that does not expose strength parameter
                    if (bassFallbackToggle) {
                        applyLongDuckedBassToggle(snapshot.backend, snapshot.targetBassEnabled)
                    }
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

    private suspend fun applyLongDuckedBassToggle(backend: AudioEffectBackend, targetEnabled: Boolean) {
        var completedNormally = false
        try {
            for (step in DUCK_DOWN_STEPS) {
                volumeDuckCallback?.invoke(step)
                delayRampStep()
            }
            if (fallbackDuckSettleBeforeMs > 0L) {
                delay(fallbackDuckSettleBeforeMs)
            }
            backend.setBassEnabled(targetEnabled)
            if (fallbackDuckSettleAfterMs > 0L) {
                delay(fallbackDuckSettleAfterMs)
            }
            synchronized(lock) {
                appliedBassEnabled = targetEnabled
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

    private fun hasPendingToggle(): Boolean =
        desiredEqEnabled != appliedEqEnabled ||
            desiredBassEnabled != appliedBassEnabled ||
            desiredLoudnessEnabled != appliedLoudnessEnabled

    private suspend fun delayRampStep() {
        if (rampStepDelayMs > 0L) {
            delay(rampStepDelayMs)
        }
    }

    private data class TransitionSnapshot(
        val backend: AudioEffectBackend,
        val toggleEq: Boolean,
        val targetEqEnabled: Boolean,
        val fromEqLevels: List<Int>,
        val toEqLevels: List<Int>,
        val toggleBass: Boolean,
        val targetBassEnabled: Boolean,
        val fromBassStrength: Int,
        val toBassStrength: Int,
        val toggleLoud: Boolean,
        val targetLoudEnabled: Boolean,
        val fromLoudGain: Int,
        val toLoudGain: Int,
    )

    private fun releaseInternal() {
        activeBackend?.release()
        activeBackend = null
        currentSessionId = 0
        appliedEqLevelsMb = emptyList()
        appliedBassStrength = 0
        appliedLoudnessGainMb = 0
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
        const val RAMP_STEPS = 8
        const val DEFAULT_RAMP_STEP_DELAY_MS = 10L
        const val DEFAULT_FALLBACK_DUCK_BEFORE_MS = 220L
        const val DEFAULT_FALLBACK_DUCK_AFTER_MS = 140L
        private val DUCK_DOWN_STEPS = floatArrayOf(0.65f, 0.30f, 0.0f)
        private val DUCK_UP_STEPS = floatArrayOf(0.30f, 0.65f, 1.0f)
    }
}
