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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * OkHttp-backed [Downloader] bridge for NewPipeExtractor (GPL-3.0-or-later).
 */
class OkHttpNewPipeDownloader(
    private val httpClient: OkHttpClient,
    private val userAgent: String = NetworkFactory.DEFAULT_USER_AGENT,
) : Downloader() {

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

        request.headers().forEach { (headerName, values) ->
            okBuilder.removeHeader(headerName)
            values.forEach { value -> okBuilder.addHeader(headerName, value) }
        }

        httpClient.newCall(okBuilder.build()).execute().use { okResponse ->
            if (okResponse.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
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

    private fun ensureInitialized() {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
        }
    }

    override suspend fun resolveAudioStream(
        videoId: String,
        excludedClients: Set<YouTubeClientKind>,
    ): ResolvedAudioStream? {
        if (YouTubeClientKind.NEWPIPE_EXTRACTOR in excludedClients) return null
        return withContext(Dispatchers.IO) {
            ensureInitialized()
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val extractor = ServiceList.YouTube.getStreamExtractor(watchUrl)
            extractor.fetchPage()

            val best = selectBestAudioStream(extractor.audioStreams) ?: return@withContext null
            val url = best.content.takeIf { it.isNotBlank() } ?: return@withContext null

            logger?.yt("NewPipeExtractor stream ok for $videoId (${best.averageBitrate} kbps)")
            ResolvedAudioStream(
                videoId = videoId,
                url = url,
                mimeType = best.format?.mimeType,
                bitrateKbps = best.averageBitrate.coerceAtLeast(0),
                contentLength = best.itagItem?.contentLength?.takeIf { it > 0L },
                headers = mapOf("User-Agent" to NetworkFactory.DEFAULT_USER_AGENT),
                client = YouTubeClientKind.NEWPIPE_EXTRACTOR,
            )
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

    private fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return when {
            "v=" in url -> url.substringAfter("v=").substringBefore('&').takeIf { it.isNotBlank() }
            "youtu.be/" in url -> url.substringAfter("youtu.be/").substringBefore('?').takeIf { it.isNotBlank() }
            else -> null
        }
    }

    companion object {
        private val initialized = AtomicBoolean(false)
    }
}
