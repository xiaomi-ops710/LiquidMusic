package com.amiami.liquidmusic.ui.nowplaying

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.amiami.liquidmusic.ui.components.deterministicTrackHue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Contrast-clamped 3-stop gradient palette extracted from Now Playing artwork so foreground
 * white typography and playback controls always stay crisp and legible.
 */
@Immutable
data class NowPlayingPalette(
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val accent: Color,
)

/**
 * Pure Kotlin artwork dominant/accent color extractor (zero external Palette dependency).
 */
object ArtworkColorExtractor {
    private const val SAMPLE_SIZE = 36
    private const val HUE_BUCKETS = 24 // 15 deg per bucket
    private const val MIN_CHROMATIC_RATIO = 0.08f
    private const val MAX_LUMINANCE_WHITE_SAFE = 0.18f

    private val paletteCache = object : LruCache<String, NowPlayingPalette>(64) {}

    suspend fun extractFromBitmap(
        bitmap: Bitmap,
        cacheKey: String,
        fallbackSeed: String,
    ): NowPlayingPalette {
        paletteCache.get(cacheKey)?.let { return it }
        val extracted = withContext(Dispatchers.Default) {
            runCatching {
                val scaled = if (bitmap.width > SAMPLE_SIZE || bitmap.height > SAMPLE_SIZE) {
                    Bitmap.createScaledBitmap(bitmap, SAMPLE_SIZE, SAMPLE_SIZE, true)
                } else {
                    bitmap
                }
                val w = scaled.width.coerceAtLeast(1)
                val h = scaled.height.coerceAtLeast(1)
                val pixels = IntArray(w * h)
                scaled.getPixels(pixels, 0, w, 0, 0, w, h)
                if (scaled !== bitmap) scaled.recycle()
                extractFromPixels(pixels, w, h, fallbackSeed)
            }.getOrElse { fallbackPalette(fallbackSeed) }
        }
        paletteCache.put(cacheKey, extracted)
        return extracted
    }

    fun extractFromPixels(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        fallbackSeed: String,
    ): NowPlayingPalette {
        if (argbPixels.isEmpty() || width <= 0 || height <= 0) {
            return fallbackPalette(fallbackSeed)
        }

        val xStart = (width * 0.10f).toInt().coerceIn(0, width - 1)
        val xEnd = (width * 0.90f).toInt().coerceIn(xStart + 1, width)
        val yStart = (height * 0.10f).toInt().coerceIn(0, height - 1)
        val yEnd = (height * 0.90f).toInt().coerceIn(yStart + 1, height)

        val bucketWeights = FloatArray(HUE_BUCKETS)
        val bucketHueX = FloatArray(HUE_BUCKETS)
        val bucketHueY = FloatArray(HUE_BUCKETS)
        val bucketSat = FloatArray(HUE_BUCKETS)

        var totalSampled = 0
        var chromaticSampled = 0
        var neutralLightSum = 0f
        var neutralSatSum = 0f
        var neutralHueX = 0f
        var neutralHueY = 0f
        var neutralCount = 0

        for (y in yStart until yEnd) {
            val rowOffset = y * width
            for (x in xStart until xEnd) {
                val idx = rowOffset + x
                if (idx >= argbPixels.size) continue
                val argb = argbPixels[idx]
                val a = (argb ushr 24) and 0xFF
                if (a < 128) continue
                totalSampled++

                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val hsl = rgbToHsl(r, g, b)
                val hue = hsl[0]
                val sat = hsl[1]
                val light = hsl[2]
                val rad = Math.toRadians(hue.toDouble())
                val hx = kotlin.math.cos(rad).toFloat()
                val hy = kotlin.math.sin(rad).toFloat()

                if (sat >= 0.14f && light in 0.08f..0.92f) {
                    chromaticSampled++
                    val bucket = ((hue / 360f) * HUE_BUCKETS).toInt().coerceIn(0, HUE_BUCKETS - 1)
                    val lightFactor = (1f - abs(light - 0.50f) * 0.85f).coerceAtLeast(0.25f)
                    val weight = (0.45f + sat * 1.45f) * lightFactor
                    bucketWeights[bucket] += weight
                    bucketHueX[bucket] += hx * weight
                    bucketHueY[bucket] += hy * weight
                    bucketSat[bucket] += sat * weight
                } else {
                    neutralCount++
                    neutralLightSum += light
                    neutralSatSum += sat
                    neutralHueX += hx
                    neutralHueY += hy
                }
            }
        }

        if (totalSampled == 0) return fallbackPalette(fallbackSeed)

        val chromaticRatio = chromaticSampled.toFloat() / totalSampled.toFloat()
        if (chromaticRatio < MIN_CHROMATIC_RATIO) {
            // Refined low-saturation dark slate gradient for monochrome / white album covers.
            val avgHue = if (neutralCount > 0) {
                vectorToHue(neutralHueX, neutralHueY)
            } else {
                deterministicTrackHue(fallbackSeed)
            }
            val avgLight = if (neutralCount > 0) neutralLightSum / neutralCount else 0.5f
            val avgSat = if (neutralCount > 0) neutralSatSum / neutralCount else 0f
            val slateSat = (avgSat * 0.55f).coerceIn(0.02f, 0.12f)
            val topLight = (0.20f + avgLight * 0.11f).coerceIn(0.20f, 0.31f)
            return buildClampedPalette(
                topHue = avgHue,
                topSat = slateSat,
                topLight = topLight,
                midHue = (avgHue + 10f) % 360f,
                midSat = (slateSat * 0.85f).coerceIn(0.02f, 0.10f),
                midLight = (topLight * 0.62f).coerceIn(0.12f, 0.21f),
                bottomHue = (avgHue + 18f) % 360f,
                bottomSat = (slateSat * 0.65f).coerceIn(0.01f, 0.08f),
                bottomLight = 0.07f,
                accentHue = avgHue,
                accentSat = (slateSat * 2f).coerceIn(0.12f, 0.32f),
            )
        }

        var dominantBucket = 0
        for (i in 1 until HUE_BUCKETS) {
            if (bucketWeights[i] > bucketWeights[dominantBucket]) dominantBucket = i
        }
        val domWeight = bucketWeights[dominantBucket].coerceAtLeast(0.0001f)
        val domHue = vectorToHue(bucketHueX[dominantBucket], bucketHueY[dominantBucket])
        val domSat = (bucketSat[dominantBucket] / domWeight).coerceIn(0.26f, 0.74f)

        // Pick a secondary hue bucket at least 2 buckets (>= 30 deg) away if significant.
        var secondaryBucket = -1
        var secondaryWeight = 0f
        for (i in 0 until HUE_BUCKETS) {
            val rawDist = abs(i - dominantBucket)
            val wrapDist = min(rawDist, HUE_BUCKETS - rawDist)
            if (wrapDist >= 2 && bucketWeights[i] > secondaryWeight) {
                secondaryWeight = bucketWeights[i]
                secondaryBucket = i
            }
        }
        val secHue: Float
        val secSat: Float
        if (secondaryBucket >= 0 && secondaryWeight >= domWeight * 0.22f) {
            secHue = vectorToHue(bucketHueX[secondaryBucket], bucketHueY[secondaryBucket])
            secSat = (bucketSat[secondaryBucket] / secondaryWeight).coerceIn(0.20f, 0.60f)
        } else {
            secHue = (domHue + 28f) % 360f
            secSat = (domSat * 0.80f).coerceIn(0.20f, 0.58f)
        }

        return buildClampedPalette(
            topHue = domHue,
            topSat = domSat,
            topLight = 0.30f,
            midHue = secHue,
            midSat = secSat,
            midLight = 0.17f,
            bottomHue = (secHue + 12f) % 360f,
            bottomSat = (secSat * 0.65f).coerceIn(0.14f, 0.42f),
            bottomLight = 0.08f,
            accentHue = domHue,
            accentSat = domSat.coerceIn(0.45f, 0.85f),
        )
    }

    fun fallbackPalette(seed: String): NowPlayingPalette {
        val hue = deterministicTrackHue(seed)
        return buildClampedPalette(
            topHue = hue,
            topSat = 0.42f,
            topLight = 0.26f,
            midHue = (hue + 30f) % 360f,
            midSat = 0.36f,
            midLight = 0.15f,
            bottomHue = (hue + 40f) % 360f,
            bottomSat = 0.24f,
            bottomLight = 0.07f,
            accentHue = hue,
            accentSat = 0.65f,
        )
    }

    private fun buildClampedPalette(
        topHue: Float,
        topSat: Float,
        topLight: Float,
        midHue: Float,
        midSat: Float,
        midLight: Float,
        bottomHue: Float,
        bottomSat: Float,
        bottomLight: Float,
        accentHue: Float,
        accentSat: Float,
    ): NowPlayingPalette = NowPlayingPalette(
        top = clampForWhiteText(topHue, topSat, topLight.coerceIn(0.20f, 0.38f)),
        mid = clampForWhiteText(midHue, midSat, midLight.coerceIn(0.12f, 0.24f)),
        bottom = clampForWhiteText(bottomHue, bottomSat, bottomLight.coerceIn(0.06f, 0.11f)),
        accent = Color.hsl(accentHue.normalizeHue(), accentSat.coerceIn(0.12f, 0.88f), 0.56f),
    )

    private fun clampForWhiteText(hue: Float, sat: Float, light: Float): Color {
        val h = hue.normalizeHue()
        val s = sat.coerceIn(0f, 0.85f)
        var l = light.coerceIn(0.05f, 0.40f)
        var color = Color.hsl(h, s, l)
        var attempts = 0
        while (relativeLuminance(color) > MAX_LUMINANCE_WHITE_SAFE && attempts < 12) {
            l = (l - 0.025f).coerceAtLeast(0.05f)
            color = Color.hsl(h, s, l)
            attempts++
        }
        return color
    }

    internal fun relativeLuminance(color: Color): Float {
        fun channel(v: Float): Float =
            if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
    }

    internal fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        if (delta == 0f) return floatArrayOf(0f, 0f, l)

        val s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        val h = when (maxC) {
            r -> ((g - b) / delta + if (g < b) 6f else 0f) * 60f
            g -> ((b - r) / delta + 2f) * 60f
            else -> ((r - g) / delta + 4f) * 60f
        }
        return floatArrayOf(h.normalizeHue(), s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun vectorToHue(x: Float, y: Float): Float {
        val deg = Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble())).toFloat()
        return deg.normalizeHue()
    }

    private fun Float.normalizeHue(): Float = ((this % 360f) + 360f) % 360f
}
