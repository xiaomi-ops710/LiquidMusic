package com.amiami.liquidmusic.playback.audiofx

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Immutable snapshot of user DSP parameters consumed lock-free on the ExoPlayer audio thread.
 */
data class DspTargetConfig(
    val eqEnabled: Boolean = false,
    val eqBandLevelsMb: List<Int> = List(5) { 0 }, // 60, 230, 910, 3600, 14000 Hz (-1500..1500 mB)
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,               // 0..1000 -> 0..+6.0 dB low-shelf @ 95 Hz
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,             // 0..1000 -> Mid/Side width 1.0..1.65x (stereo)
    val loudnessEnabled: Boolean = false,
    val loudnessTargetGainMb: Int = 0,            // 0..600 mB (clamped +6.0 dB max)
    val autoHeadroomEnabled: Boolean = true,
    val headroomLinearGain: Float = 1.0f,         // 0.15f..1.0f from EqualizerPresetCalculator
) {
    /**
     * Returns `true` when all active DSP stages are disabled or at unity 0 (pure pass-through).
     */
    fun isEffectivelyBypassed(): Boolean =
        (!eqEnabled || eqBandLevelsMb.all { it == 0 }) &&
            (!bassBoostEnabled || bassBoostStrength <= 0) &&
            (!virtualizerEnabled || virtualizerStrength <= 0) &&
            (!loudnessEnabled || loudnessTargetGainMb <= 0)
}

/**
 * Clean-room pure-Kotlin float32/double-precision Media3 [AudioProcessor] performing synchronous,
 * sample-accurate serial DSP inside ExoPlayer's `DefaultAudioSink`:
 *
 * 1. 5-band RBJ biquad EQ (`60 Hz` low-shelf, `230 / 910 / 3600 Hz` peaking, `14 kHz` high-shelf)
 * 2. Bass boost low-shelf (`95 Hz`, `0..+6.0 dB`)
 * 3. Stereo widener / virtualizer (lightweight Mid/Side matrix on 2-channel audio)
 * 4. Loudness boost (`0..+6.0 dB`)
 * 5. Automatic headroom attenuation (in dB) + C¹-continuous `tanh` soft-clipper limiter (`[-1, 1]`)
 * 6. Unified 20 ms sample-level linear parameter ramping: every parameter—including Loudness and
 *    Auto-Headroom—transitions over the **exact same** frame count, making asynchronous volume
 *    jumps mathematically impossible.
 *
 * When all effects are OFF or Flat/zero and ramps have settled, `queueInput` executes a direct
 * bulk `ByteBuffer.put` fast bypass with zero per-sample math and cleared filter delay lines.
 */
@OptIn(UnstableApi::class)
class LiquidMusicDspAudioProcessor : BaseAudioProcessor() {

    private val targetConfig = AtomicReference(DspTargetConfig())

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var pcmEncoding: Int = C.ENCODING_INVALID
    private var rampSamples: Int = 1

    private var lastObservedConfig: DspTargetConfig? = null
    private var remainingRampFrames: Int = 0
    private var filtersDirty: Boolean = false

    // Fixed biquad filter descriptors (5 EQ bands + 1 BassBoost shelf)
    private val eqFilters = Array(BAND_COUNT) { BiquadFilter() }
    private val bassFilter = BiquadFilter()

    // Per-frame reusable scratch buffer (zero allocations in audio loop)
    private var frameBuf = DoubleArray(0)

    // Current smoothed parameter states (in dB for gains, extra width ratio for virtualizer)
    private val curEqDb = DoubleArray(BAND_COUNT)
    private val targetEqDb = DoubleArray(BAND_COUNT)
    private val eqDbStep = DoubleArray(BAND_COUNT)

    private var curBassDb: Double = 0.0
    private var targetBassDb: Double = 0.0
    private var bassDbStep: Double = 0.0

    private var curVirtWidth: Double = 0.0
    private var targetVirtWidth: Double = 0.0
    private var virtWidthStep: Double = 0.0

    private var curLoudnessDb: Double = 0.0
    private var targetLoudnessDb: Double = 0.0
    private var loudnessDbStep: Double = 0.0

    private var curHeadroomDb: Double = 0.0
    private var targetHeadroomDb: Double = 0.0
    private var headroomDbStep: Double = 0.0

    private var cachedNetGain: Double = 1.0

    fun updateConfig(config: DspTargetConfig) {
        targetConfig.set(config)
    }

    fun currentConfig(): DspTargetConfig = targetConfig.get()

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        if ((encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount < 1
        ) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        pcmEncoding = encoding
        rampSamples = (sampleRate * RAMP_DURATION_SEC).roundToInt().coerceAtLeast(1)
        frameBuf = DoubleArray(channelCount)

        // Precompute sample-rate trig constants for all 6 fixed filters
        val nyquistSafe = sampleRate * 0.45
        for (i in 0 until BAND_COUNT) {
            val freq = EQ_CENTER_FREQS_HZ[i].coerceAtMost(nyquistSafe)
            val kind = when (i) {
                0 -> FilterKind.LOW_SHELF
                BAND_COUNT - 1 -> FilterKind.HIGH_SHELF
                else -> FilterKind.PEAKING
            }
            val qOrS = if (kind == FilterKind.PEAKING) EQ_PEAKING_Q else EQ_SHELF_SLOPE
            eqFilters[i].configure(kind, freq, sampleRate.toDouble(), qOrS, channelCount)
        }
        bassFilter.configure(
            kind = FilterKind.LOW_SHELF,
            freqHz = BASS_BOOST_FREQ_HZ.coerceAtMost(nyquistSafe),
            sampleRate = sampleRate.toDouble(),
            qOrSlope = BASS_BOOST_SLOPE,
            channels = channelCount,
        )

        // Apply latest target cleanly at stream configuration time (no stale state or initial ramp)
        val initial = targetConfig.get()
        lastObservedConfig = initial
        snapAllParametersTo(initial)
        filtersDirty = false
        return inputAudioFormat
    }

    /**
     * Media3 evaluates `isActive()` only at configure/flush time. Stay active whenever configured
     * so toggling EQ/Bass/Loudness/Virtualizer mid-track takes effect on the next PCM buffer
     * without seeking or flushing. True zero-DSP pass-through happens inside [queueInput].
     */
    override fun isActive(): Boolean = outputAudioFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val latest = targetConfig.get()
        if (latest !== lastObservedConfig && latest != lastObservedConfig) {
            beginRampToward(latest)
            lastObservedConfig = latest
        }

        // Fast bypass: exact bulk copy when bypassed and all smoothed ramps have fully settled
        if (remainingRampFrames == 0 && latest.isEffectivelyBypassed() && areAllSmoothedZero()) {
            if (filtersDirty) {
                clearAllFilterStates()
                filtersDirty = false
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val bytesPerSample = if (pcmEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = bytesPerSample * channelCount
        val frameCount = remaining / frameSize
        if (frameCount <= 0) {
            // Forward any trailing partial bytes safely without losing data
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(frameCount * frameSize)
        val channels = channelCount
        val buf = frameBuf
        val isFloat = pcmEncoding == C.ENCODING_PCM_FLOAT
        filtersDirty = true

        for (frame in 0 until frameCount) {
            if (remainingRampFrames > 0) {
                advanceRampOneFrame()
            }

            // Decode one interleaved frame into double-precision working array
            if (isFloat) {
                for (ch in 0 until channels) {
                    val sample = inputBuffer.float.toDouble()
                    buf[ch] = if (sample.isFinite()) sample else 0.0
                }
            } else {
                for (ch in 0 until channels) {
                    buf[ch] = inputBuffer.short.toDouble() / INT16_INPUT_SCALE
                }
            }

            // Stage 1: 5-band Biquad EQ
            for (b in 0 until BAND_COUNT) {
                if (abs(curEqDb[b]) > ACTIVE_DB_EPS) {
                    val filter = eqFilters[b]
                    for (ch in 0 until channels) {
                        buf[ch] = filter.process(ch, buf[ch])
                    }
                }
            }

            // Stage 2: Bass Boost Low-Shelf
            if (abs(curBassDb) > ACTIVE_DB_EPS) {
                for (ch in 0 until channels) {
                    buf[ch] = bassFilter.process(ch, buf[ch])
                }
            }

            // Stage 3: Stereo Widener / Virtualizer (Mid/Side matrix, stereo only)
            if (channels == 2 && curVirtWidth > ACTIVE_WIDTH_EPS) {
                val mid = 0.5 * (buf[0] + buf[1])
                val side = 0.5 * (buf[0] - buf[1])
                val widthFactor = 1.0 + curVirtWidth
                buf[0] = mid + side * widthFactor
                buf[1] = mid - side * widthFactor
            }

            // Stage 4 + Stage 5: Synchronous Loudness + Auto-Headroom + C1 tanh soft-clipper limiter
            val gain = cachedNetGain
            if (isFloat) {
                for (ch in 0 until channels) {
                    val limited = applySoftLimiter(buf[ch] * gain)
                    out.putFloat(limited.toFloat())
                }
            } else {
                for (ch in 0 until channels) {
                    val limited = applySoftLimiter(buf[ch] * gain)
                    val pcm16 = (limited * INT16_OUTPUT_SCALE).roundToInt().coerceIn(-32768, 32767)
                    out.putShort(pcm16.toShort())
                }
            }
        }

        // Preserve any trailing unaligned bytes if present
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }

    override fun onFlush() {
        clearAllFilterStates()
        filtersDirty = false
        val latest = targetConfig.get()
        lastObservedConfig = latest
        snapAllParametersTo(latest)
    }

    override fun onReset() {
        clearAllFilterStates()
        filtersDirty = false
        sampleRate = 0
        channelCount = 0
        pcmEncoding = C.ENCODING_INVALID
        frameBuf = DoubleArray(0)
        remainingRampFrames = 0
        lastObservedConfig = null
        // Intentionally preserve targetConfig across PlaybackService recreation!
    }

    private fun beginRampToward(config: DspTargetConfig) {
        fillTargetArrays(config)
        val n = rampSamples.toDouble()
        for (i in 0 until BAND_COUNT) {
            eqDbStep[i] = (targetEqDb[i] - curEqDb[i]) / n
        }
        bassDbStep = (targetBassDb - curBassDb) / n
        virtWidthStep = (targetVirtWidth - curVirtWidth) / n
        loudnessDbStep = (targetLoudnessDb - curLoudnessDb) / n
        headroomDbStep = (targetHeadroomDb - curHeadroomDb) / n
        remainingRampFrames = rampSamples
    }

    private fun advanceRampOneFrame() {
        remainingRampFrames--
        val isFinal = remainingRampFrames == 0
        for (i in 0 until BAND_COUNT) {
            val prev = curEqDb[i]
            val next = if (isFinal) targetEqDb[i] else prev + eqDbStep[i]
            curEqDb[i] = next
            if (next != prev) {
                eqFilters[i].updateGainDb(next)
            }
        }

        val prevBass = curBassDb
        curBassDb = if (isFinal) targetBassDb else prevBass + bassDbStep
        if (curBassDb != prevBass) {
            bassFilter.updateGainDb(curBassDb)
        }

        curVirtWidth = if (isFinal) targetVirtWidth else curVirtWidth + virtWidthStep

        val prevLoud = curLoudnessDb
        val prevHead = curHeadroomDb
        curLoudnessDb = if (isFinal) targetLoudnessDb else prevLoud + loudnessDbStep
        curHeadroomDb = if (isFinal) targetHeadroomDb else prevHead + headroomDbStep
        if (curLoudnessDb != prevLoud || curHeadroomDb != prevHead) {
            recomputeCachedNetGain()
        }
    }

    private fun snapAllParametersTo(config: DspTargetConfig) {
        fillTargetArrays(config)
        for (i in 0 until BAND_COUNT) {
            curEqDb[i] = targetEqDb[i]
            eqFilters[i].updateGainDb(curEqDb[i])
        }
        curBassDb = targetBassDb
        bassFilter.updateGainDb(curBassDb)
        curVirtWidth = targetVirtWidth
        curLoudnessDb = targetLoudnessDb
        curHeadroomDb = targetHeadroomDb
        recomputeCachedNetGain()
        remainingRampFrames = 0
    }

    private fun fillTargetArrays(config: DspTargetConfig) {
        for (i in 0 until BAND_COUNT) {
            targetEqDb[i] = if (config.eqEnabled) {
                val mb = config.eqBandLevelsMb.getOrElse(i) { 0 }.coerceIn(-1500, 1500)
                mb / 100.0
            } else {
                0.0
            }
        }
        targetBassDb = if (config.bassBoostEnabled && config.bassBoostStrength > 0) {
            (config.bassBoostStrength.coerceIn(0, EqualizerPresetCalculator.MAX_BASS_STRENGTH) /
                EqualizerPresetCalculator.MAX_BASS_STRENGTH.toDouble()) * MAX_BASS_BOOST_DB
        } else {
            0.0
        }
        targetVirtWidth = if (config.virtualizerEnabled && config.virtualizerStrength > 0) {
            (config.virtualizerStrength.coerceIn(0, EqualizerPresetCalculator.MAX_VIRTUALIZER_STRENGTH) /
                EqualizerPresetCalculator.MAX_VIRTUALIZER_STRENGTH.toDouble()) * MAX_VIRTUALIZER_EXTRA_WIDTH
        } else {
            0.0
        }
        targetLoudnessDb = if (config.loudnessEnabled && config.loudnessTargetGainMb > 0) {
            val clampedMb = config.loudnessTargetGainMb.coerceIn(0, EqualizerPresetCalculator.MAX_LOUDNESS_GAIN_MB)
            clampedMb / 100.0
        } else {
            0.0
        }
        targetHeadroomDb = if (config.autoHeadroomEnabled && !config.isEffectivelyBypassed()) {
            val lin = config.headroomLinearGain.coerceIn(EqualizerPresetCalculator.MIN_HEADROOM_GAIN, 1.0f).toDouble()
            20.0 * (ln(lin) / LN_10)
        } else {
            0.0
        }
    }

    private fun recomputeCachedNetGain() {
        cachedNetGain = 10.0.pow((curLoudnessDb + curHeadroomDb) / 20.0)
    }

    private fun areAllSmoothedZero(): Boolean {
        for (i in 0 until BAND_COUNT) {
            if (abs(curEqDb[i]) > ACTIVE_DB_EPS) return false
        }
        return abs(curBassDb) <= ACTIVE_DB_EPS &&
            curVirtWidth <= ACTIVE_WIDTH_EPS &&
            abs(curLoudnessDb) <= ACTIVE_DB_EPS &&
            abs(curHeadroomDb) <= ACTIVE_DB_EPS
    }

    private fun clearAllFilterStates() {
        for (i in 0 until BAND_COUNT) {
            eqFilters[i].clearState()
        }
        bassFilter.clearState()
    }

    private fun applySoftLimiter(sample: Double): Double {
        if (!sample.isFinite()) return 0.0
        val absVal = abs(sample)
        if (absVal <= LIMITER_KNEE) return sample
        val excess = (absVal - LIMITER_KNEE) / LIMITER_HEADROOM
        val shaped = LIMITER_KNEE + LIMITER_HEADROOM * tanh(excess)
        val signed = if (sample >= 0.0) shaped else -shaped
        return signed.coerceIn(-1.0, 1.0)
    }

    private enum class FilterKind {
        LOW_SHELF,
        PEAKING,
        HIGH_SHELF,
    }

    /**
     * Normalized Direct Form II Transposed biquad filter with precomputed angular trig constants
     * so per-sample gain ramping avoids expensive `sin`/`cos` calls.
     */
    private class BiquadFilter {
        private var kind: FilterKind = FilterKind.PEAKING
        private var cosW0: Double = 1.0
        private var sinW0: Double = 0.0
        private var alphaPeaking: Double = 0.0
        private var shelfFactor: Double = 0.0

        private var b0: Double = 1.0
        private var b1: Double = 0.0
        private var b2: Double = 0.0
        private var a1: Double = 0.0
        private var a2: Double = 0.0

        private var z1: DoubleArray = DoubleArray(0)
        private var z2: DoubleArray = DoubleArray(0)

        fun configure(
            kind: FilterKind,
            freqHz: Double,
            sampleRate: Double,
            qOrSlope: Double,
            channels: Int,
        ) {
            this.kind = kind
            val w0 = 2.0 * PI * (freqHz / sampleRate)
            cosW0 = cos(w0)
            sinW0 = sin(w0)
            alphaPeaking = sinW0 / (2.0 * qOrSlope)
            // For shelving filters RBJ defines: alpha = (sinW0/2) * sqrt((A + 1/A)*(1/S - 1) + 2)
            shelfFactor = (1.0 / qOrSlope) - 1.0
            if (z1.size != channels) {
                z1 = DoubleArray(channels)
                z2 = DoubleArray(channels)
            } else {
                clearState()
            }
            updateGainDb(0.0)
        }

        fun updateGainDb(gainDb: Double) {
            if (abs(gainDb) <= ACTIVE_DB_EPS) {
                b0 = 1.0
                b1 = 0.0
                b2 = 0.0
                a1 = 0.0
                a2 = 0.0
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            when (kind) {
                FilterKind.PEAKING -> {
                    val alpha = alphaPeaking
                    val rb0 = 1.0 + alpha * a
                    val rb1 = -2.0 * cosW0
                    val rb2 = 1.0 - alpha * a
                    val ra0 = 1.0 + alpha / a
                    val ra1 = -2.0 * cosW0
                    val ra2 = 1.0 - alpha / a
                    val invA0 = 1.0 / ra0
                    b0 = rb0 * invA0
                    b1 = rb1 * invA0
                    b2 = rb2 * invA0
                    a1 = ra1 * invA0
                    a2 = ra2 * invA0
                }
                FilterKind.LOW_SHELF -> {
                    val sqrtA = sqrt(a)
                    val alpha = (sinW0 * 0.5) * sqrt(((a + 1.0 / a) * shelfFactor + 2.0).coerceAtLeast(0.0))
                    val twoSqrtAAlpha = 2.0 * sqrtA * alpha
                    val rb0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    val rb1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                    val rb2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    val ra0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                    val ra1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                    val ra2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                    val invA0 = 1.0 / ra0
                    b0 = rb0 * invA0
                    b1 = rb1 * invA0
                    b2 = rb2 * invA0
                    a1 = ra1 * invA0
                    a2 = ra2 * invA0
                }
                FilterKind.HIGH_SHELF -> {
                    val sqrtA = sqrt(a)
                    val alpha = (sinW0 * 0.5) * sqrt(((a + 1.0 / a) * shelfFactor + 2.0).coerceAtLeast(0.0))
                    val twoSqrtAAlpha = 2.0 * sqrtA * alpha
                    val rb0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    val rb1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                    val rb2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    val ra0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                    val ra1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                    val ra2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                    val invA0 = 1.0 / ra0
                    b0 = rb0 * invA0
                    b1 = rb1 * invA0
                    b2 = rb2 * invA0
                    a1 = ra1 * invA0
                    a2 = ra2 * invA0
                }
            }
        }

        fun process(channel: Int, x: Double): Double {
            val y = b0 * x + z1[channel]
            val nextZ1 = b1 * x - a1 * y + z2[channel]
            val nextZ2 = b2 * x - a2 * y
            z1[channel] = if (nextZ1.isFinite()) nextZ1 else 0.0
            z2[channel] = if (nextZ2.isFinite()) nextZ2 else 0.0
            return if (y.isFinite()) y else 0.0
        }

        fun clearState() {
            z1.fill(0.0)
            z2.fill(0.0)
        }
    }

    companion object {
        const val BAND_COUNT = 5
        const val RAMP_DURATION_SEC = 0.020 // 20 ms synchronous ramp (within 15..30 ms)
        const val MAX_BASS_BOOST_DB = 6.0
        const val MAX_VIRTUALIZER_EXTRA_WIDTH = 0.65 // width factor 1.0..1.65x
        const val LIMITER_KNEE = 0.85
        private const val LIMITER_HEADROOM = 1.0 - LIMITER_KNEE
        private const val BASS_BOOST_FREQ_HZ = 95.0
        private const val BASS_BOOST_SLOPE = 0.85
        private const val EQ_PEAKING_Q = 1.0
        private const val EQ_SHELF_SLOPE = 1.0
        private const val ACTIVE_DB_EPS = 1e-4
        private const val ACTIVE_WIDTH_EPS = 1e-5
        private const val INT16_INPUT_SCALE = 32768.0
        private const val INT16_OUTPUT_SCALE = 32767.0
        private val LN_10 = ln(10.0)
        private val EQ_CENTER_FREQS_HZ = doubleArrayOf(60.0, 230.0, 910.0, 3600.0, 14000.0)
    }
}
