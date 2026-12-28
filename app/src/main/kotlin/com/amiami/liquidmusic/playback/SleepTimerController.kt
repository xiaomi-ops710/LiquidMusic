package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.domain.model.SleepTimerMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coroutine-driven sleep timer supporting fixed minute countdowns with smooth 3-second
 * fade-out and `EndOfTrack` boundary pausing (parity with `setSleep` / `fadePause` in `legacy-web/app.js`).
 */
class SleepTimerController(
    private val scope: CoroutineScope,
    private val onFadeVolume: (Float) -> Unit,
    private val onTimerFinished: () -> Unit,
) {
    private var timerJob: Job? = null
    private var stopAtEndOfTrack: Boolean = false

    private val _mode = MutableStateFlow<SleepTimerMode>(SleepTimerMode.Off)
    val mode: StateFlow<SleepTimerMode> = _mode.asStateFlow()

    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs.asStateFlow()

    fun setMode(newMode: SleepTimerMode) {
        timerJob?.cancel()
        timerJob = null
        stopAtEndOfTrack = false
        _mode.value = newMode

        when (newMode) {
            SleepTimerMode.Off -> {
                _remainingMs.value = null
                onFadeVolume(1.0f)
            }

            SleepTimerMode.EndOfTrack -> {
                _remainingMs.value = null
                stopAtEndOfTrack = true
                onFadeVolume(1.0f)
            }

            is SleepTimerMode.Minutes -> {
                val totalMs = newMode.minutes.coerceAtLeast(1) * 60_000L
                startCountdown(totalMs)
            }
        }
    }

    private fun startCountdown(totalMs: Long) {
        _remainingMs.value = totalMs
        timerJob = scope.launch {
            val fadeWindowMs = minOf(FADE_DURATION_MS, totalMs)
            var remaining = totalMs

            while (remaining > fadeWindowMs) {
                val waitMs = minOf(TICK_INTERVAL_MS, remaining - fadeWindowMs)
                delay(waitMs)
                remaining -= waitMs
                _remainingMs.value = remaining
            }

            val stepMs = fadeWindowMs / FADE_STEPS
            for (step in 1..FADE_STEPS) {
                delay(stepMs)
                remaining = (remaining - stepMs).coerceAtLeast(0L)
                _remainingMs.value = remaining
                val factor = (1.0f - step.toFloat() / FADE_STEPS.toFloat()).coerceIn(0f, 1f)
                onFadeVolume(factor)
            }

            _remainingMs.value = null
            _mode.value = SleepTimerMode.Off
            onTimerFinished()
            onFadeVolume(1.0f)
        }
    }

    /**
     * Call when ExoPlayer automatically transitions to the next track or hits `STATE_ENDED`.
     * @return `true` if playback should pause now because [SleepTimerMode.EndOfTrack] was armed.
     */
    fun onTrackEnded(): Boolean {
        if (!stopAtEndOfTrack) return false
        stopAtEndOfTrack = false
        _mode.value = SleepTimerMode.Off
        _remainingMs.value = null
        return true
    }

    fun release() {
        timerJob?.cancel()
        timerJob = null
        stopAtEndOfTrack = false
    }

    companion object {
        private const val TICK_INTERVAL_MS = 1_000L
        const val FADE_DURATION_MS = 3_000L
        const val FADE_STEPS = 30
    }
}
