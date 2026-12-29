package com.amiami.liquidmusic.data.remote.youtube.newpipe

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.youtube.YouTubeSearchProvider
import com.amiami.liquidmusic.data.remote.youtube.YouTubeStreamResolver
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * OkHttp-backed [Downloader] bridge for NewPipeExtractor (GPL-3.0-or-later).
 */
class OkHttpNewPipeDownloader(
    private val httpClient: OkHttpClient,
    private val userAgent: String = NetworkFactory.DEFAULT_USER_AGENT,
    private val logger: DiagnosticsLogger? = null,
) : Downloader() {

    private val clientUserAgents = ConcurrentHashMap<String, String>()

    internal fun recordPlayerUserAgent(url: String, bodyBytes: ByteArray?, effectiveUa: String) {
        if (!url.contains("/youtubei/v1/player")) return
        clientUserAgents[LAST_CLIENT_KEY] = effectiveUa
        val bodyText = bodyBytes?.toString(Charsets.UTF_8) ?: return
        val match = CLIENT_NAME_REGEX.find(bodyText) ?: return
        val clientName = match.groupValues[1].uppercase()
        if (clientName.isNotBlank()) {
            clientUserAgents[clientName] = effectiveUa
        }
    }

    fun resolveUserAgentForStreamUrl(streamUrl: String): String {
        val clientParam = extractClientParam(streamUrl)?.uppercase()
        if (clientParam != null) {
            clientUserAgents[clientParam]?.let { return it }
        }
        return clientUserAgents[LAST_CLIENT_KEY] ?: userAgent
    }

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val url = request.url()
        val bodyBytes = request.dataToSend()
        val requestBody = bodyBytes?.toRequestBody(null)
            ?: if (method.equals("POST", ignoreCase = true) || method.equals("PUT", ignoreCase = true)) {
                ByteArray(0).toRequestBody(null)
            } else {
                null
            }

        val okBuilder = okhttp3.Request.Builder()
            .url(url)
            .method(method, requestBody)
            .header("User-Agent", userAgent)

        var effectiveUa = userAgent
        request.headers().forEach { (headerName, values) ->
            okBuilder.removeHeader(headerName)
            values.forEach { value -> okBuilder.addHeader(headerName, value) }
            if (headerName.equals("User-Agent", ignoreCase = true) && values.isNotEmpty()) {
                effectiveUa = values.first()
            }
        }
        recordPlayerUserAgent(url, bodyBytes, effectiveUa)

        httpClient.newCall(okBuilder.build()).execute().use { okResponse ->
            if (okResponse.code == 429) {
                logger?.warn("NewPipe HTTP 429 (reCaptcha) for ${url.substringBefore('?')}")
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            if (okResponse.code >= 400) {
                logger?.warn("NewPipe HTTP ${okResponse.code} for ${url.substringBefore('?')}")
            }
            val bodyString = okResponse.body.string()
            val latestUrl = okResponse.request.url.toString()
            return Response(
                okResponse.code,
                okResponse.message,
                okResponse.headers.toMultimap(),
                bodyString,
                latestUrl,
            )
        }
    }

    companion object {
        private const val LAST_CLIENT_KEY = "__LAST__"
        private val CLIENT_NAME_REGEX = Regex("\"clientName\"\\s*:\\s*\"([^\"]+)\"")

        internal fun extractClientParam(streamUrl: String): String? {
            val query = runCatching { URI(streamUrl).rawQuery }.getOrNull() ?: return null
            return query.split('&')
                .firstOrNull { it.startsWith("c=") }
                ?.substringAfter("c=")
                ?.takeIf { it.isNotBlank() }
        }
    }
}

/**
 * Isolated NewPipeExtractor (GPL-3.0-or-later) adapter implementing [YouTubeStreamResolver]
 * and [YouTubeSearchProvider].
 *
 * Kept behind interfaces so it can handle signature/n-parameter deciphering fallback while
 * remaining cleanly swappable or removable without affecting the rest of the app.
 */
class NewPipeYouTubeResolver(
    private val httpClient: OkHttpClient,
    private val logger: DiagnosticsLogger? = null,
) : YouTubeStreamResolver, YouTubeSearchProvider {

    override val name: String = "NewPipeExtractor"

    private val fastHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    private fun ensureInitialized(): OkHttpNewPipeDownloader {
        val existing = sharedDownloader
        if (existing != null && initialized.get()) {
            return existing
        }
        return synchronized(initLock) {
            val current = sharedDownloader
            if (current != null && initialized.get()) {
                current
            } else {
                OkHttpNewPipeDownloader(fastHttpClient, logger = logger).also { downloader ->
                    NewPipe.init(downloader)
                    sharedDownloader = downloader
                    initialized.set(true)
                }
            }
        }
    }

    override suspend fun resolveAudioStream(
        videoId: String,
        excludedClients: Set<YouTubeClientKind>,
    ): ResolvedAudioStream? {
        if (YouTubeClientKind.NEWPIPE_EXTRACTOR in excludedClients) return null
        return withContext(Dispatchers.IO) {
            val downloader = ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            val audioStreams = extractor.audioStreams.orEmpty()
            val videoStreams = extractor.videoStreams.orEmpty()
            val bestAudio = selectBestAudioStream(audioStreams)
            if (bestAudio != null) {
                val url = bestAudio.content.takeIf { it.isNotBlank() }
                if (url != null) {
                    val resolvedUa = downloader.resolveUserAgentForStreamUrl(url)
                    val clientParam = OkHttpNewPipeDownloader.extractClientParam(url) ?: "unknown"
                    logger?.yt(
                        "NewPipeExtractor stream ok for $videoId " +
                            "(${bestAudio.averageBitrate}kbps, mime=${bestAudio.format?.mimeType}, clientParam=$clientParam)",
                    )
                    return@withContext ResolvedAudioStream(
                        videoId = videoId,
                        url = url,
                        mimeType = bestAudio.format?.mimeType,
                        bitrateKbps = bestAudio.averageBitrate.coerceAtLeast(0),
                        contentLength = bestAudio.itagItem?.contentLength?.takeIf { it > 0L },
                        headers = mapOf("User-Agent" to resolvedUa),
                        client = YouTubeClientKind.NEWPIPE_EXTRACTOR,
                    )
                }
            }

            val bestMuxed = selectBestMuxedVideoStream(videoStreams)
            if (bestMuxed != null) {
                val url = bestMuxed.content.takeIf { it.isNotBlank() }
                if (url != null) {
                    val resolvedUa = downloader.resolveUserAgentForStreamUrl(url)
                    val clientParam = OkHttpNewPipeDownloader.extractClientParam(url) ?: "unknown"
                    logger?.yt(
                        "NewPipeExtractor muxed fallback ok for $videoId " +
                            "(mime=${bestMuxed.format?.mimeType}, clientParam=$clientParam)",
                    )
                    return@withContext ResolvedAudioStream(
                        videoId = videoId,
                        url = url,
                        mimeType = bestMuxed.format?.mimeType,
                        bitrateKbps = bestMuxed.itagItem?.averageBitrate?.coerceAtLeast(0) ?: 0,
                        contentLength = bestMuxed.itagItem?.contentLength?.takeIf { it > 0L },
                        headers = mapOf("User-Agent" to resolvedUa),
                        client = YouTubeClientKind.NEWPIPE_EXTRACTOR,
                    )
                }
            }

            val audioDeliveries = audioStreams.map { it.deliveryMethod.name }.distinct().joinToString(",")
            val videoDeliveries = videoStreams.map { it.deliveryMethod.name }.distinct().joinToString(",")
            logger?.warn(
                "NewPipeExtractor found no progressive stream for $videoId " +
                    "(audio=${audioStreams.size}[$audioDeliveries], video=${videoStreams.size}[$videoDeliveries])",
            )
            throw IOException("NewPipeExtractor: no progressive stream (audio=${audioStreams.size}, video=${videoStreams.size})")
        }
    }

    override suspend fun search(query: String, limit: Int): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        ensureInitialized()
        val extractor = ServiceList.YouTube.getSearchExtractor(trimmed)
        extractor.fetchPage()

        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { item ->
                val videoId = extractVideoId(item.url) ?: return@mapNotNull null
                Track.youtubeTrack(
                    videoId = videoId,
                    title = item.name.orEmpty(),
                    artist = item.uploaderName,
                    durationSec = item.duration.coerceAtLeast(0L).toDouble(),
                )
            }
            .take(limit)
    }

    internal fun selectBestAudioStream(streams: List<AudioStream>): AudioStream? =
        streams
            .filter { stream ->
                stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                    stream.isUrl &&
                    !stream.content.isNullOrBlank()
            }
            .maxWithOrNull(
                compareBy<AudioStream>(
                    { stream ->
                        val mime = stream.format?.mimeType.orEmpty().lowercase()
                        when {
                            "audio/mp4" in mime || "m4a" in mime -> 2
                            "audio/webm" in mime || "opus" in mime -> 1
                            else -> 0
                        }
                    },
                    { it.averageBitrate },
                ),
            )

    internal fun selectBestMuxedVideoStream(streams: List<VideoStream>): VideoStream? =
        streams
            .filter { stream ->
                stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                    stream.isUrl &&
                    !stream.content.isNullOrBlank()
            }
            .maxByOrNull { stream -> stream.itagItem?.averageBitrate ?: stream.height }

    private fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return when {
            "v=" in url -> url.substringAfter("v=").substringBefore('&').takeIf { it.isNotBlank() }
            "youtu.be/" in url -> url.substringAfter("youtu.be/").substringBefore('?').takeIf { it.isNotBlank() }
            else -> null
        }
    }

    companion object {
        private val initLock = Any()
        private val initialized = AtomicBoolean(false)
        @Volatile
        private var sharedDownloader: OkHttpNewPipeDownloader? = null
    }
}
