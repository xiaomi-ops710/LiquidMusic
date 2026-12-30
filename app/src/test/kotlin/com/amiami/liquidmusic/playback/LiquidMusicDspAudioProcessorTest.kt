package com.amiami.liquidmusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.amiami.liquidmusic.playback.audiofx.DspTargetConfig
import com.amiami.liquidmusic.playback.audiofx.EqualizerPresetCalculator
import com.amiami.liquidmusic.playback.audiofx.LiquidMusicDspAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class LiquidMusicDspAudioProcessorTest {

    private fun floatBufferOf(samples: FloatArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder()).apply {
            samples.forEach { putFloat(it) }
            flip()
        }

    private fun readFloatSamples(buffer: ByteBuffer): FloatArray {
        val dup = buffer.duplicate().order(ByteOrder.nativeOrder())
        val count = dup.remaining() / 4
        return FloatArray(count) { dup.float }
    }

    private fun pcm16BufferOf(samples: ShortArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder()).apply {
            samples.forEach { putShort(it) }
            flip()
        }

    private fun readPcm16Samples(buffer: ByteBuffer): ShortArray {
        val dup = buffer.duplicate().order(ByteOrder.nativeOrder())
        val count = dup.remaining() / 2
        return ShortArray(count) { dup.short }
    }

    private fun generateStereoSine(
        frames: Int,
        sampleRate: Int,
        freqHz: Double,
        amplitude: Double = 0.5,
        phaseOffsetRad: Double = 0.0,
    ): FloatArray {
        val out = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val t = i.toDouble() / sampleRate.toDouble()
            out[i * 2] = (amplitude * sin(2.0 * PI * freqHz * t)).toFloat()
            out[i * 2 + 1] = (amplitude * sin(2.0 * PI * freqHz * t + phaseOffsetRad)).toFloat()
        }
        return out
    }

    private fun rms(samples: FloatArray, startFrame: Int, endFrame: Int, channels: Int): Double {
        var sumSq = 0.0
        var count = 0
        for (i in startFrame until endFrame) {
            for (ch in 0 until channels) {
                val s = samples[i * channels + ch].toDouble()
                sumSq += s * s
                count++
            }
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    @Test
    fun allOffAndFlatAreBitExactPassThroughForFloatAndPcm16() {
        val processor = LiquidMusicDspAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        processor.updateConfig(DspTargetConfig())

        val inputFloat = generateStereoSine(512, 48_000, 440.0, 0.72)
        processor.queueInput(floatBufferOf(inputFloat))
        val outFloat = readFloatSamples(processor.output)
        assertEquals(inputFloat.size, outFloat.size)
        for (i in inputFloat.indices) {
            assertEquals("Float bypass mismatch at $i", inputFloat[i], outFloat[i], 0.0f)
        }

        // PCM_16BIT exact bypass check
        processor.reset()
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        val inputPcm16 = ShortArray(512 * 2) { idx ->
            (18000.0 * sin(2.0 * PI * 1000.0 * (idx / 2) / 44_100.0)).toInt().toShort()
        }
        processor.queueInput(pcm16BufferOf(inputPcm16))
        val outPcm16 = readPcm16Samples(processor.output)
        assertEquals(inputPcm16.size, outPcm16.size)
        for (i in inputPcm16.indices) {
            assertEquals("PCM16 bypass mismatch at $i", inputPcm16[i], outPcm16[i])
        }
    }

    @Test
    fun onOffTransitionRampsSmoothlyWithoutAdjacentSampleSpikeOrMomentaryBlast() {
        val sr = 48_000
        val processor = LiquidMusicDspAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        processor.updateConfig(DspTargetConfig())

        val chunkFrames = 2400 // 50 ms per chunk (ramp is 20 ms = 960 frames)
        val quietInput = generateStereoSine(chunkFrames, sr, 440.0, amplitude = 0.28)
        processor.queueInput(floatBufferOf(quietInput))
        val baseline = readFloatSamples(processor.output)

        // Compute max adjacent-sample delta of clean input as reference slope
        var maxInputDelta = 0f
        for (i in 1 until chunkFrames) {
            val d = abs(baseline[i * 2] - baseline[(i - 1) * 2])
            if (d > maxInputDelta) maxInputDelta = d
        }

        // Turn ON aggressive EQ (+12dB low), BassBoost 100%, Loudness +6dB, Auto-Headroom ON
        val onBands = listOf(1200, 600, 0, 0, 300)
        val onHeadroom = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = true,
            bandLevelsMb = onBands,
            bassBoostEnabled = true,
            bassBoostStrength = 1000,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
            loudnessEnabled = true,
            loudnessTargetGainMb = 600,
        )
        processor.updateConfig(
            DspTargetConfig(
                eqEnabled = true,
                eqBandLevelsMb = onBands,
                bassBoostEnabled = true,
                bassBoostStrength = 1000,
                loudnessEnabled = true,
                loudnessTargetGainMb = 600,
                autoHeadroomEnabled = true,
                headroomLinearGain = onHeadroom.linearGain,
            ),
        )
        val onInput = generateStereoSine(chunkFrames, sr, 440.0, amplitude = 0.28)
        processor.queueInput(floatBufferOf(onInput))
        val duringOn = readFloatSamples(processor.output)

        // Turn ALL OFF abruptly
        processor.updateConfig(DspTargetConfig())
        val offInput = generateStereoSine(chunkFrames, sr, 440.0, amplitude = 0.28)
        processor.queueInput(floatBufferOf(offInput))
        val duringOff = readFloatSamples(processor.output)

        // Verify adjacent-sample continuity (no click/discontinuity across ON or OFF edge)
        val stitchOnEdge = abs(duringOn[0] - baseline[(chunkFrames - 1) * 2])
        val stitchOffEdge = abs(duringOff[0] - duringOn[(chunkFrames - 1) * 2])
        assertTrue("ON edge discontinuity $stitchOnEdge too high (ref=$maxInputDelta)", stitchOnEdge < 0.08f)
        assertTrue("OFF edge discontinuity $stitchOffEdge too high (ref=$maxInputDelta)", stitchOffEdge < 0.08f)

        var maxOnDelta = 0f
        var maxOffDelta = 0f
        var maxOnPeak = 0f
        for (i in 1 until chunkFrames) {
            maxOnDelta = maxOf(maxOnDelta, abs(duringOn[i * 2] - duringOn[(i - 1) * 2]))
            maxOffDelta = maxOf(maxOffDelta, abs(duringOff[i * 2] - duringOff[(i - 1) * 2]))
            maxOnPeak = maxOf(maxOnPeak, abs(duringOn[i * 2]))
        }
        assertTrue("Excessive ON sample jump: $maxOnDelta (ref=$maxInputDelta)", maxOnDelta < 0.08f)
        assertTrue("Excessive OFF sample jump: $maxOffDelta (ref=$maxInputDelta)", maxOffDelta < 0.08f)

        // Verify steady-state ON peak does NOT overshoot relative to ramp start (no momentary blast)
        val steadyPeak = (1200 until chunkFrames).maxOf { abs(duringOn[it * 2]) }
        val earlyRampPeak = (0 until 480).maxOf { abs(duringOn[it * 2]) }
        assertTrue(
            "Early ramp peak ($earlyRampPeak) must not jump dramatically over steady/baseline (steady=$steadyPeak, max=$maxOnPeak)",
            earlyRampPeak <= maxOf(steadyPeak, 0.28f) * 1.15f,
        )
    }

    @Test
    fun extremeBoostPlusLoudnessAlwaysStaysWithinUnitBoundsWithAndWithoutHeadroom() {
        val sr = 48_000
        val frames = 4800
        val hotSignal = FloatArray(frames * 2) { idx ->
            val frame = idx / 2
            val t = frame.toDouble() / sr
            val s = 0.55 * sin(2.0 * PI * 60.0 * t) + 0.43 * sin(2.0 * PI * 1000.0 * t)
            s.toFloat()
        }
        val extremeBands = listOf(1500, 1500, 1500, 1500, 1500)

        // With Auto-Headroom ON
        val withHr = LiquidMusicDspAudioProcessor()
        withHr.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        val hr = EqualizerPresetCalculator.computeAutoHeadroom(
            autoHeadroomEnabled = true,
            equalizerEnabled = true,
            bandLevelsMb = extremeBands,
            bassBoostEnabled = true,
            bassBoostStrength = 1000,
            virtualizerEnabled = true,
            virtualizerStrength = 1000,
            loudnessEnabled = true,
            loudnessTargetGainMb = 600,
        )
        withHr.updateConfig(
            DspTargetConfig(
                eqEnabled = true,
                eqBandLevelsMb = extremeBands,
                bassBoostEnabled = true,
                bassBoostStrength = 1000,
                virtualizerEnabled = true,
                virtualizerStrength = 1000,
                loudnessEnabled = true,
                loudnessTargetGainMb = 600,
                autoHeadroomEnabled = true,
                headroomLinearGain = hr.linearGain,
            ),
        )
        withHr.queueInput(floatBufferOf(hotSignal))
        val outWithHr = readFloatSamples(withHr.output)
        for (s in outWithHr) {
            assertTrue("Non-finite output detected", s.isFinite())
            assertTrue("Output exceeded [-1, 1] with headroom ON: $s", s in -1.0f..1.0f)
        }

        // With Auto-Headroom OFF (soft limiter still strictly caps to [-1, 1])
        val withoutHr = LiquidMusicDspAudioProcessor()
        withoutHr.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        withoutHr.updateConfig(
            DspTargetConfig(
                eqEnabled = true,
                eqBandLevelsMb = extremeBands,
                bassBoostEnabled = true,
                bassBoostStrength = 1000,
                virtualizerEnabled = true,
                virtualizerStrength = 1000,
                loudnessEnabled = true,
                loudnessTargetGainMb = 600,
                autoHeadroomEnabled = false,
                headroomLinearGain = 1.0f,
            ),
        )
        withoutHr.queueInput(floatBufferOf(hotSignal))
        val outWithoutHr = readFloatSamples(withoutHr.output)
        for (s in outWithoutHr) {
            assertTrue("Non-finite output detected", s.isFinite())
            assertTrue("Output exceeded [-1, 1] with headroom OFF: $s", s in -1.0f..1.0f)
        }

        val rmsWithHr = rms(outWithHr, 2000, frames, 2)
        val rmsWithoutHr = rms(outWithoutHr, 2000, frames, 2)
        assertTrue(
            "Auto-headroom ON ($rmsWithHr) should attenuate level compared to OFF ($rmsWithoutHr)",
            rmsWithHr < rmsWithoutHr,
        )
    }

    @Test
    fun supports44kAnd48kStereoAndMonoAndClearsRingingOnFlush() {
        for (sr in listOf(44_100, 48_000)) {
            for (ch in listOf(1, 2)) {
                val processor = LiquidMusicDspAudioProcessor()
                processor.configure(AudioProcessor.AudioFormat(sr, ch, C.ENCODING_PCM_FLOAT))
                processor.updateConfig(
                    DspTargetConfig(
                        eqEnabled = true,
                        eqBandLevelsMb = listOf(1200, 0, 0, 0, 600),
                        bassBoostEnabled = true,
                        bassBoostStrength = 900,
                        virtualizerEnabled = true,
                        virtualizerStrength = 1000,
                        loudnessEnabled = true,
                        loudnessTargetGainMb = 400,
                        autoHeadroomEnabled = true,
                        headroomLinearGain = 0.5f,
                    ),
                )

                val frames = 1024
                val input = FloatArray(frames * ch) { idx ->
                    val frame = idx / ch
                    val phase = if (ch == 2 && idx % 2 == 1) PI / 3.0 else 0.0
                    (0.45 * sin(2.0 * PI * 75.0 * frame / sr + phase)).toFloat()
                }
                processor.queueInput(floatBufferOf(input))
                val processed = readFloatSamples(processor.output)
                assertEquals(input.size, processed.size)
                assertTrue(processed.all { it.isFinite() && it in -1.0f..1.0f })

                // Flush must clear biquad delay lines so subsequent silence produces exact zero
                processor.flush()
                val silence = FloatArray(256 * ch)
                processor.queueInput(floatBufferOf(silence))
                val afterFlush = readFloatSamples(processor.output)
                assertTrue(
                    "Expected zero ringing after flush for sr=$sr ch=$ch",
                    afterFlush.all { it == 0.0f },
                )

                // Reset must preserve targetConfig across reconfiguration
                processor.reset()
                processor.configure(AudioProcessor.AudioFormat(sr, ch, C.ENCODING_PCM_FLOAT))
                assertTrue(processor.currentConfig().eqEnabled)
                assertEquals(900, processor.currentConfig().bassBoostStrength)
            }
        }
    }

    @Test
    fun eqShelvesAndMidSideVirtualizerShapeSignalAsExpected() {
        val sr = 48_000
        val frames = 4096

        // BassBoost must lift 60 Hz relative to 4 kHz
        val bassProc = LiquidMusicDspAudioProcessor()
        bassProc.updateConfig(
            DspTargetConfig(
                bassBoostEnabled = true,
                bassBoostStrength = 1000,
                autoHeadroomEnabled = false,
            ),
        )
        bassProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        bassProc.queueInput(floatBufferOf(generateStereoSine(frames, sr, 60.0, 0.25)))
        val bassOut60 = readFloatSamples(bassProc.output)
        bassProc.flush()
        bassProc.queueInput(floatBufferOf(generateStereoSine(frames, sr, 4000.0, 0.25)))
        val bassOut4k = readFloatSamples(bassProc.output)
        val rms60 = rms(bassOut60, 1500, frames, 2)
        val rms4k = rms(bassOut4k, 1500, frames, 2)
        assertTrue("Expected 60Hz ($rms60) boosted significantly above 4kHz ($rms4k)", rms60 > rms4k * 1.4)

        // Virtualizer widens L-R difference on stereo out-of-phase signal
        val virtProc = LiquidMusicDspAudioProcessor()
        virtProc.updateConfig(
            DspTargetConfig(
                virtualizerEnabled = true,
                virtualizerStrength = 1000,
                autoHeadroomEnabled = false,
            ),
        )
        virtProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        val stereoIn = generateStereoSine(frames, sr, 500.0, 0.25, phaseOffsetRad = PI / 2.0)
        virtProc.queueInput(floatBufferOf(stereoIn))
        val stereoOut = readFloatSamples(virtProc.output)
        var inSideEnergy = 0.0
        var outSideEnergy = 0.0
        for (i in 1500 until frames) {
            val sIn = 0.5 * (stereoIn[i * 2] - stereoIn[i * 2 + 1])
            val sOut = 0.5 * (stereoOut[i * 2] - stereoOut[i * 2 + 1])
            inSideEnergy += sIn * sIn
            outSideEnergy += sOut * sOut
        }
        assertTrue(
            "Expected stereo side energy ($outSideEnergy) > input ($inSideEnergy)",
            outSideEnergy > inSideEnergy * 2.0,
        )
    }
}
