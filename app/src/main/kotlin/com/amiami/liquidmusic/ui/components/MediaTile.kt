package com.amiami.liquidmusic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.domain.model.Track
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator

private class TileCoordinatesRef {
    var coordinates: LayoutCoordinates? = null
    fun boundsOrNull(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInWindow()
}

private val SHOWCASE_SCRIM_BRUSH = Brush.verticalGradient(
    0f to Color.Transparent,
    0.45f to Color.Black.copy(alpha = 0.38f),
    1f to Color.Black.copy(alpha = 0.72f),
)

/**
 * Plain-Compose square media card designed for edge-to-edge `LazyRow` carousels and grids.
 * Keeps dense scrolling media lightweight while providing high-contrast artwork for floating glass.
 * Stores [LayoutCoordinates] in a plain non-state ref so scrolling never mutates Snapshot state
 * or walks window-coordinate matrices on every frame.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaTile(
    title: String,
    subtitle: String,
    gradientSeed: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 152.dp,
    badge: String? = null,
    track: Track? = null,
    artworkUrl: String? = null,
    isLoading: Boolean = false,
    sizeTier: ArtworkSizeTier = ArtworkSizeTier.CARD,
    onLongClick: ((Rect) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val coordsRef = remember { TileCoordinatesRef() }

    Column(
        modifier = modifier
            .width(width)
            .onGloballyPositioned { coordsRef.coordinates = it }
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick?.let { handler ->
                    { coordsRef.boundsOrNull()?.let(handler) }
                },
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(width)) {
            TrackArtwork(
                track = track,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 12.dp,
                iconSize = 36.dp,
                seedOverride = gradientSeed,
                artworkUrlOverride = artworkUrl,
                sizeTier = sizeTier,
            )
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    GlasmioProgressIndicator(color = Color.White, modifier = Modifier.size(26.dp))
                }
            }
            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Hero card used on Home placeholder carousel.
 * Separates the upper decorative rings (top ~52%) from the lower dark scrim text region so text
 * never collides with the artwork even at large font scales.
 */
@Composable
fun ShowcaseHeroCard(
    eyebrow: String,
    title: String,
    subtitle: String,
    colors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 228.dp,
    badge: String = "LiquidMusic",
) {
    val shape = remember { RoundedCornerShape(20.dp) }
    val bgBrush = remember(colors) { Brush.linearGradient(colors) }
    Box(
        modifier = modifier
            .width(width)
            .heightIn(min = 240.dp)
            .clip(shape)
            .background(bgBrush)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        // Decorative shapes strictly constrained to the upper 52% band.
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .align(Alignment.TopCenter),
        ) {
            val stroke = Stroke(width = 2.dp.toPx())
            drawOval(
                color = Color.White.copy(alpha = 0.48f),
                topLeft = Offset(size.width * 0.18f, size.height * 0.14f),
                size = Size(size.width * 0.44f, size.height * 0.28f),
                style = stroke,
            )
            drawOval(
                color = Color.White.copy(alpha = 0.36f),
                topLeft = Offset(size.width * 0.08f, size.height * 0.36f),
                size = Size(size.width * 0.68f, size.height * 0.36f),
                style = stroke,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.20f),
                radius = size.minDimension * 0.38f,
                center = Offset(size.width * 0.78f, size.height * 0.56f),
            )
        }

        // Bottom dark scrim guaranteeing crisp text contrast.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .align(Alignment.BottomCenter)
                .background(SHOWCASE_SCRIM_BRUSH),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(16.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
            Spacer(modifier = Modifier.height(112.dp))
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 26.sp,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
