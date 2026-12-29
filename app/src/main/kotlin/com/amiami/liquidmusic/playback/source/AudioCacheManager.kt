package com.amiami.liquidmusic.playback.source

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import java.io.File

/**
 * Process-wide singleton wrapper around Media3 [SimpleCache] stored under `cacheDir/audio_cache`.
 * Enforces the single-instance invariant required by `SimpleCache` for a given directory.
 */
@OptIn(UnstableApi::class)
class AudioCacheManager(
    context: Context,
    private val initialMaxMb: Int = DEFAULT_MAX_CACHE_MB,
    private val logger: DiagnosticsLogger? = null,
) {
    private val appContext: Context = context.applicationContext
    private val lock = Any()

    @Volatile
    private var cacheInstance: SimpleCache? = null

    val cacheDir: File = File(appContext.cacheDir, CACHE_DIR_NAME)

    val cache: SimpleCache
        get() = cacheInstance ?: synchronized(lock) {
            cacheInstance ?: createCache().also { cacheInstance = it }
        }

    private fun createCache(): SimpleCache {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val clampedMb = initialMaxMb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        val maxBytes = clampedMb.toLong() * BYTES_PER_MB
        val evictor = LeastRecentlyUsedCacheEvictor(maxBytes)
        val dbProvider = StandaloneDatabaseProvider(appContext)
        logger?.info("AudioCache initialized at ${cacheDir.absolutePath} (limit=${clampedMb}MB)")
        return SimpleCache(cacheDir, evictor, dbProvider)
    }

    fun cacheSizeBytes(): Long = runCatching { cache.cacheSpace }.getOrDefault(0L)

    fun isCached(key: String, position: Long, length: Long): Boolean {
        if (length <= 0L || length == C.LENGTH_UNSET.toLong()) return false
        return runCatching { cache.isCached(key, position, length) }.getOrDefault(false)
    }

    fun isRangeFullyCached(key: String, position: Long, length: Long): Boolean {
        if (length > 0L && length != C.LENGTH_UNSET.toLong()) {
            return isCached(key, position, length)
        }
        return runCatching {
            val contentLength = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            if (contentLength > 0L && contentLength != C.LENGTH_UNSET.toLong() && position < contentLength) {
                cache.isCached(key, position, contentLength - position)
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun removeKey(key: String) {
        runCatching { cache.removeResource(key) }
    }

    /**
     * Safely removes every cached resource without releasing the active [SimpleCache] singleton.
     */
    fun clearCache() {
        runCatching {
            val active = cache
            val keys = active.keys.toList()
            for (key in keys) {
                active.removeResource(key)
            }
            logger?.info("AudioCache cleared (${keys.size} entries removed)")
        }.onFailure { error ->
            logger?.warn("Failed to clear AudioCache", error)
        }
    }

    companion object {
        const val CACHE_DIR_NAME = "audio_cache"
        const val DEFAULT_MAX_CACHE_MB = 512
        const val MIN_CACHE_MB = 64
        const val MAX_CACHE_MB = 4096
        private const val BYTES_PER_MB = 1024L * 1024L
    }
}
