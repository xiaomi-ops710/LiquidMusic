package com.amiami.liquidmusic.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Lightweight two-tier (size-segregated LruCache + disk cacheDir) artwork loader backed by the
 * app's existing [OkHttpClient] with concurrent request deduplication, high-res URL upgrading,
 * YouTube 120x90 placeholder rejection, and 4:3 letterbox trimming.
 */
class ArtworkImageLoader(
    httpClient: OkHttpClient,
    context: Context,
) {
    private val imageHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val cacheDir = File(context.applicationContext.cacheDir, "artwork_http_cache").apply {
        mkdirs()
    }

    // Separate caches so scrolling grids never evict the current NowPlaying FULL bitmap.
    private val thumbCardCache = object : LruCache<String, Bitmap>(120) {}
    private val fullCache = object : LruCache<String, Bitmap>(12) {}
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()

    private fun cacheFor(tier: ArtworkSizeTier): LruCache<String, Bitmap> =
        if (tier == ArtworkSizeTier.FULL) fullCache else thumbCardCache

    fun getBitmapFromMemory(url: String?, tier: ArtworkSizeTier = ArtworkSizeTier.CARD): Bitmap? {
        val clean = sanitizeUrl(url) ?: return null
        return cacheFor(tier).get(cacheKey(clean, tier))
    }

    fun getFromMemory(url: String?, tier: ArtworkSizeTier = ArtworkSizeTier.CARD): ImageBitmap? =
        getBitmapFromMemory(url, tier)?.asImageBitmap()

    /**
     * Returns the preferred tier if cached in memory, otherwise falls back to another cached tier
     * so transitions (e.g. MiniPlayer -> NowPlaying) show art immediately without a flash while
     * the higher resolution bitmap loads.
     */
    fun getBestAvailableFromMemory(url: String?, preferredTier: ArtworkSizeTier): ImageBitmap? {
        val clean = sanitizeUrl(url) ?: return null
        val orderedTiers = when (preferredTier) {
            ArtworkSizeTier.FULL -> listOf(ArtworkSizeTier.FULL, ArtworkSizeTier.CARD, ArtworkSizeTier.THUMBNAIL)
            ArtworkSizeTier.CARD -> listOf(ArtworkSizeTier.CARD, ArtworkSizeTier.FULL, ArtworkSizeTier.THUMBNAIL)
            ArtworkSizeTier.THUMBNAIL -> listOf(ArtworkSizeTier.THUMBNAIL, ArtworkSizeTier.CARD, ArtworkSizeTier.FULL)
        }
        for (tier in orderedTiers) {
            cacheFor(tier).get(cacheKey(clean, tier))?.let { return it.asImageBitmap() }
        }
        return null
    }

    suspend fun load(url: String?, tier: ArtworkSizeTier = ArtworkSizeTier.CARD): ImageBitmap? =
        loadBitmap(url, tier)?.asImageBitmap()

    suspend fun loadBitmap(url: String?, tier: ArtworkSizeTier = ArtworkSizeTier.CARD): Bitmap? {
        val clean = sanitizeUrl(url) ?: return null
        val key = cacheKey(clean, tier)
        cacheFor(tier).get(key)?.let { return it }

        val newDeferred = CompletableDeferred<Bitmap?>()
        val existing = inFlight.putIfAbsent(key, newDeferred)
        if (existing != null) {
            return existing.await()
        }

        val result = try {
            withContext(Dispatchers.IO) {
                loadFromCandidates(clean, tier)
            }
        } catch (_: Throwable) {
            null
        } finally {
            inFlight.remove(key, newDeferred)
        }
        if (result != null) {
            cacheFor(tier).put(key, result)
        }
        newDeferred.complete(result)
        return result
    }

    private fun loadFromCandidates(
        originalUrl: String,
        tier: ArtworkSizeTier,
    ): Bitmap? {
        val candidates = ArtworkUrlResolver.candidateUrls(originalUrl, tier)
        for (candidateUrl in candidates) {
            val fileKey = sha256Short(candidateUrl)
            val bitmap = loadCandidate(candidateUrl, originalUrl, fileKey, tier.maxDimensionPx)
            if (bitmap != null) return bitmap
        }
        return null
    }

    private fun loadCandidate(
        candidateUrl: String,
        originalUrl: String,
        fileKey: String,
        maxDimensionPx: Int,
    ): Bitmap? {
        val diskFile = File(cacheDir, "$fileKey.img")
        if (diskFile.exists() && diskFile.length() > 0L) {
            val decoded = decodeBitmapFromFile(diskFile, maxDimensionPx, candidateUrl, originalUrl)
            if (decoded != null) return decoded
            runCatching { diskFile.delete() }
        }

        val request = Request.Builder()
            .url(candidateUrl)
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .build()
        val bytes = runCatching {
            imageHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body.bytes()
            }
        }.getOrNull() ?: return null

        if (bytes.isEmpty()) return null
        val decoded = decodeBitmapFromBytes(bytes, maxDimensionPx, candidateUrl, originalUrl) ?: return null
        runCatching {
            val tmp = File(cacheDir, "$fileKey.tmp")
            tmp.writeBytes(bytes)
            if (diskFile.exists()) diskFile.delete()
            tmp.renameTo(diskFile)
        }
        return decoded
    }

    private fun sanitizeUrl(url: String?): String? =
        url?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

    private fun cacheKey(url: String, tier: ArtworkSizeTier): String =
        "${tier.name}|$url"

    private fun sha256Short(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    companion object {
        internal fun decodeFileSampledBitmap(file: File, maxDimensionPx: Int): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()

        internal fun decodeFileSampled(file: File, maxDimensionPx: Int): ImageBitmap? =
            decodeFileSampledBitmap(file, maxDimensionPx)?.asImageBitmap()

        private fun decodeBitmapFromFile(
            file: File,
            maxDimensionPx: Int,
            candidateUrl: String,
            originalUrl: String,
        ): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            if (ArtworkUrlResolver.isYouTubeTinyPlaceholder(bounds.outWidth, bounds.outHeight, candidateUrl, originalUrl)) {
                return@runCatching null
            }
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            trimYouTubeLetterboxIfNeeded(raw, candidateUrl)
        }.getOrNull()

        private fun decodeBitmapFromBytes(
            bytes: ByteArray,
            maxDimensionPx: Int,
            candidateUrl: String,
            originalUrl: String,
        ): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            if (ArtworkUrlResolver.isYouTubeTinyPlaceholder(bounds.outWidth, bounds.outHeight, candidateUrl, originalUrl)) {
                return@runCatching null
            }
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
            trimYouTubeLetterboxIfNeeded(raw, candidateUrl)
        }.getOrNull()

        private fun trimYouTubeLetterboxIfNeeded(bitmap: Bitmap, candidateUrl: String): Bitmap {
            if (!ArtworkUrlResolver.isYouTubeLetterboxedVariant(candidateUrl)) return bitmap
            val cropY = (bitmap.height * 0.125f).roundToInt()
            val newH = bitmap.height - cropY * 2
            if (newH <= 0 || cropY <= 0) return bitmap
            return runCatching {
                val cropped = Bitmap.createBitmap(bitmap, 0, cropY, bitmap.width, newH)
                if (cropped !== bitmap) bitmap.recycle()
                cropped
            }.getOrDefault(bitmap)
        }

        private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
            var sample = 1
            while (width / sample > maxDim || height / sample > maxDim) {
                sample *= 2
            }
            return sample
        }
    }
}

val LocalArtworkImageLoader = staticCompositionLocalOf<ArtworkImageLoader?> { null }
