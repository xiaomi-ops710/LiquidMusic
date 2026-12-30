package com.amiami.liquidmusic.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.data.download.DownloadProgress
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.icons.Heroicons
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.GlasmioContextualAction
import io.github.neoruaa.glasmio.ui.GlasmioListSwipeActions
import io.github.neoruaa.glasmio.ui.GlasmioSwipeActionsConfiguration
import kotlin.math.roundToInt

private class RowCoordinatesRef {
    var coordinates: LayoutCoordinates? = null
    fun boundsOrNull(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInWindow()
}

/**
 * High-performance plain-Compose track row with LiquidDroid swipe actions
 * (leading = Play Next, trailing = Favorite/Unfavorite), long-press menu, inline EQ / buffering
 * indicator, and download / hidden state badges.
 * Uses plain [RowCoordinatesRef] holders so scrolling never mutates Snapshot state or computes
 * `boundsInWindow()` per frame.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenMenu: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    trackNumber: Int? = null,
    showTopSeparator: Boolean = false,
    isLoading: Boolean = false,
    isDisliked: Boolean = false,
    downloadProgress: DownloadProgress? = null,
) {
    val colors = LocalGlassColors.current
    val rowCoords = remember { RowCoordinatesRef() }
    val moreCoords = remember { RowCoordinatesRef() }

    val leadingConfig = remember(onPlayNext) {
        GlasmioSwipeActionsConfiguration(
            actions = listOf(
                GlasmioContextualAction(
                    title = "次に再生",
                    systemName = "play.next",
                    backgroundColor = Color(0xFF0A84FF),
                    handler = onPlayNext,
                ),
            ),
            performsFirstActionWithFullSwipe = true,
        )
    }
    val trailingConfig = remember(isFavorite, onToggleFavorite) {
        GlasmioSwipeActionsConfiguration(
            actions = listOf(
                GlasmioContextualAction(
                    title = if (isFavorite) "解除" else "お気に入り",
                    systemName = if (isFavorite) "star.fill" else "star",
                    backgroundColor = Color(0xFFFA2D48),
                    handler = onToggleFavorite,
                ),
            ),
            performsFirstActionWithFullSwipe = true,
        )
    }

    GlasmioListSwipeActions(
        modifier = modifier.fillMaxWidth(),
        leadingSwipeActions = leadingConfig,
        trailingSwipeActions = trailingConfig,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showTopSeparator) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 70.dp, end = 14.dp)
                        .height(0.5.dp)
                        .background(colors.separator),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .alpha(if (isDisliked) 0.55f else 1f)
                    .onGloballyPositioned { rowCoords.coordinates = it }
                    .combinedClickable(
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = { rowCoords.boundsOrNull()?.let(onOpenMenu) },
                    )
                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (trackNumber != null) {
                    Box(
                        modifier = Modifier.width(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isLoading -> GlasmioProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            isCurrent -> PlayingEqualizerIndicator(
                                isPlaying = isPlaying,
                                reduceMotion = reduceMotion,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            else -> Text(
                                text = trackNumber.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.secondaryContent,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.size(46.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TrackArtwork(
                            track = track,
                            modifier = Modifier.size(46.dp),
                            cornerRadius = 9.dp,
                            iconSize = 20.dp,
                            sizeTier = ArtworkSizeTier.THUMBNAIL,
                        )
                        if (isLoading || isCurrent) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLoading) {
                                    GlasmioProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    PlayingEqualizerIndicator(
                                        isPlaying = isPlaying,
                                        reduceMotion = reduceMotion,
                                        tint = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                        append(track.artist.ifBlank { "LiquidMusic" })
                        if (track.album.isNotBlank()) {
                            append(" · ")
                            append(track.album)
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                when {
                    downloadProgress?.status == DownloadStatus.DOWNLOADING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            GlasmioProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            if (downloadProgress.totalBytes > 0L) {
                                Text(
                                    text = "${(downloadProgress.fraction * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    track.isDownloaded -> {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(Heroicons.Solid.ArrowDownCircle),
                            contentDescription = "オフライン保存済み",
                            size = 16.dp,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    track.source == AudioSource.UPLOAD -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.content.copy(alpha = 0.08f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "端末内",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = colors.secondaryContent,
                                maxLines = 1,
                            )
                        }
                    }
                }

                val durationLabel = remember(track.durationMs) { formatDurationMs(track.durationMs) }
                if (durationLabel.isNotEmpty()) {
                    Text(
                        text = durationLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryContent,
                        maxLines = 1,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .onGloballyPositioned { moreCoords.coordinates = it }
                        .clickable(role = Role.Button) {
                            (moreCoords.boundsOrNull() ?: rowCoords.boundsOrNull())?.let(onOpenMenu)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.More,
                        contentDescription = "${track.title}のメニュー",
                        size = 20.dp,
                        tint = colors.secondaryContent,
                    )
                }
            }
        }
    }
}

@Composable
fun TrackRowSpacer() {
    Spacer(modifier = Modifier.height(2.dp))
}
