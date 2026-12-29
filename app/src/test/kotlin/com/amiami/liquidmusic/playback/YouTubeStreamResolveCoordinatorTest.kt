package com.amiami.liquidmusic.playback

import androidx.media3.common.PlaybackException
import com.amiami.liquidmusic.data.remote.youtube.YouTubeDataApiClient
import com.amiami.liquidmusic.data.remote.youtube.YouTubeStreamResolver
import com.amiami.liquidmusic.data.repository.YouTubeRepository
import com.amiami.liquidmusic.data.repository.YouTubeResolutionExhaustedException
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import com.amiami.liquidmusic.playback.source.YouTubeStreamResolveCoordinator
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class YouTubeStreamResolveCoordinatorTest {

    @Test
    fun rotatesClientsOnRetryableErrorsAndRespectsNonRetryableAndExhaustion() = runTest {
        val order = listOf(
            YouTubeClientKind.INNER_TUBE_ANDROID_VR,
            YouTubeClientKind.INNER_TUBE_ANDROID_MUSIC,
            YouTubeClientKind.NEWPIPE_EXTRACTOR,
            YouTubeClientKind.PIPED,
        )
        val fakeResolver = object : YouTubeStreamResolver {
            override val name = "OrderedFake"
            override suspend fun resolveAudioStream(
                videoId: String,
                excludedClients: Set<YouTubeClientKind>,
            ): ResolvedAudioStream? {
                val next = order.firstOrNull { it !in excludedClients } ?: return null
                return ResolvedAudioStream(
                    videoId = videoId,
                    url = "https://cdn.example/${next.name}/$videoId.m4a",
                    mimeType = "audio/mp4",
                    bitrateKbps = 128,
                    client = next,
                )
            }
        }

        val youTubeRepo = YouTubeRepository(
            dataApiClient = YouTubeDataApiClient(OkHttpClient()),
            searchProviders = emptyList(),
            streamResolvers = listOf(fakeResolver),
        )
        val coordinator = YouTubeStreamResolveCoordinator(youTubeRepo, maxRetriesPerVideo = 4)

        // 1. Initial resolve uses ANDROID_VR
        val r1 = coordinator.resolveForPlayback("vid1")
        assertEquals(YouTubeClientKind.INNER_TUBE_ANDROID_VR, r1.client)

        // 2. Non-retryable error stops immediately without excluding client
        assertFalse(coordinator.markFailedAndShouldRetry("vid1", isRetryableError = false))
        assertTrue(coordinator.getExcludedClients("vid1").isEmpty())

        // Reset retry counter after non-retryable test
        coordinator.reset("vid1")
        assertEquals(YouTubeClientKind.INNER_TUBE_ANDROID_VR, coordinator.resolveForPlayback("vid1").client)

        // 3. Retryable error #1 (e.g. HTTP 403) excludes ANDROID_VR -> rotates to ANDROID_MUSIC
        assertTrue(coordinator.markFailedAndShouldRetry("vid1", isRetryableError = true))
        assertEquals(setOf(YouTubeClientKind.INNER_TUBE_ANDROID_VR), coordinator.getExcludedClients("vid1"))
        val r2 = coordinator.resolveForPlayback("vid1")
        assertEquals(YouTubeClientKind.INNER_TUBE_ANDROID_MUSIC, r2.client)

        // 4. Retryable error #2 -> rotates to NEWPIPE_EXTRACTOR
        assertTrue(coordinator.markFailedAndShouldRetry("vid1", isRetryableError = true))
        val r3 = coordinator.resolveForPlayback("vid1")
        assertEquals(YouTubeClientKind.NEWPIPE_EXTRACTOR, r3.client)

        // 5. Retryable error #3 -> rotates to PIPED
        assertTrue(coordinator.markFailedAndShouldRetry("vid1", isRetryableError = true))
        val r4 = coordinator.resolveForPlayback("vid1")
        assertEquals(YouTubeClientKind.PIPED, r4.client)

        // 6. Retry budget exhausted on 4th failure
        assertFalse(coordinator.markFailedAndShouldRetry("vid1", isRetryableError = true))

        // 7. Reset clears exclusions and restarts from ANDROID_VR
        coordinator.reset("vid1")
        assertTrue(coordinator.getExcludedClients("vid1").isEmpty())
        assertEquals(YouTubeClientKind.INNER_TUBE_ANDROID_VR, coordinator.resolveForPlayback("vid1").client)
    }

    @Test
    fun abortsImmediatelyWhenResolutionFailedBeforeProducingClient() = runTest {
        val alwaysNull = object : YouTubeStreamResolver {
            override val name = "AlwaysNull"
            override suspend fun resolveAudioStream(
                videoId: String,
                excludedClients: Set<YouTubeClientKind>,
            ): ResolvedAudioStream? = null
        }
        val repo = YouTubeRepository(
            dataApiClient = YouTubeDataApiClient(OkHttpClient()),
            searchProviders = emptyList(),
            streamResolvers = listOf(alwaysNull),
        )
        val coordinator = YouTubeStreamResolveCoordinator(repo, maxRetriesPerVideo = 5)

        // Never resolved -> no retry loop
        assertFalse(coordinator.markFailedAndShouldRetry("vidX", isRetryableError = true))

        // Failed during resolveForPlayback (throws YouTubeResolutionExhaustedException) -> clears last client -> no retry loop
        var threw = false
        try {
            coordinator.resolveForPlayback("vidX")
        } catch (_: YouTubeResolutionExhaustedException) {
            threw = true
        }
        assertTrue(threw)
        assertFalse(coordinator.markFailedAndShouldRetry("vidX", isRetryableError = true))
    }

    @Test
    fun errorClassifierRejectsExhaustedResolutionAndFormatsJapaneseMessages() {
        val exhaustedCause = YouTubeResolutionExhaustedException("vid1", listOf("InnerTube: no stream"))
        val exhaustedError = PlaybackException(
            "failed",
            exhaustedCause,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        )
        assertFalse(PlaybackErrorClassifier.isRetryableYouTubeError(exhaustedError))
        val exhaustedMsg = PlaybackErrorClassifier.formatUserFacingError(exhaustedError, isYouTube = true)
        assertTrue(exhaustedMsg.contains("YouTube"))

        val timeoutError = PlaybackException(
            "timeout",
            IOException("timeout"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )
        assertTrue(PlaybackErrorClassifier.isRetryableYouTubeError(timeoutError))
        assertTrue(PlaybackErrorClassifier.formatUserFacingError(timeoutError, isYouTube = true).contains("ネットワーク"))
        assertTrue(PlaybackErrorClassifier.isRetryableHttpStatus(403))
    }
}
