package com.amiami.liquidmusic.playback

import android.media.AudioDeviceInfo
import androidx.media3.common.PlaybackException
import com.amiami.liquidmusic.playback.output.AudioOutputDevice
import com.amiami.liquidmusic.playback.output.AudioOutputType
import com.amiami.liquidmusic.playback.output.OutputSwitcherController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class QueueAndCrossfadeLogicTest {

    @Test
    fun previousButtonFollowsThreeSecondRestartRule() {
        assertEquals(
            PreviousAction.RESTART_CURRENT,
            QueueAndCrossfadeLogic.decidePreviousAction(positionMs = 3_001L, currentIndex = 2, hasPreviousInPlayer = true),
        )
        assertEquals(
            PreviousAction.SKIP_TO_PREVIOUS,
            QueueAndCrossfadeLogic.decidePreviousAction(positionMs = 3_000L, currentIndex = 2, hasPreviousInPlayer = true),
        )
        assertEquals(
            PreviousAction.RESTART_CURRENT,
            QueueAndCrossfadeLogic.decidePreviousAction(positionMs = 500L, currentIndex = 0, hasPreviousInPlayer = false),
        )
    }

    @Test
    fun crossfadeEnvelopeRespectsDisabledShortTracksAndFadeFloors() {
        // Disabled (gapless mode) always returns 1.0f
        assertEquals(
            1.0f,
            CrossfadeEnvelope.computeVolumeMultiplier(0L, 180_000L, crossfadeEnabled = false, crossfadeDurationSec = 3.5f),
            0.001f,
        )
        // Tracks shorter than 12s always return 1.0f
        assertEquals(
            1.0f,
            CrossfadeEnvelope.computeVolumeMultiplier(100L, 10_000L, crossfadeEnabled = true, crossfadeDurationSec = 3.5f),
            0.001f,
        )
        // Start of track clamps to fade-in floor 0.25f
        assertEquals(
            0.25f,
            CrossfadeEnvelope.computeVolumeMultiplier(0L, 60_000L, crossfadeEnabled = true, crossfadeDurationSec = 3.5f),
            0.001f,
        )
        // Middle of track is full volume
        assertEquals(
            1.0f,
            CrossfadeEnvelope.computeVolumeMultiplier(30_000L, 60_000L, crossfadeEnabled = true, crossfadeDurationSec = 3.5f),
            0.001f,
        )
        // Near end ramps down to fade-out floor 0.12f
        val midFadeOut = CrossfadeEnvelope.computeVolumeMultiplier(
            positionMs = 58_000L,
            durationMs = 60_000L,
            crossfadeEnabled = true,
            crossfadeDurationSec = 4.0f,
        )
        assertEquals(0.5f, midFadeOut, 0.01f)
        assertEquals(
            0.12f,
            CrossfadeEnvelope.computeVolumeMultiplier(60_000L, 60_000L, crossfadeEnabled = true, crossfadeDurationSec = 4.0f),
            0.001f,
        )
    }

    @Test
    fun classifiesRetryableAndNonRetryableYouTubePlaybackErrors() {
        assertTrue(PlaybackErrorClassifier.isRetryableHttpStatus(403))
        assertTrue(PlaybackErrorClassifier.isRetryableHttpStatus(404))
        assertTrue(PlaybackErrorClassifier.isRetryableHttpStatus(410))
        assertTrue(PlaybackErrorClassifier.isRetryableHttpStatus(429))
        assertTrue(PlaybackErrorClassifier.isRetryableHttpStatus(503))
        assertFalse(PlaybackErrorClassifier.isRetryableHttpStatus(400))
        assertFalse(PlaybackErrorClassifier.isRetryableHttpStatus(401))

        val networkErr = PlaybackException(
            "Network down",
            IOException("timeout"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )
        val decoderErr = PlaybackException(
            "Decoder init failed",
            IllegalStateException("codec"),
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )

        assertTrue(PlaybackErrorClassifier.isRetryableYouTubeError(networkErr))
        assertFalse(PlaybackErrorClassifier.isRetryableYouTubeError(decoderErr))
    }

    @Test
    fun selectsHighestPriorityAudioOutputDevice() {
        assertEquals(AudioOutputType.BLUETOOTH, OutputSwitcherController.classifyAudioDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(AudioOutputType.USB_AUDIO, OutputSwitcherController.classifyAudioDeviceType(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(AudioOutputType.WIRED_HEADSET, OutputSwitcherController.classifyAudioDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertEquals(AudioOutputType.SPEAKER, OutputSwitcherController.classifyAudioDeviceType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))

        val speaker = AudioOutputDevice(1, "Phone Speaker", AudioOutputType.SPEAKER)
        val wired = AudioOutputDevice(2, "Wired", AudioOutputType.WIRED_HEADSET)
        val usb = AudioOutputDevice(3, "USB DAC", AudioOutputType.USB_AUDIO)
        val bt = AudioOutputDevice(4, "WH-1000XM5", AudioOutputType.BLUETOOTH)

        assertEquals(bt, OutputSwitcherController.selectPreferredOutput(listOf(speaker, wired, usb, bt)))
        assertEquals(usb, OutputSwitcherController.selectPreferredOutput(listOf(speaker, wired, usb)))
        assertEquals(wired, OutputSwitcherController.selectPreferredOutput(listOf(speaker, wired)))
        assertEquals(AudioOutputType.SPEAKER, OutputSwitcherController.selectPreferredOutput(emptyList()).type)
    }

    @Test
    fun queueReorderHelperRecoversForwardBackwardAndNoOpMoves() {
        val base = listOf("a", "b", "c", "d", "e")
        assertEquals(1 to 3, QueueReorderHelper.findSingleMove(base, listOf("a", "c", "d", "b", "e")))
        assertEquals(4 to 0, QueueReorderHelper.findSingleMove(base, listOf("e", "a", "b", "c", "d")))
        assertEquals(null, QueueReorderHelper.findSingleMove(base, base))
        assertEquals(null, QueueReorderHelper.findSingleMove(listOf("a"), listOf("a")))
        assertEquals(null, QueueReorderHelper.findSingleMove(base, listOf("a", "b")))
    }
}
