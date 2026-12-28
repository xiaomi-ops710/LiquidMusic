package com.amiami.liquidmusic.data.remote.youtube

import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind

/**
 * Decoupled search backend contract for YouTube hybrid extraction.
 */
interface YouTubeSearchProvider {
    val name: String
    suspend fun search(query: String, limit: Int = 25): List<Track>
}

/**
 * Decoupled audio stream resolution contract for YouTube hybrid extraction.
 * Isolates GPL-3.0 NewPipeExtractor behind this interface so extraction backends remain swappable.
 */
interface YouTubeStreamResolver {
    val name: String
    suspend fun resolveAudioStream(
        videoId: String,
        excludedClients: Set<YouTubeClientKind> = emptySet(),
    ): ResolvedAudioStream?
}
