package com.amiami.liquidmusic.playback

import com.amiami.liquidmusic.data.remote.youtube.YouTubeDataApiClient
import com.amiami.liquidmusic.data.remote.youtube.YouTubeStreamResolver
import com.amiami.liquidmusic.data.repository.YouTubeRepository
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import com.amiami.liquidmusic.playback.source.YouTubeStreamResolveCoordinator
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
