package com.amiami.liquidmusic.data.repository

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.youtube.YouTubeDataApiClient
import com.amiami.liquidmusic.data.remote.youtube.YouTubeSearchProvider
import com.amiami.liquidmusic.data.remote.youtube.YouTubeStreamResolver
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import com.amiami.liquidmusic.domain.model.YouTubeClientPreference
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class YouTubeResolutionExhaustedException(
    val videoId: String,
    val stageSummaries: List<String>,
    cause: Throwable? = null,
) : IOException(
    "Unable to resolve playable YouTube audio stream for $videoId: ${stageSummaries.joinToString(" | ")}",
    cause,
)

/**
 * Hybrid YouTube search and audio stream repository (architecturally modeled after Metrolist's
 * multi-client / fallback resolution pipeline, cleanly implemented from scratch).
 *
 * Search priority:
 * 1. Official YouTube Data API v3 (only when user provides an API key)
 * 2. Ordered [searchProviders] (default: InnerTube -> Piped/Invidious -> NewPipeExtractor)
 *
 * Stream resolution priority (designed for Phase 2 Media3 `ResolvingDataSource` + `SimpleCache`):
 * 1. In-memory TTL stream cache (invalidated automatically on expiry, retry, or client exclusion)
 * 2. Ordered [streamResolvers] (default: InnerTube -> NewPipeExtractor -> Piped -> Invidious)
 */
class YouTubeRepository(
    private val dataApiClient: YouTubeDataApiClient,
    private val searchProviders: List<YouTubeSearchProvider>,
    private val streamResolvers: List<YouTubeStreamResolver>,
    private val logger: DiagnosticsLogger? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val streamCache = ConcurrentHashMap<String, ResolvedAudioStream>()

    suspend fun search(
        query: String,
        apiKey: String = "",
        limit: Int = 25,
    ): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        var lastError: Throwable? = null

        if (apiKey.isNotBlank()) {
            try {
                val apiResults = dataApiClient.search(trimmed, apiKey, limit)
                if (apiResults.isNotEmpty()) {
                    logger?.yt("YouTube Data API v3 search ok: ${apiResults.size} items")
                    return apiResults
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                logger?.warn("YouTube Data API v3 search failed; falling back to hybrid providers", t)
            }
        }

        for (provider in searchProviders) {
            try {
                val results = provider.search(trimmed, limit)
                if (results.isNotEmpty()) {
                    logger?.yt("YouTube search ok via ${provider.name}: ${results.size} items")
                    return results.take(limit)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                logger?.warn("YouTube search failed via ${provider.name}", t)
            }
        }

        if (lastError != null) {
            throw IOException("All YouTube search providers failed for '$trimmed'", lastError)
        }
        return emptyList()
    }

    suspend fun resolveStream(
        videoId: String,
        forceRefresh: Boolean = false,
        excludedClients: Set<YouTubeClientKind> = emptySet(),
        preferredClient: YouTubeClientPreference = YouTubeClientPreference.AUTO,
    ): ResolvedAudioStream {
        val now = clock()
        if (!forceRefresh) {
            val cached = streamCache[videoId]
            if (cached != null && !cached.isExpired(now) && cached.client !in excludedClients) {
                return cached
            }
        }

        val orderedResolvers = orderResolversForPreference(preferredClient)
        logger?.yt("Resolving YouTube stream for $videoId (preferred=$preferredClient, excluded=$excludedClients, forceRefresh=$forceRefresh)")
        val stageSummaries = mutableListOf<String>()
        var lastError: Throwable? = null
        for (resolver in orderedResolvers) {
            try {
                val resolved = resolver.resolveAudioStream(videoId, excludedClients)
                if (resolved != null && resolved.url.isNotBlank()) {
                    streamCache[videoId] = resolved
                    logger?.yt(
                        "Resolved YouTube stream for $videoId via ${resolver.name} " +
                            "(client=${resolved.client}, bitrate=${resolved.bitrateKbps}kbps, mime=${resolved.mimeType})",
                    )
                    return resolved
                } else {
                    stageSummaries.add("${resolver.name}: no playable stream")
                    logger?.warn("YouTube resolver ${resolver.name} returned no playable stream for $videoId")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                stageSummaries.add("${resolver.name}: ${t.message ?: t::class.java.simpleName}")
                logger?.warn("YouTube stream resolve failed via ${resolver.name} for $videoId", t)
            }
        }

        logger?.error("YT", "All YouTube stream resolvers failed for $videoId:", stageSummaries.joinToString(" | "))
        throw YouTubeResolutionExhaustedException(videoId, stageSummaries, lastError)
    }

    private fun orderResolversForPreference(preference: YouTubeClientPreference): List<YouTubeStreamResolver> =
        when (preference) {
            YouTubeClientPreference.NEWPIPE -> streamResolvers.sortedByDescending {
                it.name.contains("NewPipe", ignoreCase = true)
            }
            YouTubeClientPreference.PIPED_INVIDIOUS -> streamResolvers.sortedByDescending {
                it.name.contains("Piped", ignoreCase = true)
            }
            YouTubeClientPreference.ANDROID_VR,
            YouTubeClientPreference.IOS,
            YouTubeClientPreference.TV_EMBEDDED,
            YouTubeClientPreference.ANDROID_MUSIC,
            -> streamResolvers.sortedByDescending {
                it.name.contains("InnerTube", ignoreCase = true)
            }
            YouTubeClientPreference.AUTO -> streamResolvers
        }

    fun invalidateStream(videoId: String) {
        streamCache.remove(videoId)
    }

    fun clearStreamCache() {
        streamCache.clear()
    }
}
