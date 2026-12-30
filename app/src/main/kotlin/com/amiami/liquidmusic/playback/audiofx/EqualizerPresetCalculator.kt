package com.amiami.liquidmusic.playback.audiofx

import com.amiami.liquidmusic.domain.model.EqualizerPreset
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Result of automatic digital headroom calculation to prevent 0 dBFS clipping when positive
 * EQ / BassBoost / Virtualizer / LoudnessEnhancer gain is active.
 */
data class HeadroomAdjustment(
    /** Negative attenuation in dB (e.g. `-4.5f`), or `0f` when unity gain (`1.0f`). */
    val attenuationDb: Float = 0f,
    /** Linear pre-effect volume multiplier clamped safely within `MIN_HEADROOM_GAIN..1.0f`. */
    val linearGain: Float = 1.0f,
    /** Raw estimated peak boost in dB before safety clamping. */
    val estimatedPeakBoostDb: Float = 0f,
)

/**
 * Pure Kotlin EQ preset curve generator, hardware-band interpolator, frequency label formatter,
 * and automatic anti-clipping headroom calculator.
 */
object EqualizerPresetCalculator {
    const val MIN_HEADROOM_GAIN = 0.15f
    const val MAX_LOUDNESS_GAIN_MB = 600
    const val MAX_BASS_STRENGTH = 1000
    const val MAX_VIRTUALIZER_STRENGTH = 1000

    val DEFAULT_BAND_FREQUENCIES_HZ: List<Int> = listOf(60, 230, 910, 3600, 14000)
    val TEN_BAND_FREQUENCIES_HZ: List<Int> = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    private val PRESET_GAINS_MB: Map<EqualizerPreset, List<Int>> = mapOf(
        EqualizerPreset.FLAT to listOf(0, 0, 0, 0, 0),
        EqualizerPreset.ROCK to listOf(450, 250, -100, 300, 450),
        EqualizerPreset.POP to listOf(-100, 250, 400, 200, -100),
        EqualizerPreset.JAZZ to listOf(300, 200, -150, 200, 350),
        EqualizerPreset.CLASSICAL to listOf(350, 250, 0, 150, 300),
        EqualizerPreset.BASS_BOOST to listOf(600, 400, 100, 0, 0),
        EqualizerPreset.VOCAL to listOf(-150, 100, 450, 350, 100),
        EqualizerPreset.EDM to listOf(550, 350, -100, 300, 500),
        EqualizerPreset.HIP_HOP to listOf(600, 450, 0, 150, 300),
        EqualizerPreset.ACOUSTIC to listOf(250, 200, 150, 300, 200),
        EqualizerPreset.TREBLE_BOOST to listOf(0, 0, 100, 400, 600),
        EqualizerPreset.NIGHT to listOf(-250, 150, 300, 100, -300),
    )

    /**
     * Computes a safe linear pre-effect headroom gain (`0.15f..1.0f`) to keep summed peaks under
     * 0 dBFS across 5-band EQ positive boost, BassBoost, Virtualizer, and LoudnessEnhancer.
     *
     * - Returns unity (`1.0f`, `0.0 dB`) when [autoHeadroomEnabled] is false or no positive boost
     *   is active (all OFF, Flat, or negative-only EQ cuts).
     * - Accounts for multi-band IIR overlap (+0.35 dB per additional positive band, up to +1.5 dB),
     *   BassBoost low-shelf peak rise (up to +6.0 dB), Virtualizer stereo sum rise (up to +1.5 dB),
     *   and LoudnessEnhancer drive headroom (55% of target dB, capped at +6.0 dB = 600 mB).
     */
    fun computeAutoHeadroom(
        autoHeadroomEnabled: Boolean,
        equalizerEnabled: Boolean,
        bandLevelsMb: List<Int>,
        bassBoostEnabled: Boolean,
        bassBoostStrength: Int,
        virtualizerEnabled: Boolean,
        virtualizerStrength: Int,
        loudnessEnabled: Boolean,
        loudnessTargetGainMb: Int,
    ): HeadroomAdjustment {
        if (!autoHeadroomEnabled) {
            return HeadroomAdjustment(attenuationDb = 0f, linearGain = 1.0f, estimatedPeakBoostDb = 0f)
        }

        val eqBoostDb = if (equalizerEnabled && bandLevelsMb.isNotEmpty()) {
            val maxPositiveMb = bandLevelsMb.maxOrNull()?.coerceAtLeast(0) ?: 0
            if (maxPositiveMb > 0) {
                val positiveCount = bandLevelsMb.count { it > 0 }
                val overlapMarginDb = ((positiveCount - 1).coerceAtLeast(0) * 0.35f).coerceAtMost(1.5f)
                (maxPositiveMb / 100f) + overlapMarginDb
            } else {
                0f
            }
        } else {
            0f
        }

        val bassBoostDb = if (bassBoostEnabled && bassBoostStrength > 0) {
            (bassBoostStrength.coerceIn(0, MAX_BASS_STRENGTH) / MAX_BASS_STRENGTH.toFloat()) * 6.0f
        } else {
            0f
        }

        val virtualizerDb = if (virtualizerEnabled && virtualizerStrength > 0) {
            (virtualizerStrength.coerceIn(0, MAX_VIRTUALIZER_STRENGTH) / MAX_VIRTUALIZER_STRENGTH.toFloat()) * 1.5f
        } else {
            0f
        }

        val loudnessDb = if (loudnessEnabled && loudnessTargetGainMb > 0) {
            val clampedMb = loudnessTargetGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
            (clampedMb / 100f) * 0.55f
        } else {
            0f
        }

        val estimatedPeakDb = (eqBoostDb + bassBoostDb + virtualizerDb + loudnessDb).coerceAtLeast(0f)
        if (estimatedPeakDb <= 0.001f) {
            return HeadroomAdjustment(attenuationDb = 0f, linearGain = 1.0f, estimatedPeakBoostDb = 0f)
        }

        val rawLinear = 10.0.pow(-estimatedPeakDb / 20.0).toFloat()
        val clampedLinear = rawLinear.coerceIn(MIN_HEADROOM_GAIN, 1.0f)
        val effectiveAttenuationDb = (20.0 * log10(clampedLinear.toDouble())).toFloat()
            .let { if (it > -0.05f) 0f else it }

        return HeadroomAdjustment(
            attenuationDb = effectiveAttenuationDb,
            linearGain = clampedLinear,
            estimatedPeakBoostDb = estimatedPeakDb,
        )
    }

    /**
     * Computes band levels (in millibels) for [preset] mapped onto [bandFrequenciesHz] using
     * log-frequency linear interpolation when the device exposes a band count other than 5,
     * clamped to `[minLevelMb, maxLevelMb]`.
     */
    fun computePresetLevelsMb(
        preset: EqualizerPreset,
        bandFrequenciesHz: List<Int>,
        minLevelMb: Int,
        maxLevelMb: Int,
    ): List<Int> {
        if (bandFrequenciesHz.isEmpty()) return emptyList()
        val template = PRESET_GAINS_MB[preset] ?: PRESET_GAINS_MB.getValue(EqualizerPreset.FLAT)
        val lowBound = minOf(minLevelMb, maxLevelMb)
        val highBound = maxOf(minLevelMb, maxLevelMb)

        if (bandFrequenciesHz.size == DEFAULT_BAND_FREQUENCIES_HZ.size &&
            bandFrequenciesHz == DEFAULT_BAND_FREQUENCIES_HZ
        ) {
            return template.map { it.coerceIn(lowBound, highBound) }
        }

        val refLogs = DEFAULT_BAND_FREQUENCIES_HZ.map { ln(it.toDouble()) }
        return bandFrequenciesHz.map { hz ->
            val safeHz = hz.coerceAtLeast(1)
            val targetLog = ln(safeHz.toDouble())
            val interpolated = when {
                targetLog <= refLogs.first() -> template.first().toDouble()
                targetLog >= refLogs.last() -> template.last().toDouble()
                else -> {
                    var result = 0.0
                    for (i in 0 until refLogs.lastIndex) {
                        val left = refLogs[i]
                        val right = refLogs[i + 1]
                        if (targetLog in left..right) {
                            val ratio = if (right > left) (targetLog - left) / (right - left) else 0.0
                            result = template[i] + (template[i + 1] - template[i]) * ratio
                            break
                        }
                    }
                    result
                }
            }
            interpolated.roundToInt().coerceIn(lowBound, highBound)
        }
    }

    fun formatFrequencyLabel(hz: Int): String {
        val safeHz = hz.coerceAtLeast(0)
        return if (safeHz >= 1000) {
            val khz = safeHz / 1000.0
            if (safeHz % 1000 == 0) {
                "${safeHz / 1000} kHz"
            } else {
                val rounded = (khz * 10.0).roundToInt() / 10.0
                if (rounded == rounded.toInt().toDouble()) {
                    "${rounded.toInt()} kHz"
                } else {
                    "$rounded kHz"
                }
            }
        } else {
            "$safeHz Hz"
        }
    }
}
