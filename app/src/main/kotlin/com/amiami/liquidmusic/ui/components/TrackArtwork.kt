package com.amiami.liquidmusic.ui.components

import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.domain.model.ArtworkQuality
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.theme.LocalArtworkDisplayPolicy
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToLong

private val LocalArtworkCache = object : LruCache<String, ImageBitmap>(48) {}

fun formatDurationMs(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSec = (durationMs / 1000.0).roundToLong().coerceAtLeast(0L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return "%d:%02d".format(minutes, seconds)
}

/** Deterministic 0..360 hue matching `hue()` in `legacy-web/app.js`. */
fun deterministicTrackHue(seed: String): Float {
    var h = 0
    for (ch in seed.ifEmpty { "music" }) {
        h = (h * 31 + ch.code) % 360
    }
    return ((h % 360) + 360) % 360f
}

fun artworkGradientColors(seed: String): List<Color> {
    val hue = deterministicTrackHue(seed)
    val primary = Color.hsl(hue = hue, saturation = 0.72f, lightness = 0.50f)
    val secondary = Color.hsl(hue = (hue + 38f) % 360f, saturation = 0.76f, lightness = 0.36f)
    val highlight = Color.hsl(hue = (hue + 320f) % 360f, saturation = 0.68f, lightness = 0.60f)
    return listOf(highlight, primary, secondary)
}

@Composable
fun TrackArtwork(
    track: Track?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    iconSize: Dp = 20.dp,
    seedOverride: String? = null,
    artworkUrlOverride: String? = null,
    sizeTier: ArtworkSizeTier = ArtworkSizeTier.CARD,
) {
    val loader = LocalArtworkImageLoader.current
    val displayPolicy = LocalArtworkDisplayPolicy.current
    val effectiveTier = remember(sizeTier, displayPolicy.quality) {
        if (displayPolicy.quality == ArtworkQuality.STANDARD) {
            when (sizeTier) {
                ArtworkSizeTier.FULL -> ArtworkSizeTier.CARD
                ArtworkSizeTier.CARD -> ArtworkSizeTier.THUMBNAIL
                ArtworkSizeTier.THUMBNAIL -> ArtworkSizeTier.THUMBNAIL
            }
        } else {
            sizeTier
        }
    }
    val effectiveCornerRadius = remember(cornerRadius, displayPolicy.cornerScale) {
        (cornerRadius.value * displayPolicy.cornerScale).coerceIn(2f, 24f).dp
    }
    val localPath = track?.localArtPath?.takeIf { it.isNotBlank() }
    val remoteUrl = (artworkUrlOverride ?: track?.artworkUrl)
        ?.trim()
        ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val localCacheKey = localPath?.let { "${effectiveTier.name}|$it" }

    val cachedBitmap by produceState<ImageBitmap?>(
        initialValue = localCacheKey?.let { LocalArtworkCache.get(it) }
            ?: loader?.getBestAvailableFromMemory(remoteUrl, effectiveTier),
        key1 = localPath,
        key2 = remoteUrl,
        key3 = effectiveTier,
    ) {
        if (localPath != null && localCacheKey != null) {
            LocalArtworkCache.get(localCacheKey)?.let {
                value = it
                return@produceState
            }
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(localPath)
                    if (!file.exists()) return@runCatching null
                    ArtworkImageLoader.decodeFileSampled(file, effectiveTier.maxDimensionPx)?.also {
                        LocalArtworkCache.put(localCacheKey, it)
                    }
                }.getOrNull()
            }
            if (decoded != null) {
                value = decoded
                return@produceState
            }
        }

        if (remoteUrl != null && loader != null) {
            value = loader.load(remoteUrl, effectiveTier) ?: value
        } else {
            value = null
        }
    }

    val shape = remember(effectiveCornerRadius) { RoundedCornerShape(effectiveCornerRadius) }
    val seed = seedOverride
        ?: track?.album?.takeIf { it.isNotBlank() }
        ?: track?.title?.takeIf { it.isNotBlank() }
        ?: "music"
    val fallbackBrush = remember(seed) { Brush.linearGradient(artworkGradientColors(seed)) }
    val bitmap = cachedBitmap

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (bitmap == null) Modifier.background(fallbackBrush)
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LiquidIcon(
                symbol = GlassSymbol.Vector(LiquidMusicIcons.Note),
                contentDescription = null,
                size = iconSize,
                tint = Color.White.copy(alpha = 0.88f),
            )
        }
    }
}

@Composable
fun PlayingEqualizerIndicator(
    isPlaying: Boolean,
    reduceMotion: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    if (!isPlaying || reduceMotion) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.width(3.dp).height(7.dp).clip(RoundedCornerShape(1.5.dp)).background(tint))
            Box(Modifier.width(3.dp).height(13.dp).clip(RoundedCornerShape(1.5.dp)).background(tint))
            Box(Modifier.width(3.dp).height(9.dp).clip(RoundedCornerShape(1.5.dp)).background(tint))
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "PlayingEQ")
    val b1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1",
    )
    val b2 by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2",
    )
    val b3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3",
    )

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(Modifier.width(3.dp).height((14f * b1).dp).clip(RoundedCornerShape(1.5.dp)).background(tint))
        Box(Modifier.width(3.dp).height((14f * b2).dp).clip(RoundedCornerShape(1.5.dp)).background(tint))
        Box(Modifier.width(3.dp).height((14f * b3).dp).clip(RoundedCornerShape(1.5.dp)).background(tint))
    }
}
