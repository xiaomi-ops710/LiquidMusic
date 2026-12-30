package com.amiami.liquidmusic.data.remote.youtube

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.local.datastore.YouTubeInstancesCache
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.getText
import com.amiami.liquidmusic.data.remote.raceFirstSuccess
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Piped & Invidious public instance discovery, racing search, and audio stream fallback client.
 * Faithful Kotlin port of `ytInstances`, `ytSearch`, and `ytStream` in `legacy-web/app.js`.
 */
class PipedInvidiousClient(
    private val httpClient: OkHttpClient,
    private val settingsDataStore: SettingsDataStore? = null,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val pipedDirectoryUrl: String? = DEFAULT_PIPED_DIRECTORY_URL,
    private val invidiousDirectoryUrl: String? = DEFAULT_INVIDIOUS_DIRECTORY_URL,
    private val fallbackPipedInstances: List<String> = DEFAULT_PIPED_INSTANCES,
    private val fallbackInvidiousInstances: List<String> = DEFAULT_INVIDIOUS_INSTANCES,
    private val clock: () -> Long = System::currentTimeMillis,
) : YouTubeSearchProvider, YouTubeStreamResolver {

    override val name: String = "Piped/Invidious"

    private val fastHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()

    private val directoryHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var memoryCache: YouTubeInstancesCache? = null

    suspend fun getInstances(forceRefresh: Boolean = false): YouTubeInstancesCache {
        val now = clock()
        if (!forceRefresh) {
            memoryCache?.takeIf { now - it.fetchedAtMs < INSTANCE_CACHE_TTL_MS && it.piped.isNotEmpty() }?.let {
                return it
            }
            settingsDataStore?.getYouTubeInstancesCache()
                ?.takeIf { now - it.fetchedAtMs < INSTANCE_CACHE_TTL_MS && it.piped.isNotEmpty() }
                ?.let {
                    memoryCache = it
                    return it
                }
        }

        val (discoveredPiped, discoveredInvidious) = coroutineScope {
            val pipedDef = async {
                pipedDirectoryUrl?.let { url ->
                    runCatching {
                        val raw = directoryHttpClient.getText(url, logger = logger)
                        parsePipedDirectory(raw)
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val invDef = async {
                invidiousDirectoryUrl?.let { url ->
                    runCatching {
                        val raw = directoryHttpClient.getText(url, logger = logger)
                        parseInvidiousDirectory(raw)
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
            pipedDef.await() to invDef.await()
        }

        val merged = YouTubeInstancesCache(
            fetchedAtMs = now,
            piped = (discoveredPiped + fallbackPipedInstances).map { it.trimEnd('/') }.distinct().take(12),
            invidious = (discoveredInvidious + fallbackInvidiousInstances).map { it.trimEnd('/') }.distinct().take(10),
        )
        memoryCache = merged
        if (discoveredPiped.isNotEmpty() || discoveredInvidious.isNotEmpty() || forceRefresh) {
            settingsDataStore?.saveYouTubeInstancesCache(merged)
        }
        return merged
    }

    suspend fun refreshInstances(): YouTubeInstancesCache {
        memoryCache = null
        return getInstances(forceRefresh = true)
    }

    override suspend fun search(query: String, limit: Int): List<Track> {
        val instances = getInstances()
        val encoded = TextParsingUtils.urlEncode(query.trim())

        // 1. Piped music_songs filter
        runCatching {
            val tracks = searchPiped(instances.piped, encoded, filter = "music_songs")
            if (tracks.isNotEmpty()) return tracks.take(limit)
        }
        // 2. Piped videos filter
        runCatching {
            val tracks = searchPiped(instances.piped, encoded, filter = "videos")
            if (tracks.isNotEmpty()) return tracks.take(limit)
        }
        // 3. Invidious search
        return searchInvidious(instances.invidious, encoded).take(limit)
    }

    override suspend fun resolveAudioStream(
        videoId: String,
        excludedClients: Set<YouTubeClientKind>,
    ): ResolvedAudioStream? {
        val instances = getInstances()
        var attemptedAny = false
        var pipedError: Throwable? = null
        var invError: Throwable? = null

        if (YouTubeClientKind.PIPED !in excludedClients && instances.piped.isNotEmpty()) {
            attemptedAny = true
            try {
                val pipedResult = resolveViaPiped(instances.piped, videoId)
                logger?.yt("Piped stream resolve ok for $videoId (${pipedResult.bitrateKbps} kbps)")
                return pipedResult
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                pipedError = t
                logger?.warn("Piped stream resolve failed for $videoId", t)
            }
        }
        if (YouTubeClientKind.INVIDIOUS !in excludedClients && instances.invidious.isNotEmpty()) {
            attemptedAny = true
            try {
                val invResult = resolveViaInvidious(instances.invidious, videoId)
                logger?.yt("Invidious stream resolve ok for $videoId (${invResult.bitrateKbps} kbps)")
                return invResult
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                invError = t
                logger?.warn("Invidious stream resolve failed for $videoId", t)
            }
        }
        if (!attemptedAny) return null
        throw IOException(
            "Piped=${pipedError?.message ?: "skipped"}; Invidious=${invError?.message ?: "skipped"}",
            invError ?: pipedError,
        )
    }

    private suspend fun searchPiped(instances: List<String>, encodedQuery: String, filter: String): List<Track> {
        val urls = instances.map { "$it/search?q=$encodedQuery&filter=$filter" }
        return raceFirstSuccess(urls) { url ->
            val raw = fastHttpClient.getText(url, logger = logger)
            val parsed = parsePipedSearch(raw)
            if (parsed.isEmpty()) throw IOException("Empty Piped search result")
            parsed
        }
    }

    private suspend fun searchInvidious(instances: List<String>, encodedQuery: String): List<Track> {
        val urls = instances.map { "$it/api/v1/search?q=$encodedQuery&type=video" }
        return raceFirstSuccess(urls) { url ->
            val raw = fastHttpClient.getText(url, logger = logger)
            val parsed = parseInvidiousSearch(raw)
            if (parsed.isEmpty()) throw IOException("Empty Invidious search result")
            parsed
        }
    }

    private suspend fun resolveViaPiped(instances: List<String>, videoId: String): ResolvedAudioStream {
        val urls = instances.map { "$it/streams/$videoId" }
        return raceFirstSuccess(urls) { url ->
            val raw = fastHttpClient.getText(url, logger = logger)
            parsePipedStream(raw, videoId) ?: throw IOException("No playable Piped audio stream")
        }
    }

    private suspend fun resolveViaInvidious(instances: List<String>, videoId: String): ResolvedAudioStream {
        return raceFirstSuccess(instances) { base ->
            val url = "$base/api/v1/videos/$videoId?local=true"
            val raw = fastHttpClient.getText(url, logger = logger)
            parseInvidiousStream(raw, base, videoId) ?: throw IOException("No playable Invidious audio stream")
        }
    }

    internal fun parsePipedDirectory(rawJson: String): List<String> {
        val list = json.decodeFromString<List<PipedInstanceDto>>(rawJson)
        return list.filter { !it.apiUrl.isNullOrBlank() }
            .sortedByDescending { it.upToDate == true }
            .mapNotNull { it.apiUrl?.trimEnd('/') }
    }

    internal fun parseInvidiousDirectory(rawJson: String): List<String> {
        val root = json.parseToJsonElement(rawJson) as? JsonArray ?: return emptyList()
        return root.mapNotNull { pair ->
            val arr = pair as? JsonArray ?: return@mapNotNull null
            val info = arr.getOrNull(1) as? JsonObject ?: return@mapNotNull null
            val apiEnabled = info["api"]?.jsonPrimitive?.booleanOrNull == true
            val isHttps = info["type"]?.jsonPrimitive?.contentOrNull.equals("https", ignoreCase = true)
            val uri = info["uri"]?.jsonPrimitive?.contentOrNull?.trimEnd('/')
            if (apiEnabled && isHttps && !uri.isNullOrBlank()) uri else null
        }
    }

    internal fun parsePipedSearch(rawJson: String): List<Track> {
        val resp = json.decodeFromString<PipedSearchResponse>(rawJson)
        return resp.items.mapNotNull { item ->
            val rawUrl = item.url ?: return@mapNotNull null
            val videoId = extractVideoId(rawUrl) ?: return@mapNotNull null
            Track.youtubeTrack(
                videoId = videoId,
                title = item.title.orEmpty(),
                artist = item.uploaderName,
                durationSec = (item.duration ?: 0L).coerceAtLeast(0L).toDouble(),
            )
        }
    }

    internal fun parseInvidiousSearch(rawJson: String): List<Track> {
        val list = json.decodeFromString<List<InvidiousSearchItem>>(rawJson)
        return list.mapNotNull { item ->
            val videoId = item.videoId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Track.youtubeTrack(
                videoId = videoId,
                title = item.title.orEmpty(),
                artist = item.author,
                durationSec = (item.lengthSeconds ?: 0L).coerceAtLeast(0L).toDouble(),
            )
        }
    }

    internal fun parsePipedStream(rawJson: String, videoId: String): ResolvedAudioStream? {
        val resp = json.decodeFromString<PipedStreamsResponse>(rawJson)
        val best = resp.audioStreams
            .filter { s ->
                !s.url.isNullOrBlank() &&
                    PIPED_AUDIO_MIME_REGEX.containsMatchIn(s.mimeType.orEmpty())
            }
            .maxByOrNull { it.bitrate ?: 0 }
            ?: resp.audioStreams.filter { !it.url.isNullOrBlank() }.maxByOrNull { it.bitrate ?: 0 }
            ?: return null

        val rawUrl = best.url ?: return null
        val rewrittenUrl = rewriteWithProxyUrl(rawUrl, resp.proxyUrl)
        return ResolvedAudioStream(
            videoId = videoId,
            url = rewrittenUrl,
            mimeType = best.mimeType,
            bitrateKbps = (best.bitrate ?: 0) / 1000,
            contentLength = best.contentLength,
            client = YouTubeClientKind.PIPED,
        )
    }

    internal fun parseInvidiousStream(rawJson: String, baseUrl: String, videoId: String): ResolvedAudioStream? {
        val resp = json.decodeFromString<InvidiousVideoResponse>(rawJson)
        val best = resp.adaptiveFormats
            .filter { f ->
                !f.url.isNullOrBlank() &&
                    INVIDIOUS_AUDIO_MIME_REGEX.containsMatchIn(f.type.orEmpty())
            }
            .maxByOrNull { it.bitrate?.toLongOrNull() ?: 0L }
            ?: resp.adaptiveFormats
                .filter { !it.url.isNullOrBlank() && it.type.orEmpty().startsWith("audio/", ignoreCase = true) }
                .maxByOrNull { it.bitrate?.toLongOrNull() ?: 0L }
            ?: return null

        val rawUrl = best.url ?: return null
        val resolvedUrl = if (rawUrl.startsWith("http://", ignoreCase = true) ||
            rawUrl.startsWith("https://", ignoreCase = true)
        ) {
            rawUrl
        } else {
            baseUrl.trimEnd('/') + (if (rawUrl.startsWith("/")) rawUrl else "/$rawUrl")
        }
        return ResolvedAudioStream(
            videoId = videoId,
            url = resolvedUrl,
            mimeType = best.type?.substringBefore(';')?.trim(),
            bitrateKbps = ((best.bitrate?.toLongOrNull() ?: 0L) / 1000L).toInt(),
            contentLength = best.clen?.toLongOrNull(),
            client = YouTubeClientKind.INVIDIOUS,
        )
    }

    /**
     * Rewrites Piped stream URL to route through `proxyUrl` while preserving original host in `?host=`,
     * matching `ytStream()` in `legacy-web/app.js`.
     */
    internal fun rewriteWithProxyUrl(streamUrl: String, proxyUrl: String?): String {
        if (proxyUrl.isNullOrBlank()) return streamUrl
        val original = streamUrl.toHttpUrlOrNull() ?: return streamUrl
        val proxy = proxyUrl.toHttpUrlOrNull() ?: return streamUrl
        return original.newBuilder()
            .scheme(proxy.scheme)
            .host(proxy.host)
            .port(proxy.port)
            .setQueryParameter("host", original.host)
            .build()
            .toString()
    }

    private fun extractVideoId(url: String): String? {
        if (!url.contains("watch?v=")) return null
        return url.substringAfter("v=").substringBefore('&').takeIf { it.isNotBlank() }
    }

    @Serializable
    private data class PipedInstanceDto(
        @kotlinx.serialization.SerialName("api_url") val apiUrl: String? = null,
        @kotlinx.serialization.SerialName("up_to_date") val upToDate: Boolean? = null,
    )

    @Serializable
    private data class PipedSearchResponse(
        val items: List<PipedSearchItem> = emptyList(),
    )

    @Serializable
    private data class PipedSearchItem(
        val url: String? = null,
        val title: String? = null,
        val uploaderName: String? = null,
        val duration: Long? = null,
    )

    @Serializable
    private data class PipedStreamsResponse(
        val proxyUrl: String? = null,
        val audioStreams: List<PipedAudioStream> = emptyList(),
    )

    @Serializable
    private data class PipedAudioStream(
        val url: String? = null,
        val mimeType: String? = null,
        val bitrate: Int? = null,
        val contentLength: Long? = null,
    )

    @Serializable
    private data class InvidiousSearchItem(
        val videoId: String? = null,
        val title: String? = null,
        val author: String? = null,
        val lengthSeconds: Long? = null,
    )

    @Serializable
    private data class InvidiousVideoResponse(
        val adaptiveFormats: List<InvidiousAdaptiveFormat> = emptyList(),
    )

    @Serializable
    private data class InvidiousAdaptiveFormat(
        val url: String? = null,
        val type: String? = null,
        val bitrate: String? = null,
        val clen: String? = null,
    )

    companion object {
        const val DEFAULT_PIPED_DIRECTORY_URL = "https://piped-instances.kavin.rocks/"
        const val DEFAULT_INVIDIOUS_DIRECTORY_URL = "https://api.invidious.io/instances.json?sort_by=health"
        const val INSTANCE_CACHE_TTL_MS = 60L * 60L * 1000L

        val DEFAULT_PIPED_INSTANCES: List<String> = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee",
            "https://pipedapi.leptons.xyz",
            "https://pipedapi.nosebs.ru",
        )

        val DEFAULT_INVIDIOUS_INSTANCES: List<String> = listOf(
            "https://yewtu.be",
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://invidious.privacyredirect.com",
        )

        private val PIPED_AUDIO_MIME_REGEX = Regex("mp4|aac|m4a", RegexOption.IGNORE_CASE)
        private val INVIDIOUS_AUDIO_MIME_REGEX = Regex("audio/mp4", RegexOption.IGNORE_CASE)
    }
}
