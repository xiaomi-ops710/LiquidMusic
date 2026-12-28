package com.amiami.liquidmusic.playback.source

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.amiami.liquidmusic.data.remote.NetworkFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException

/**
 * Media3 data source pipeline:
 * `ResolvingDataSource` -> `DefaultDataSource` (local/content/file) -> `CacheDataSource` (`SimpleCache`) -> `OkHttpDataSource`.
 *
 * - Routes offline-downloaded files directly from disk (offline-first).
 * - Serves cached YouTube ranges from `SimpleCache` without re-resolving network URLs.
 * - Lazily resolves fresh YouTube audio stream URLs via [YouTubeStreamResolveCoordinator].
 */
@OptIn(UnstableApi::class)
class LiquidMusicDataSourceFactory(
    context: Context,
    httpClient: OkHttpClient,
    private val audioCacheManager: AudioCacheManager,
    private val resolveCoordinator: YouTubeStreamResolveCoordinator,
    private val offlineFileByTrackId: (String) -> File? = { null },
    private val offlineFileByYouTubeId: (String) -> File? = { null },
) : DataSource.Factory {

    private val okHttpFactory: OkHttpDataSource.Factory = OkHttpDataSource.Factory(httpClient)
        .setUserAgent(NetworkFactory.DEFAULT_USER_AGENT)

    private val cacheDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(audioCacheManager.cache)
        .setUpstreamDataSourceFactory(okHttpFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val defaultDataSourceFactory: DefaultDataSource.Factory =
        DefaultDataSource.Factory(context.applicationContext, cacheDataSourceFactory)

    private val resolvingFactory: ResolvingDataSource.Factory =
        ResolvingDataSource.Factory(defaultDataSourceFactory) { dataSpec ->
            resolveDataSpec(dataSpec)
        }

    override fun createDataSource(): DataSource = resolvingFactory.createDataSource()

    private fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        // 1. Offline-first check for direct remote tracks (`tr:<trackId>`).
        val key = dataSpec.key
        if (key != null && key.startsWith(TrackMediaItemMapper.CACHE_KEY_TRACK_PREFIX)) {
            val trackId = key.removePrefix(TrackMediaItemMapper.CACHE_KEY_TRACK_PREFIX)
            val offlineFile = offlineFileByTrackId(trackId)
            if (offlineFile != null && offlineFile.exists() && offlineFile.isFile) {
                return dataSpec.buildUpon()
                    .setUri(Uri.fromFile(offlineFile))
                    .setKey(null)
                    .build()
            }
        }

        // 2. YouTube synthetic URI resolution (`liquidmusic://youtube/<videoId>`).
        val videoId = TrackMediaItemMapper.extractYouTubeId(dataSpec.uri) ?: return dataSpec
        val cacheKey = "${TrackMediaItemMapper.CACHE_KEY_YT_PREFIX}$videoId"

        val offlineYtFile = offlineFileByYouTubeId(videoId)
        if (offlineYtFile != null && offlineYtFile.exists() && offlineYtFile.isFile) {
            return dataSpec.buildUpon()
                .setUri(Uri.fromFile(offlineYtFile))
                .setKey(null)
                .build()
        }

        // Serve from SimpleCache immediately when the requested byte range is already cached.
        val probeLength = if (dataSpec.length != C.LENGTH_UNSET.toLong() && dataSpec.length > 0L) {
            dataSpec.length
        } else {
            CACHE_HIT_PROBE_BYTES
        }
        if (audioCacheManager.isCached(cacheKey, dataSpec.position, probeLength)) {
            return dataSpec.buildUpon()
                .setUri("${TrackMediaItemMapper.CACHE_ONLY_YT_BASE_URL}$videoId".toUri())
                .setKey(cacheKey)
                .build()
        }

        // Otherwise resolve a fresh playable stream URL on the IO dispatcher.
        val resolved = try {
            runBlocking(Dispatchers.IO) {
                resolveCoordinator.resolveForPlayback(videoId)
            }
        } catch (io: IOException) {
            throw io
        } catch (t: Throwable) {
            throw IOException("Failed to resolve YouTube stream for $videoId", t)
        }

        return dataSpec.buildUpon()
            .setUri(resolved.url.toUri())
            .setKey(cacheKey)
            .setHttpRequestHeaders(resolved.headers)
            .build()
    }

    companion object {
        private const val CACHE_HIT_PROBE_BYTES = 64L * 1024L
    }
}
