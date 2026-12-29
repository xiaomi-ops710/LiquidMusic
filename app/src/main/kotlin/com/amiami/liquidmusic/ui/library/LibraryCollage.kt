package com.amiami.liquidmusic.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.components.artworkGradientColors
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import java.util.Locale

/**
 * Shared icon+label wrapper around `LiquidButton` matching LiquidDroid v0.4.0's content-slot API.
 */
@Composable
fun LibraryActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Regular,
    enabled: Boolean = true,
) {
    LiquidButton(
        onClick = onClick,
        style = style,
        enabled = enabled,
        modifier = modifier,
    ) {
        val tint = LocalContentColor.current
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LiquidIcon(
                symbol = GlassSymbol.Vector(icon),
                contentDescription = null,
                size = 17.dp,
                tint = tint,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Pure formatting and grouping helpers for Phase 5 library views (unit-tested on JVM).
 */
object LibraryUiHelpers {
    fun formatFileSizeBytes(bytes: Long?): String {
        val value = bytes ?: return ""
        if (value <= 0L) return ""
        return when {
            value >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", value / 1_073_741_824.0)
            value >= 1_048_576L -> String.format(Locale.US, "%.1f MB", value / 1_048_576.0)
            value >= 1024L -> String.format(Locale.US, "%.0f KB", value / 1024.0)
            else -> "$value B"
        }
    }

    data class ArtistGroup(
        val name: String,
        val tracks: List<Track>,
        val representativeTrack: Track,
    )

    data class AlbumGroup(
        val key: String,
        val title: String,
        val artist: String,
        val tracks: List<Track>,
        val representativeTrack: Track,
    )

    fun groupByArtist(tracks: List<Track>): List<ArtistGroup> =
        tracks
            .groupBy { it.artist.trim().ifBlank { "不明なアーティスト" } }
            .entries
            .sortedBy { it.key.lowercase(Locale.ROOT) }
            .map { (name, items) ->
                val rep = items.firstOrNull { !it.localArtPath.isNullOrBlank() || !it.artworkUrl.isNullOrBlank() }
                    ?: items.first()
                ArtistGroup(name = name, tracks = items, representativeTrack = rep)
            }

    fun groupByAlbum(tracks: List<Track>): List<AlbumGroup> =
        tracks
            .groupBy { tr -> "${tr.artist.trim()}|${tr.album.trim()}" }
            .entries
            .sortedBy { it.value.firstOrNull()?.album.orEmpty().lowercase(Locale.ROOT) }
            .map { (key, items) ->
                val rep = items.firstOrNull { !it.localArtPath.isNullOrBlank() || !it.artworkUrl.isNullOrBlank() }
                    ?: items.first()
                AlbumGroup(
                    key = key,
                    title = rep.album.ifBlank { "不明なアルバム" },
                    artist = rep.artist.ifBlank { "不明なアーティスト" },
                    tracks = items,
                    representativeTrack = rep,
                )
            }
}

/**
 * Renders a playlist 2x2 collage, single-track cover, folder tile, or gradient fallback.
 */
@Composable
fun PlaylistArtworkCollage(
    tracks: List<Track>,
    seed: String,
    isFolder: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 36.dp,
) {
    val colors = LocalGlassColors.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    if (isFolder) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(colors.content.copy(alpha = if (colors.isDark) 0.14f else 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            LiquidIcon(
                symbol = GlassSymbol.Vector(Heroicons.Solid.Folder),
                contentDescription = null,
                size = iconSize,
                tint = colors.secondaryContent,
            )
        }
        return
    }

    val artCandidates = remember(tracks) {
        val withArt = tracks.filter { !it.localArtPath.isNullOrBlank() || !it.artworkUrl.isNullOrBlank() }
        if (withArt.size >= 4) withArt.take(4) else withArt.ifEmpty { tracks.take(1) }
    }

    when {
        artCandidates.size >= 4 -> {
            Column(
                modifier = modifier.clip(shape),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    TrackArtwork(
                        track = artCandidates[0],
                        cornerRadius = 0.dp,
                        iconSize = 18.dp,
                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    TrackArtwork(
                        track = artCandidates[1],
                        cornerRadius = 0.dp,
                        iconSize = 18.dp,
                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    TrackArtwork(
                        track = artCandidates[2],
                        cornerRadius = 0.dp,
                        iconSize = 18.dp,
                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    TrackArtwork(
                        track = artCandidates[3],
                        cornerRadius = 0.dp,
                        iconSize = 18.dp,
                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
        artCandidates.isNotEmpty() -> {
            TrackArtwork(
                track = artCandidates.first(),
                cornerRadius = cornerRadius,
                iconSize = iconSize,
                seedOverride = seed,
                sizeTier = ArtworkSizeTier.CARD,
                modifier = modifier,
            )
        }
        else -> {
            val gradient = remember(seed) { artworkGradientColors(seed) }
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Plnote),
                    contentDescription = null,
                    size = iconSize,
                    tint = Color.White.copy(alpha = 0.90f),
                )
            }
        }
    }
}

@Composable
fun FavoriteStarTileArtwork(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 44.dp,
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.92f),
                        accent.copy(alpha = 0.65f),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        LiquidIcon(
            symbol = GlassSymbol.Vector(Heroicons.Solid.Star),
            contentDescription = null,
            size = iconSize,
            tint = Color.White,
        )
    }
}
