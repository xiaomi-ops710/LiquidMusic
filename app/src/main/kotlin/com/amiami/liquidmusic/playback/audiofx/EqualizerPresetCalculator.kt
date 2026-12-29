package com.amiami.liquidmusic.playback.audiofx

import com.amiami.liquidmusic.domain.model.EqualizerPreset
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Pure Kotlin EQ preset curve generator, hardware-band interpolator, and frequency label formatter.
 */
object EqualizerPresetCalculator {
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
