package com.amiami.liquidmusic.playback.source

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.remote.youtube.InnerTubeClient
import com.amiami.liquidmusic.data.repository.YouTubeRepository
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import com.amiami.liquidmusic.domain.model.YouTubeClientPreference
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates [YouTubeRepository] stream resolution with Media3 `ResolvingDataSource`
 * and automatic client rotation when ExoPlayer encounters HTTP 403 / expired URLs / network errors.
 */
class YouTubeStreamResolveCoordinator(
    private val youTubeRepository: YouTubeRepository,
    private val logger: DiagnosticsLogger? = null,
    private val maxRetriesPerVideo: Int = YouTubeClientKind.entries.size,
    private val settingsDataStore: SettingsDataStore? = null,
    private val innerTubeClient: InnerTubeClient? = null,
) {
    private val excludedByVideo = ConcurrentHashMap<String, MutableSet<YouTubeClientKind>>()
    private val lastResolvedClientByVideo = ConcurrentHashMap<String, YouTubeClientKind>()
    private val retryCountByVideo = ConcurrentHashMap<String, Int>()

    @Volatile
    private var autoRotateClients: Boolean = true

    suspend fun resolveForPlayback(
        videoId: String,
        forceRefresh: Boolean = false,
    ): ResolvedAudioStream {
        lastResolvedClientByVideo.remove(videoId)
        val settings = settingsDataStore?.getSettings()
        val preferred = settings?.youtubePreferredClient ?: YouTubeClientPreference.AUTO
        autoRotateClients = settings?.youtubeAutoRotateClients ?: true
        if (settings != null) {
            innerTubeClient?.preferredClient = preferred
            innerTubeClient?.audioQuality = settings.audioQuality
        }
        val excludedSnapshot = getExcludedClients(videoId)
        val resolved = youTubeRepository.resolveStream(
            videoId = videoId,
            forceRefresh = forceRefresh || excludedSnapshot.isNotEmpty(),
            excludedClients = excludedSnapshot,
            preferredClient = preferred,
        )
        lastResolvedClientByVideo[videoId] = resolved.client
        logger?.yt("Playback resolve ok for $videoId via ${resolved.client}")
        return resolved
    }

    /**
     * Marks the most recently attempted client for [videoId] as failed, invalidates the
     * repository cache, and indicates whether playback should retry with the next client.
     */
    fun markFailedAndShouldRetry(
        videoId: String,
        isRetryableError: Boolean,
    ): Boolean {
        if (!isRetryableError || !autoRotateClients) {
            if (!autoRotateClients) {
                logger?.warn("YouTube auto-rotation disabled by user setting; aborting retry for $videoId")
            }
            return false
        }

        val failedClient = lastResolvedClientByVideo.remove(videoId)
        if (failedClient == null) {
            logger?.warn("YouTube resolution already exhausted before playback for $videoId; aborting retries")
            return false
        }

        val attempts = (retryCountByVideo[videoId] ?: 0) + 1
        retryCountByVideo[videoId] = attempts

        val excludedSet = excludedByVideo.computeIfAbsent(videoId) {
            java.util.Collections.synchronizedSet(mutableSetOf())
        }
        excludedSet.add(failedClient)
        youTubeRepository.invalidateStream(videoId)

        val hasRemainingClients = excludedSet.size < YouTubeClientKind.entries.size
        val withinRetryBudget = attempts < maxRetriesPerVideo
        val shouldRetry = hasRemainingClients && withinRetryBudget

        logger?.warn(
            "YouTube stream failed for $videoId (client=$failedClient, " +
                "attempt=$attempts/$maxRetriesPerVideo, excluded=$excludedSet, retry=$shouldRetry)",
        )
        return shouldRetry
    }

    fun getExcludedClients(videoId: String): Set<YouTubeClientKind> {
        val set = excludedByVideo[videoId] ?: return emptySet()
        return synchronized(set) { set.toSet() }
    }

    fun reset(videoId: String) {
        excludedByVideo.remove(videoId)
        lastResolvedClientByVideo.remove(videoId)
        retryCountByVideo.remove(videoId)
    }

    fun resetAll() {
        excludedByVideo.clear()
        lastResolvedClientByVideo.clear()
        retryCountByVideo.clear()
    }
}
