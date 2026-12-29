package com.amiami.liquidmusic.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.domain.model.RepeatMode
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.playback.PlaybackUiState
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
private data class MiniPlayerHeaderState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
)

/**
 * Floating Liquid Glass MiniPlayer for phones (< 600dp).
 *
 * When `compactProgress == 0f` (expanded): spans above the bottom dock (`dockHeight + 10.dp`).
 * When `compactProgress == 1f` (compact): morphs smoothly into the center slot between the left
 * `44.dp` active-tab circle and the right `44.dp` floating Search circle with a balanced
 * symmetrical gap (`12.dp` on each side).
 *
 * Collects only distinct metadata changes here; the 250ms position ticker is isolated inside
 * [MiniPlayerProgressBar] so glass surfaces and artwork never recompose 4x/sec.
 */
@Composable
fun PhoneMorphingMiniPlayer(
    playbackStateFlow: StateFlow<PlaybackUiState>,
    compactProgress: State<Float>,
    dockHeight: Dp,
    sideMargin: Dp,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    compactCircleSize: Dp = CompactBottomControlSize,
    pendingLabel: String? = null,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val headerState by remember(playbackStateFlow) {
        playbackStateFlow.map {
            MiniPlayerHeaderState(
                currentTrack = it.currentTrack,
                isPlaying = it.isPlaying,
                isBuffering = it.isBuffering,
                shuffleEnabled = it.shuffleEnabled,
                repeatMode = it.repeatMode,
            )
        }.distinctUntilChanged()
    }.collectAsState(initial = MiniPlayerHeaderState())
    val showSpinner = headerState.isBuffering || !pendingLabel.isNullOrBlank()

    val metrics = remember(dockHeight, sideMargin, compactCircleSize) {
        MiniPlayerLayoutMetrics(
            dockHeightDp = dockHeight.value,
            sideMarginDp = sideMargin.value,
            compactCircleSizeDp = compactCircleSize.value,
        )
    }

    val swipeX = remember { Animatable(0f) }
    val swipeY = remember { Animatable(0f) }
    val horizontalThresholdPx = with(density) { 48.dp.toPx() }
    val verticalThresholdPx = with(density) { 36.dp.toPx() }
    val maxPreviewY = with(density) { 24.dp.toPx() }

    val expandedHeight = metrics.expandedHeightDp.dp
    val compactHeight = compactCircleSize
    val expandedBottomOffset = dockHeight + 10.dp
    val compactBottomOffset = (dockHeight - compactHeight) / 2f

    val track = headerState.currentTrack

    Box(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val p = compactProgress.value.coerceIn(0f, 1f)
                val totalSidePx = metrics.horizontalInsetDp(p).dp.roundToPx()
                val heightPx = lerp(expandedHeight, compactHeight, p).roundToPx()
                val bottomOffsetPx = lerp(expandedBottomOffset, compactBottomOffset, p).roundToPx()
                val childWidth = (constraints.maxWidth - totalSidePx * 2).coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(childWidth, heightPx))
                val layoutHeight = heightPx + bottomOffsetPx
                layout(constraints.maxWidth, layoutHeight) {
                    placeable.placeRelative(
                        x = totalSidePx,
                        y = 0,
                    )
                }
            }
            .graphicsLayer {
                translationX = swipeX.value
                translationY = swipeY.value
            },
    ) {
        LiquidPane(
            recipe = GlassRecipe.RegularMedium,
            shape = CircleShape,
            alignment = Alignment.CenterStart,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Swipeable & tappable track info region (isolated from transport buttons)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = track?.let { "再生中: ${it.title}、${it.artist}" }
                                    ?: "再生中の項目なし。タップしてプレイヤーを開く"
                                onClick {
                                    onOpenNowPlaying()
                                    true
                                }
                            }
                            .pointerInput(onOpenNowPlaying, onSkipNext, onSkipPrevious) {
                                val touchSlop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    var axis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                                    var prevPos = down.position
                                    var cancelled = false

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        val delta = change.position - prevPos
                                        prevPos = change.position
                                        totalDx += delta.x
                                        totalDy += delta.y

                                        if (axis == 0) {
                                            if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                                axis = if (abs(totalDx) > abs(totalDy) * 1.2f) 1 else 2
                                            }
                                        }
                                        if (axis == 1) {
                                            change.consume()
                                            scope.launch {
                                                swipeX.snapTo((totalDx * 0.42f).coerceIn(-horizontalThresholdPx, horizontalThresholdPx))
                                            }
                                        } else if (axis == 2 && totalDy < 0f) {
                                            change.consume()
                                            scope.launch {
                                                swipeY.snapTo((totalDy * 0.35f).coerceIn(-maxPreviewY, 0f))
                                            }
                                        } else if (change.isConsumed) {
                                            cancelled = true
                                        }
                                    }

                                    if (!cancelled) {
                                        when (axis) {
                                            0 -> onOpenNowPlaying()
                                            1 -> {
                                                if (totalDx < -horizontalThresholdPx) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    onSkipNext()
                                                } else if (totalDx > horizontalThresholdPx) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    onSkipPrevious()
                                                }
                                            }
                                            2 -> {
                                                if (totalDy < -verticalThresholdPx) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    onOpenNowPlaying()
                                                }
                                            }
                                        }
                                    }
                                    scope.launch {
                                        swipeX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f))
                                    }
                                    scope.launch {
                                        swipeY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 460f))
                                    }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .layout { measurable, _ ->
                                    val p = compactProgress.value.coerceIn(0f, 1f)
                                    val artSize = metrics.artworkSizeDp(p).dp.roundToPx()
                                    val placeable = measurable.measure(Constraints.fixed(artSize, artSize))
                                    layout(artSize, artSize) { placeable.placeRelative(0, 0) }
                                }
                                .graphicsLayer {
                                    val p = compactProgress.value.coerceIn(0f, 1f)
                                    shape = RoundedCornerShape(metrics.artworkCornerDp(p).dp)
                                    clip = true
                                },
                        ) {
                            TrackArtwork(
                                track = track,
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 0.dp,
                                iconSize = 16.dp,
                                sizeTier = ArtworkSizeTier.THUMBNAIL,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = track?.title ?: pendingLabel ?: "再生中の項目なし",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                ),
                                color = if (track != null || !pendingLabel.isNullOrBlank()) colors.content else colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitleText = when {
                                track == null && !pendingLabel.isNullOrBlank() -> "読み込み中…"
                                track != null && showSpinner -> "${track.artist.ifBlank { "LiquidMusic" }} · 読み込み中…"
                                track != null -> track.artist.ifBlank { "LiquidMusic" }
                                else -> "曲をタップして再生"
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .layout { measurable, constraints ->
                                        val p = compactProgress.value.coerceIn(0f, 1f)
                                        val alpha = (1f - p / 0.65f).coerceIn(0f, 1f)
                                        val placeable = measurable.measure(constraints)
                                        val h = (placeable.height * alpha).roundToInt()
                                        layout(placeable.width, h) {
                                            placeable.placeRelativeWithLayer(0, 0) { this.alpha = alpha }
                                        }
                                    },
                            )
                        }
                    }

                    // Play / Pause button (shows compact spinner while resolving/buffering)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (headerState.isPlaying) "一時停止" else "再生",
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onTogglePlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (showSpinner) {
                            GlasmioProgressIndicator(
                                color = colors.content,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(
                                    if (headerState.isPlaying) LiquidMusicIcons.TransportPause else LiquidMusicIcons.TransportPlay,
                                ),
                                contentDescription = if (headerState.isPlaying) "一時停止" else "再生",
                                size = 19.dp,
                                tint = colors.content,
                            )
                        }
                    }

                    // Next button gracefully collapses when docked into compact pill
                    Box(
                        modifier = Modifier
                            .layout { measurable, _ ->
                                val p = compactProgress.value.coerceIn(0f, 1f)
                                val visibility = (1f - p / 0.45f).coerceIn(0f, 1f)
                                val fullW = 34.dp.roundToPx()
                                val w = (fullW * visibility).roundToInt()
                                val h = 36.dp.roundToPx()
                                val placeable = measurable.measure(Constraints.fixed(fullW, h))
                                layout(w, h) {
                                    if (visibility > 0.05f) {
                                        placeable.placeRelativeWithLayer(0, 0) {
                                            this.alpha = visibility
                                        }
                                    }
                                }
                            }
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "次の曲") {
                                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onSkipNext()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.TransportForward),
                            contentDescription = "次の曲",
                            size = 19.dp,
                            tint = colors.content,
                        )
                    }
                }

                // Thin bottom playback progress indicator (isolated 4Hz collector, GPU scaleX)
                if (track != null) {
                    MiniPlayerProgressBar(
                        playbackStateFlow = playbackStateFlow,
                        compactProgress = compactProgress,
                        accent = MaterialTheme.colorScheme.primary,
                        trackColor = colors.content.copy(alpha = 0.10f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                    )
                }
            }
        }
    }
}

/**
 * Centered floating Liquid Glass MiniPlayer for tablets / wide screens (>= 600dp).
 */
@Composable
fun TabletFloatingMiniPlayer(
    playbackStateFlow: StateFlow<PlaybackUiState>,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    modifier: Modifier = Modifier,
    pendingLabel: String? = null,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary

    val headerState by remember(playbackStateFlow) {
        playbackStateFlow.map {
            MiniPlayerHeaderState(
                currentTrack = it.currentTrack,
                isPlaying = it.isPlaying,
                isBuffering = it.isBuffering,
                shuffleEnabled = it.shuffleEnabled,
                repeatMode = it.repeatMode,
            )
        }.distinctUntilChanged()
    }.collectAsState(initial = MiniPlayerHeaderState())
    val showSpinner = headerState.isBuffering || !pendingLabel.isNullOrBlank()
    val track = headerState.currentTrack

    LiquidPane(
        recipe = GlassRecipe.RegularMedium,
        shape = CircleShape,
        alignment = Alignment.CenterStart,
        modifier = modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .height(62.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MiniPlayerIconAction(
                    icon = {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Shuffle),
                            contentDescription = "シャッフル",
                            size = 18.dp,
                            tint = if (headerState.shuffleEnabled) accent else colors.secondaryContent,
                        )
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onToggleShuffle()
                    },
                )
                MiniPlayerIconAction(
                    icon = {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.TransportBack),
                            contentDescription = "前の曲",
                            size = 19.dp,
                            tint = colors.content,
                        )
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onSkipPrevious()
                    },
                )
                MiniPlayerIconAction(
                    icon = {
                        if (showSpinner) {
                            GlasmioProgressIndicator(
                                color = colors.content,
                                modifier = Modifier.size(19.dp),
                            )
                        } else {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(
                                    if (headerState.isPlaying) LiquidMusicIcons.TransportPause else LiquidMusicIcons.TransportPlay,
                                ),
                                contentDescription = if (headerState.isPlaying) "一時停止" else "再生",
                                size = 22.dp,
                                tint = colors.content,
                            )
                        }
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onTogglePlayPause()
                    },
                )
                MiniPlayerIconAction(
                    icon = {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.TransportForward),
                            contentDescription = "次の曲",
                            size = 19.dp,
                            tint = colors.content,
                        )
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onSkipNext()
                    },
                )
                MiniPlayerIconAction(
                    icon = {
                        val iconVec = if (headerState.repeatMode == RepeatMode.ONE) {
                            LiquidMusicIcons.Repeat1
                        } else {
                            LiquidMusicIcons.Repeat
                        }
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(iconVec),
                            contentDescription = "リピート",
                            size = 18.dp,
                            tint = if (headerState.repeatMode != RepeatMode.OFF) accent else colors.secondaryContent,
                        )
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onCycleRepeat()
                    },
                )

                Spacer(Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenNowPlaying)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TrackArtwork(
                        track = track,
                        modifier = Modifier.size(40.dp),
                        cornerRadius = 9.dp,
                        iconSize = 18.dp,
                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.title ?: pendingLabel ?: "再生中の項目なし",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (track != null || !pendingLabel.isNullOrBlank()) colors.content else colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val tabletSubtitle = when {
                            track == null && !pendingLabel.isNullOrBlank() -> "読み込み中…"
                            track != null && showSpinner -> "${track.artist.ifBlank { "LiquidMusic" }} · 読み込み中…"
                            track != null -> track.artist.ifBlank { "LiquidMusic" }
                            else -> "タップして再生画面を開く"
                        }
                        Text(
                            text = tabletSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                MiniPlayerIconAction(
                    icon = {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(Heroicons.Solid.QueueList),
                            contentDescription = "再生画面を開く",
                            size = 19.dp,
                            tint = colors.content,
                        )
                    },
                    onClick = onOpenNowPlaying,
                )
            }

            if (track != null) {
                MiniPlayerProgressBar(
                    playbackStateFlow = playbackStateFlow,
                    compactProgress = null,
                    accent = accent,
                    trackColor = colors.content.copy(alpha = 0.10f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                )
            }
        }
    }
}

/**
 * Fixed-height floating Liquid Glass MiniPlayer anchored directly above `GlasmioFloatingSearch`
 * when the phone search screen is active and the IME keyboard is hidden.
 */
@Composable
fun SearchFloatingMiniPlayer(
    playbackStateFlow: StateFlow<PlaybackUiState>,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
    pendingLabel: String? = null,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val headerState by remember(playbackStateFlow) {
        playbackStateFlow.map {
            MiniPlayerHeaderState(
                currentTrack = it.currentTrack,
                isPlaying = it.isPlaying,
                isBuffering = it.isBuffering,
                shuffleEnabled = it.shuffleEnabled,
                repeatMode = it.repeatMode,
            )
        }.distinctUntilChanged()
    }.collectAsState(initial = MiniPlayerHeaderState())
    val showSpinner = headerState.isBuffering || !pendingLabel.isNullOrBlank()
    val track = headerState.currentTrack

    val swipeX = remember { Animatable(0f) }
    val swipeY = remember { Animatable(0f) }
    val horizontalThresholdPx = with(density) { 48.dp.toPx() }
    val verticalThresholdPx = with(density) { 36.dp.toPx() }
    val maxPreviewY = with(density) { 24.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .graphicsLayer {
                translationX = swipeX.value
                translationY = swipeY.value
            },
    ) {
        LiquidPane(
            recipe = GlassRecipe.RegularMedium,
            shape = CircleShape,
            alignment = Alignment.CenterStart,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = track?.let { "再生中: ${it.title}、${it.artist}" }
                                    ?: "再生中の項目なし。タップしてプレイヤーを開く"
                                onClick {
                                    onOpenNowPlaying()
                                    true
                                }
                            }
                            .pointerInput(onOpenNowPlaying, onSkipNext, onSkipPrevious) {
                                val touchSlop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    var axis = 0
                                    var prevPos = down.position
                                    var cancelled = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        val delta = change.position - prevPos
                                        prevPos = change.position
                                        totalDx += delta.x
                                        totalDy += delta.y
                                        if (axis == 0 && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                                            axis = if (abs(totalDx) > abs(totalDy) * 1.2f) 1 else 2
                                        }
                                        if (axis == 1) {
                                            change.consume()
                                            scope.launch {
                                                swipeX.snapTo((totalDx * 0.42f).coerceIn(-horizontalThresholdPx, horizontalThresholdPx))
                                            }
                                        } else if (axis == 2 && totalDy < 0f) {
                                            change.consume()
                                            scope.launch {
                                                swipeY.snapTo((totalDy * 0.35f).coerceIn(-maxPreviewY, 0f))
                                            }
                                        } else if (change.isConsumed) {
                                            cancelled = true
                                        }
                                    }
                                    if (!cancelled) {
                                        when (axis) {
                                            0 -> onOpenNowPlaying()
                                            1 -> if (totalDx < -horizontalThresholdPx) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onSkipNext()
                                            } else if (totalDx > horizontalThresholdPx) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onSkipPrevious()
                                            }
                                            2 -> if (totalDy < -verticalThresholdPx) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onOpenNowPlaying()
                                            }
                                        }
                                    }
                                    scope.launch { swipeX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f)) }
                                    scope.launch { swipeY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 460f)) }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TrackArtwork(
                            track = track,
                            modifier = Modifier.size(38.dp),
                            cornerRadius = 9.dp,
                            iconSize = 16.dp,
                            sizeTier = ArtworkSizeTier.THUMBNAIL,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = track?.title ?: pendingLabel ?: "再生中の項目なし",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                ),
                                color = if (track != null || !pendingLabel.isNullOrBlank()) colors.content else colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitleText = when {
                                track == null && !pendingLabel.isNullOrBlank() -> "読み込み中…"
                                track != null && showSpinner -> "${track.artist.ifBlank { "LiquidMusic" }} · 読み込み中…"
                                track != null -> track.artist.ifBlank { "LiquidMusic" }
                                else -> "曲をタップして再生"
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (headerState.isPlaying) "一時停止" else "再生",
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onTogglePlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (showSpinner) {
                            GlasmioProgressIndicator(
                                color = colors.content,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(
                                    if (headerState.isPlaying) LiquidMusicIcons.TransportPause else LiquidMusicIcons.TransportPlay,
                                ),
                                contentDescription = if (headerState.isPlaying) "一時停止" else "再生",
                                size = 19.dp,
                                tint = colors.content,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "次の曲") {
                                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onSkipNext()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.TransportForward),
                            contentDescription = "次の曲",
                            size = 19.dp,
                            tint = colors.content,
                        )
                    }
                }

                if (track != null) {
                    MiniPlayerProgressBar(
                        playbackStateFlow = playbackStateFlow,
                        compactProgress = null,
                        accent = MaterialTheme.colorScheme.primary,
                        trackColor = colors.content.copy(alpha = 0.10f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    playbackStateFlow: StateFlow<PlaybackUiState>,
    compactProgress: State<Float>?,
    accent: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val progress by remember(playbackStateFlow) {
        playbackStateFlow.map { s ->
            if (s.durationMs > 0L) (s.positionMs.toFloat() / s.durationMs.toFloat()).coerceIn(0f, 1f)
            else 0f
        }.distinctUntilChanged()
    }.collectAsState(initial = 0f)

    if (progress <= 0f) return

    Box(
        modifier = modifier
            .height(2.dp)
            .graphicsLayer {
                alpha = if (compactProgress != null) {
                    (1f - compactProgress.value.coerceIn(0f, 1f) / 0.55f).coerceIn(0f, 1f)
                } else {
                    1f
                }
            }
            .clip(CircleShape)
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = progress
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .clip(CircleShape)
                .background(accent),
        )
    }
}

@Composable
private fun MiniPlayerIconAction(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}
