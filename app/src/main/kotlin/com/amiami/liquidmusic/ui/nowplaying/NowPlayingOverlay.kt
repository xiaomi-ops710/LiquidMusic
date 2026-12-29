package com.amiami.liquidmusic.ui.nowplaying

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.amiami.liquidmusic.data.lyrics.LrcParser
import com.amiami.liquidmusic.data.lyrics.LyricSyncInterpolator
import com.amiami.liquidmusic.data.lyrics.LyricsRepository
import com.amiami.liquidmusic.domain.model.LyricLine
import com.amiami.liquidmusic.domain.model.Lyrics
import com.amiami.liquidmusic.domain.model.RepeatMode
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.playback.PlaybackUiState
import com.amiami.liquidmusic.playback.QueueReorderHelper
import com.amiami.liquidmusic.playback.audiofx.AudioEffectState
import com.amiami.liquidmusic.playback.output.AudioOutputDevice
import com.amiami.liquidmusic.playback.output.AudioOutputType
import com.amiami.liquidmusic.ui.components.ArtworkImageLoader
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.LocalArtworkImageLoader
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.components.formatDurationMs
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidWallpaperLayer
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.ui.GlasmioReorderableGroup
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSliderStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
private const val LYRIC_POLL_INTERVAL_MS = 60L
private const val LYRIC_MANUAL_SCROLL_PAUSE_MS = 4_000L

enum class NowPlayingStageMode {
    ARTWORK,
    LYRICS,
    QUEUE,
}

/**
 * Pure dismissal policy combining distance and downward fling velocity thresholds.
 */
internal object NowPlayingDismissPolicy {
    const val DISMISS_DISTANCE_DP = 88f
    const val FLING_MIN_DISTANCE_DP = 24f
    const val FLING_VELOCITY_DP_PER_SEC = 650f

    fun shouldDismiss(dragOffsetDp: Float, velocityYDps: Float): Boolean =
        dragOffsetDp >= DISMISS_DISTANCE_DP ||
            (dragOffsetDp >= FLING_MIN_DISTANCE_DP && velocityYDps >= FLING_VELOCITY_DP_PER_SEC)
}

/**
 * Full-screen Apple Music × YouTube Music hybrid Now Playing overlay (Phase 6):
 * - Dynamic artwork-extracted gradient background recorded into [surfaceBackdrop].
 * - Synced lyrics via [LyricsRepository] with 60ms speed-aware monotonic sync, O(log N) binary
 *   search highlighting, interlude `♪` markers, smooth vertical fade mask, tap-to-seek,
 *   manual-scroll pause with jump-to-current pill, and Room-persisted ±0.1s / ±0.5s offset controls.
 * - Reorderable queue via [GlasmioReorderableGroup] synced live to Media3.
 * - Original softly-rounded transport & 3-arc playback device icons, plus `EQ` sheet trigger.
 */
@Composable
fun NowPlayingOverlay(
    visible: Boolean,
    stageMode: NowPlayingStageMode,
    onStageModeChange: (NowPlayingStageMode) -> Unit,
    surfaceBackdrop: LayerBackdrop,
    playbackStateFlow: StateFlow<PlaybackUiState>,
    audioEffectStateFlow: StateFlow<AudioEffectState>,
    outputDeviceFlow: StateFlow<AudioOutputDevice>,
    lyricsRepository: LyricsRepository,
    lyricOffsetsFlow: Flow<Map<String, Double>>,
    readLivePositionMs: () -> Long,
    favoriteIds: Set<String>,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onGoToArtist: (String) -> Unit,
    onShowOutputSwitcher: () -> Unit,
    onOpenEqualizerSheet: () -> Unit,
    onAdjustLyricOffset: (trackId: String, deltaSec: Double) -> Unit,
    onResetLyricOffset: (trackId: String) -> Unit,
    onLyricsAvailabilityChanged: (trackId: String, hasLyrics: Boolean) -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    onStartDemoPlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slideProgress = remember { Animatable(1f) } // 0f = fully open, 1f = hidden below
    val dragOffsetY = remember { Animatable(0f) }
    var mounted by remember { mutableStateOf(visible) }
    var isSliderDragging by remember { mutableStateOf(false) }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            mounted = true
            dragOffsetY.snapTo(0f)
            if (reduceMotion) {
                slideProgress.snapTo(0f)
            } else {
                slideProgress.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 360f))
            }
        } else if (mounted) {
            if (reduceMotion) {
                slideProgress.snapTo(1f)
            } else {
                slideProgress.animateTo(1f, spring(dampingRatio = 0.94f, stiffness = 420f))
            }
            dragOffsetY.snapTo(0f)
            mounted = false
        }
    }

    if (!mounted) return

    // Collect live flows only while mounted so closed overlay costs zero recompositions
    val playbackState by playbackStateFlow.collectAsState()
    val audioEffectState by audioEffectStateFlow.collectAsState()
    val outputDevice by outputDeviceFlow.collectAsState()
    val lyricOffsets by lyricOffsetsFlow.collectAsState(initial = emptyMap())
    val track = playbackState.currentTrack
    val isFavorite = track?.id in favoriteIds
    val currentTrackId = track?.id
    val lyricOffsetSec = currentTrackId?.let { lyricOffsets[it] } ?: 0.0

    // Fetch & cache LRCLIB lyrics for the current track
    var lyricsRetryNonce by remember { mutableIntStateOf(0) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsData by remember { mutableStateOf<Lyrics?>(null) }
    var lyricsLoadedTrackId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentTrackId, lyricsRetryNonce) {
        val activeTrack = track
        if (activeTrack == null) {
            lyricsData = null
            lyricsLoadedTrackId = null
            lyricsLoading = false
            return@LaunchedEffect
        }
        val force = lyricsRetryNonce > 0 && lyricsLoadedTrackId == activeTrack.id
        if (lyricsLoadedTrackId != activeTrack.id) {
            lyricsData = null
        }
        lyricsLoading = true
        val fetched = withContext(Dispatchers.IO) {
            runCatching { lyricsRepository.getLyrics(activeTrack, forceRefresh = force) }.getOrNull()
        }
        lyricsData = fetched
        lyricsLoadedTrackId = activeTrack.id
        lyricsLoading = false
        onLyricsAvailabilityChanged(activeTrack.id, fetched?.hasAnyText == true)
    }

    // High-precision monotonic playback position polled at ~60ms ONLY while Lyrics mode is visible & playing
    var liveLyricsPositionMs by remember { mutableLongStateOf(playbackState.positionMs) }
    LaunchedEffect(currentTrackId, playbackState.positionMs) {
        liveLyricsPositionMs = playbackState.positionMs
    }
    LaunchedEffect(visible, stageMode, playbackState.isPlaying, currentTrackId, playbackState.playbackSpeed) {
        if (!visible || stageMode != NowPlayingStageMode.LYRICS || !playbackState.isPlaying) {
            liveLyricsPositionMs = readLivePositionMs()
            return@LaunchedEffect
        }
        while (isActive) {
            val latest = playbackStateFlow.value
            val direct = readLivePositionMs()
            val interpolated = LyricSyncInterpolator.computePositionMs(
                anchorPositionMs = latest.positionMs,
                anchorElapsedRealtimeMs = latest.positionUpdatedElapsedMs,
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                isPlaying = latest.isPlaying,
                playbackSpeed = latest.playbackSpeed,
                durationMs = latest.durationMs,
            )
            // Prefer fresh engine position when advancing; otherwise keep interpolated position tight
            liveLyricsPositionMs = if (abs(direct - latest.positionMs) > 8L || latest.positionUpdatedElapsedMs <= 0L) {
                direct
            } else {
                interpolated
            }
            delay(LYRIC_POLL_INTERVAL_MS)
        }
    }

    val handleSeekTo: (Long) -> Unit = remember(onSeekTo) {
        { targetMs ->
            liveLyricsPositionMs = targetMs.coerceAtLeast(0L)
            onSeekTo(targetMs)
        }
    }

    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentSliderDragging by rememberUpdatedState(isSliderDragging)

    BackHandler(enabled = visible) { currentOnDismiss() }

    val bgSeed = track?.album?.takeIf { it.isNotBlank() } ?: track?.title ?: "liquidmusic"
    val artworkLoader = LocalArtworkImageLoader.current
    val localArtPath = track?.localArtPath?.takeIf { it.isNotBlank() }
    val remoteArtUrl = track?.artworkUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val fullArtworkBitmap by produceState<Bitmap?>(
        initialValue = artworkLoader?.getBitmapFromMemory(remoteArtUrl, ArtworkSizeTier.FULL)
            ?: artworkLoader?.getBitmapFromMemory(remoteArtUrl, ArtworkSizeTier.CARD),
        key1 = localArtPath,
        key2 = remoteArtUrl,
    ) {
        if (localArtPath != null) {
            val decoded = withContext(Dispatchers.IO) {
                val file = File(localArtPath)
                if (file.exists()) ArtworkImageLoader.decodeFileSampledBitmap(file, ArtworkSizeTier.FULL.maxDimensionPx) else null
            }
            if (decoded != null) {
                value = decoded
                return@produceState
            }
        }
        if (remoteArtUrl != null && artworkLoader != null) {
            value = artworkLoader.loadBitmap(remoteArtUrl, ArtworkSizeTier.FULL) ?: value
        } else {
            value = null
        }
    }

    val paletteCacheKey = track?.id?.let { "$it|${localArtPath.orEmpty()}|${remoteArtUrl.orEmpty()}" } ?: bgSeed
    val extractedPalette by produceState(
        initialValue = ArtworkColorExtractor.fallbackPalette(bgSeed),
        key1 = paletteCacheKey,
        key2 = fullArtworkBitmap,
    ) {
        val bmp = fullArtworkBitmap
        value = if (bmp != null && !bmp.isRecycled) {
            ArtworkColorExtractor.extractFromBitmap(bmp, paletteCacheKey, bgSeed)
        } else {
            ArtworkColorExtractor.fallbackPalette(bgSeed)
        }
    }
    val colorAnimSpec = if (reduceMotion) snap<Color>() else tween<Color>(durationMillis = 600)
    val animatedTop by animateColorAsState(extractedPalette.top, colorAnimSpec, label = "NpBgTop")
    val animatedMid by animateColorAsState(extractedPalette.mid, colorAnimSpec, label = "NpBgMid")
    val animatedBottom by animateColorAsState(extractedPalette.bottom, colorAnimSpec, label = "NpBgBottom")

    val settleDrag: (Float) -> Unit = remember(density, scope) {
        { velocityYPx ->
            val offsetDp = dragOffsetY.value / density.density
            val velocityDp = velocityYPx / density.density
            if (NowPlayingDismissPolicy.shouldDismiss(offsetDp, velocityDp)) {
                currentOnDismiss()
            } else {
                scope.launch {
                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
                }
            }
        }
    }

    // Cooperate seamlessly with scrollable Queue / Lyrics lists when overscrolling at top
    val nestedDismissConnection = remember(scope, density) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && dragOffsetY.value > 0f) {
                    val consumedY = maxOf(available.y, -dragOffsetY.value)
                    val next = (dragOffsetY.value + consumedY).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && !currentSliderDragging && available.y > 0f) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    settleDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    // Sheet-wide axis-locked downward drag with VelocityTracker (never steals horizontal slider scrubs)
    val sheetDismissPointer = Modifier.pointerInput(density, scope) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (currentSliderDragging) return@awaitEachGesture

            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            var totalDx = 0f
            var totalDy = 0f
            var axis = 0 // 0 = undecided, 1 = horizontal/ignored, 2 = downward dismiss

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    if (axis == 2) {
                        val velY = velocityTracker.calculateVelocity().y
                        settleDrag(velY)
                    }
                    break
                }
                if (currentSliderDragging) {
                    if (axis == 2) settleDrag(0f)
                    break
                }
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                velocityTracker.addPosition(change.uptimeMillis, change.position)

                if (axis == 0) {
                    if (change.isConsumed) {
                        axis = 1
                    } else if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                        axis = if (totalDy > 0f && abs(totalDy) > abs(totalDx) * 1.15f) 2 else 1
                    }
                }
                if (axis == 2) {
                    change.consume()
                    val next = (dragOffsetY.value + delta.y).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(next) }
                }
            }
        }
    }

    val overlayAccent = LocalGlassColors.current.accent
    val darkOverlayColors = remember(overlayAccent) {
        defaultGlassColors(isDark = true, accent = overlayAccent)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (slideProgress.value * size.height + dragOffsetY.value).coerceAtLeast(0f)
                val dragRatio = (dragOffsetY.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.25f)
                val scale = 1f - dragRatio * 0.14f
                scaleX = scale
                scaleY = scale
                val cornerActive = dragOffsetY.value > 2f || slideProgress.value > 0.01f
                shape = RoundedCornerShape(if (cornerActive) 28.dp else 0.dp)
                clip = cornerActive
            },
    ) {
        val isTwoColumn = maxWidth >= 600.dp && maxWidth > maxHeight

        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(surfaceBackdrop, reuseContent = true)
                .trackBackdropPosition(surfaceBackdrop),
        ) {
            LiquidWallpaperLayer(
                modifier = Modifier.fillMaxSize(),
                wallpaper = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF08090C))
                            .background(
                                Brush.verticalGradient(
                                    0f to animatedTop,
                                    0.48f to animatedMid,
                                    0.82f to animatedBottom,
                                    1f to Color(0xFF06070A),
                                ),
                            )
                            .background(
                                Brush.radialGradient(
                                    0f to animatedTop.copy(alpha = 0.35f),
                                    1f to Color.Transparent,
                                    center = Offset(540f, 360f),
                                    radius = 960f,
                                ),
                            ),
                    )
                },
                overlay = { _ ->
                    CompositionLocalProvider(LocalGlassColors provides darkOverlayColors) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(nestedDismissConnection)
                                .then(sheetDismissPointer)
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                        ) {
                            // Apple Music-style top grabber pill
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 38.dp, height = 4.5.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.40f)),
                                )
                            }

                            if (track == null) {
                                NowPlayingEmptyBody(
                                    outputDevice = outputDevice,
                                    onShowOutputSwitcher = onShowOutputSwitcher,
                                    onStartDemoPlayback = onStartDemoPlayback,
                                    onDismiss = onDismiss,
                                    modifier = Modifier.weight(1f),
                                )
                            } else if (isTwoColumn) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NowPlayingStage(
                                        mode = stageMode,
                                        track = track,
                                        playbackState = playbackState,
                                        livePositionMs = liveLyricsPositionMs,
                                        lyrics = lyricsData,
                                        lyricsLoading = lyricsLoading,
                                        lyricOffsetSec = lyricOffsetSec,
                                        reduceMotion = reduceMotion,
                                        onSeekTo = handleSeekTo,
                                        onRetryLyrics = { lyricsRetryNonce++ },
                                        onAdjustLyricOffset = { delta -> onAdjustLyricOffset(track.id, delta) },
                                        onResetLyricOffset = { onResetLyricOffset(track.id) },
                                        onToggleShuffle = onToggleShuffle,
                                        onCycleRepeat = onCycleRepeat,
                                        onPlayQueueItem = onPlayQueueItem,
                                        onMoveQueueItem = onMoveQueueItem,
                                        onRemoveQueueItem = onRemoveQueueItem,
                                        onClearUpcoming = onClearUpcoming,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                    NowPlayingControlsColumn(
                                        track = track,
                                        playbackState = playbackState,
                                        audioEffectState = audioEffectState,
                                        outputDevice = outputDevice,
                                        isFavorite = isFavorite,
                                        stageMode = stageMode,
                                        showMetadataRow = true,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSkipNext = onSkipNext,
                                        onSkipPrevious = onSkipPrevious,
                                        onSeekTo = handleSeekTo,
                                        onToggleFavorite = { onToggleFavorite(track) },
                                        onOpenTrackMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                                        onGoToArtist = {
                                            onDismiss()
                                            onGoToArtist(track.artist)
                                        },
                                        onShowOutputSwitcher = onShowOutputSwitcher,
                                        onOpenEqualizerSheet = onOpenEqualizerSheet,
                                        onSliderDragStateChange = { dragging -> isSliderDragging = dragging },
                                        onToggleLyrics = {
                                            onStageModeChange(
                                                if (stageMode == NowPlayingStageMode.LYRICS) {
                                                    NowPlayingStageMode.ARTWORK
                                                } else {
                                                    NowPlayingStageMode.LYRICS
                                                },
                                            )
                                        },
                                        onToggleQueue = {
                                            onStageModeChange(
                                                if (stageMode == NowPlayingStageMode.QUEUE) {
                                                    NowPlayingStageMode.ARTWORK
                                                } else {
                                                    NowPlayingStageMode.QUEUE
                                                },
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .widthIn(max = 460.dp),
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    // Compact top header (Apple Music Lyrics/Queue style)
                                    if (stageMode != NowPlayingStageMode.ARTWORK) {
                                        CompactNowPlayingHeader(
                                            track = track,
                                            isFavorite = isFavorite,
                                            onToggleFavorite = { onToggleFavorite(track) },
                                            onOpenTrackMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                                            onGoToArtist = {
                                                onDismiss()
                                                onGoToArtist(track.artist)
                                            },
                                            onTapArtwork = { onStageModeChange(NowPlayingStageMode.ARTWORK) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp),
                                        )
                                    }

                                    NowPlayingStage(
                                        mode = stageMode,
                                        track = track,
                                        playbackState = playbackState,
                                        livePositionMs = liveLyricsPositionMs,
                                        lyrics = lyricsData,
                                        lyricsLoading = lyricsLoading,
                                        lyricOffsetSec = lyricOffsetSec,
                                        reduceMotion = reduceMotion,
                                        onSeekTo = handleSeekTo,
                                        onRetryLyrics = { lyricsRetryNonce++ },
                                        onAdjustLyricOffset = { delta -> onAdjustLyricOffset(track.id, delta) },
                                        onResetLyricOffset = { onResetLyricOffset(track.id) },
                                        onToggleShuffle = onToggleShuffle,
                                        onCycleRepeat = onCycleRepeat,
                                        onPlayQueueItem = onPlayQueueItem,
                                        onMoveQueueItem = onMoveQueueItem,
                                        onRemoveQueueItem = onRemoveQueueItem,
                                        onClearUpcoming = onClearUpcoming,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                    )

                                    NowPlayingControlsColumn(
                                        track = track,
                                        playbackState = playbackState,
                                        audioEffectState = audioEffectState,
                                        outputDevice = outputDevice,
                                        isFavorite = isFavorite,
                                        stageMode = stageMode,
                                        showMetadataRow = stageMode == NowPlayingStageMode.ARTWORK,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSkipNext = onSkipNext,
                                        onSkipPrevious = onSkipPrevious,
                                        onSeekTo = handleSeekTo,
                                        onToggleFavorite = { onToggleFavorite(track) },
                                        onOpenTrackMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                                        onGoToArtist = {
                                            onDismiss()
                                            onGoToArtist(track.artist)
                                        },
                                        onShowOutputSwitcher = onShowOutputSwitcher,
                                        onOpenEqualizerSheet = onOpenEqualizerSheet,
                                        onSliderDragStateChange = { dragging -> isSliderDragging = dragging },
                                        onToggleLyrics = {
                                            onStageModeChange(
                                                if (stageMode == NowPlayingStageMode.LYRICS) {
                                                    NowPlayingStageMode.ARTWORK
                                                } else {
                                                    NowPlayingStageMode.LYRICS
                                                },
                                            )
                                        },
                                        onToggleQueue = {
                                            onStageModeChange(
                                                if (stageMode == NowPlayingStageMode.QUEUE) {
                                                    NowPlayingStageMode.ARTWORK
                                                } else {
                                                    NowPlayingStageMode.QUEUE
                                                },
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = 480.dp),
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun CompactNowPlayingHeader(
    track: Track,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenTrackMenu: (Rect) -> Unit,
    onGoToArtist: () -> Unit,
    onTapArtwork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var moreAnchor by remember { mutableStateOf<Rect?>(null) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TrackArtwork(
            track = track,
            modifier = Modifier
                .size(48.dp)
                .shadow(8.dp, RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClickLabel = "ジャケット表示へ戻る", onClick = onTapArtwork),
            cornerRadius = 8.dp,
            iconSize = 20.dp,
            sizeTier = ArtworkSizeTier.THUMBNAIL,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist.ifBlank { "LiquidMusic" },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(role = Role.Button, onClick = onGoToArtist),
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (isFavorite) "お気に入りを解除" else "お気に入りに追加",
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onToggleFavorite()
                },
            contentAlignment = Alignment.Center,
        ) {
            LiquidIcon(
                symbol = GlassSymbol.Vector(
                    if (isFavorite) Heroicons.Solid.Star else Heroicons.Outline.Star,
                ),
                contentDescription = if (isFavorite) "お気に入りを解除" else "お気に入りに追加",
                size = 21.dp,
                tint = Color.White.copy(alpha = 0.92f),
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .onGloballyPositioned { moreAnchor = it.boundsInWindow() }
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "曲のメニュー") {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    moreAnchor?.let(onOpenTrackMenu)
                },
            contentAlignment = Alignment.Center,
        ) {
            LiquidIcon(
                symbol = GlassSymbol.Vector(Heroicons.Outline.EllipsisHorizontal),
                contentDescription = "曲のメニュー",
                size = 22.dp,
                tint = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

@Composable
private fun NowPlayingStage(
    mode: NowPlayingStageMode,
    track: Track,
    playbackState: PlaybackUiState,
    livePositionMs: Long,
    lyrics: Lyrics?,
    lyricsLoading: Boolean,
    lyricOffsetSec: Double,
    reduceMotion: Boolean,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onAdjustLyricOffset: (Double) -> Unit,
    onResetLyricOffset: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying || reduceMotion) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 280f),
        label = "ArtworkScale",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (mode) {
            NowPlayingStageMode.ARTWORK -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .widthIn(max = 360.dp)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        }
                        .shadow(24.dp, RoundedCornerShape(14.dp)),
                ) {
                    TrackArtwork(
                        track = track,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 14.dp,
                        iconSize = 84.dp,
                        sizeTier = ArtworkSizeTier.FULL,
                    )
                }
            }

            NowPlayingStageMode.LYRICS -> {
                NowPlayingLyricsStage(
                    trackId = track.id,
                    lyrics = lyrics,
                    isLoading = lyricsLoading,
                    livePositionMs = livePositionMs,
                    lyricOffsetSec = lyricOffsetSec,
                    reduceMotion = reduceMotion,
                    onSeekTo = onSeekTo,
                    onRetry = onRetryLyrics,
                    onAdjustOffset = onAdjustLyricOffset,
                    onResetOffset = onResetLyricOffset,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            NowPlayingStageMode.QUEUE -> {
                NowPlayingQueueStage(
                    playbackState = playbackState,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onPlayQueueItem = onPlayQueueItem,
                    onMoveQueueItem = onMoveQueueItem,
                    onRemoveQueueItem = onRemoveQueueItem,
                    onClearUpcoming = onClearUpcoming,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun NowPlayingLyricsStage(
    trackId: String,
    lyrics: Lyrics?,
    isLoading: Boolean,
    livePositionMs: Long,
    lyricOffsetSec: Double,
    reduceMotion: Boolean,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit,
    onAdjustOffset: (Double) -> Unit,
    onResetOffset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var showOffsetControls by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Timing offset compact chip + expandable ±0.1s / ±0.5s / reset adjuster
        if (lyrics?.hasSynced == true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                val formattedOffset = if (lyricOffsetSec == 0.0) {
                    "±0.0s"
                } else {
                    String.format("%+.1fs", lyricOffsetSec)
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (showOffsetControls || lyricOffsetSec != 0.0) Color.White.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.12f),
                        )
                        .clickable(role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            showOffsetControls = !showOffsetControls
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(Heroicons.Outline.Clock),
                        contentDescription = null,
                        size = 13.dp,
                        tint = Color.White.copy(alpha = 0.88f),
                    )
                    Text(
                        text = "タイミング $formattedOffset",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
            AnimatedVisibility(visible = showOffsetControls) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OffsetStepButton("-0.5") { onAdjustOffset(-0.5) }
                    OffsetStepButton("-0.1") { onAdjustOffset(-0.1) }
                    OffsetStepButton("0.0", emphasized = lyricOffsetSec != 0.0) { onResetOffset() }
                    OffsetStepButton("+0.1") { onAdjustOffset(+0.1) }
                    OffsetStepButton("+0.5") { onAdjustOffset(+0.5) }
                }
            }
        }

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlasmioProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
                        Text(
                            text = "歌詞を読み込み中…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }

            lyrics?.hasSynced == true -> {
                SyncedLyricsList(
                    trackId = trackId,
                    lines = lyrics.synced.orEmpty(),
                    livePositionMs = livePositionMs,
                    lyricOffsetSec = lyricOffsetSec,
                    reduceMotion = reduceMotion,
                    onSeekTo = onSeekTo,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }

            lyrics != null && lyrics.plain.isNotBlank() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalFadeMask()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "同期なし歌詞",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.52f),
                        )
                        Text(
                            text = lyrics.plain.trim(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 21.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Qbub),
                            contentDescription = null,
                            size = 38.dp,
                            tint = Color.White.copy(alpha = 0.58f),
                        )
                        Text(
                            text = "この曲の歌詞は見つかりませんでした",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.88f),
                        )
                        Text(
                            text = "再取得",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .clickable(role = Role.Button, onClick = onRetry)
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetStepButton(
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (emphasized) Color.White else Color.White.copy(alpha = 0.86f),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (emphasized) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
            .clickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(horizontal = 11.dp, vertical = 5.dp),
    )
}

@Composable
private fun SyncedLyricsList(
    trackId: String,
    lines: List<LyricLine>,
    livePositionMs: Long,
    lyricOffsetSec: Double,
    reduceMotion: Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var manualScrollPaused by remember { mutableStateOf(false) }

    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged) {
        if (isDragged) {
            manualScrollPaused = true
        }
    }
    LaunchedEffect(manualScrollPaused, isDragged) {
        if (manualScrollPaused && !isDragged) {
            delay(LYRIC_MANUAL_SCROLL_PAUSE_MS)
            manualScrollPaused = false
        }
    }

    val activeIndex = LrcParser.activeLineIndex(
        lines = lines,
        positionSec = livePositionMs / 1000.0,
        offsetSec = lyricOffsetSec,
    )

    // Smooth auto-follow keeping active line around ~28% down from top
    LaunchedEffect(activeIndex, manualScrollPaused, trackId, viewportHeightPx) {
        if (manualScrollPaused || activeIndex < 0 || activeIndex >= lines.size) return@LaunchedEffect
        val targetOffset = if (viewportHeightPx > 0) -(viewportHeightPx * 0.28f).roundToInt() else 0
        if (reduceMotion) {
            listState.scrollToItem(activeIndex, targetOffset)
        } else {
            runCatching {
                listState.animateScrollToItem(activeIndex, targetOffset)
            }
        }
    }

    Box(modifier = modifier.onSizeChanged { viewportHeightPx = it.height }) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 28.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalFadeMask(),
        ) {
            itemsIndexed(
                items = lines,
                key = { idx, line -> "${trackId}_${idx}_${line.timeSec}" },
            ) { idx, line ->
                val isActive = idx == activeIndex
                val targetColor = if (isActive) Color.White else Color.White.copy(alpha = 0.34f)
                val animatedColor by animateColorAsState(
                    targetValue = targetColor,
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 160),
                    label = "LyricLineColor",
                )
                Text(
                    text = if (line.isInterlude) "♪" else line.text,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = if (line.isInterlude) 26.sp else 23.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = animatedColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            manualScrollPaused = false
                            onSeekTo((line.timeSec * 1000.0).roundToLong())
                        }
                        .padding(vertical = 2.dp, horizontal = 2.dp),
                )
            }
        }

        // Jump-back-to-current pill shown while auto-follow is paused after manual drag
        AnimatedVisibility(
            visible = manualScrollPaused && !isDragged && activeIndex >= 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.88f))
                    .clickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        manualScrollPaused = false
                        val targetOffset = if (viewportHeightPx > 0) -(viewportHeightPx * 0.28f).roundToInt() else 0
                        scope.launch {
                            listState.animateScrollToItem(activeIndex.coerceAtLeast(0), targetOffset)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "現在位置に戻る",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    ),
                    color = Color(0xFF141518),
                )
            }
        }
    }
}

private fun Modifier.verticalFadeMask(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.08f to Color.Black,
                0.86f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun NowPlayingQueueStage(
    playbackState: PlaybackUiState,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    val currentIdx = playbackState.currentIndex
    val upcomingStartIdx = if (currentIdx >= 0) currentIdx + 1 else 0
    val upcomingItems = remember(playbackState.queue, upcomingStartIdx) {
        if (upcomingStartIdx < playbackState.queue.size) {
            playbackState.queue.subList(upcomingStartIdx, playbackState.queue.size)
                .mapIndexed { offset, tr -> upcomingStartIdx + offset to tr }
        } else {
            emptyList()
        }
    }
    val upcomingTracks = remember(upcomingItems) { upcomingItems.map { it.second } }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "次に再生 (${upcomingItems.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (playbackState.shuffleEnabled) accent.copy(alpha = 0.85f)
                            else Color.White.copy(alpha = 0.14f),
                        )
                        .clickable(role = Role.Button, onClickLabel = "シャッフル") {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onToggleShuffle()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(LiquidMusicIcons.Shuffle),
                        contentDescription = "シャッフル",
                        size = 16.dp,
                        tint = Color.White,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (playbackState.repeatMode != RepeatMode.OFF) accent.copy(alpha = 0.85f)
                            else Color.White.copy(alpha = 0.14f),
                        )
                        .clickable(role = Role.Button, onClickLabel = "リピート") {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onCycleRepeat()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(
                            if (playbackState.repeatMode == RepeatMode.ONE) {
                                LiquidMusicIcons.Repeat1
                            } else {
                                LiquidMusicIcons.Repeat
                            },
                        ),
                        contentDescription = "リピート",
                        size = 16.dp,
                        tint = Color.White,
                    )
                }
                if (upcomingItems.isNotEmpty()) {
                    Text(
                        text = "消去",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onClearUpcoming)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (upcomingTracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "次に再生される曲はありません",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.68f),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalFadeMask()
                    .verticalScroll(rememberScrollState()),
            ) {
                // Dark translucent grouped container for smooth reorderable rows
                val queueDarkColors = remember(accent) {
                    defaultGlassColors(isDark = true, accent = accent).copy(
                        elevatedBackground = Color.White.copy(alpha = 0.10f),
                        separator = Color.White.copy(alpha = 0.12f),
                        tertiaryContent = Color.White.copy(alpha = 0.45f),
                    )
                }
                CompositionLocalProvider(LocalGlassColors provides queueDarkColors) {
                    GlasmioReorderableGroup(
                        items = upcomingTracks,
                        onReorder = { reordered ->
                            val move = QueueReorderHelper.findSingleMove(upcomingTracks, reordered)
                            if (move != null) {
                                onMoveQueueItem(upcomingStartIdx + move.first, upcomingStartIdx + move.second)
                            }
                        },
                        dragHandleContentDescription = "順番を変更",
                        moveUpLabel = "上へ移動",
                        moveDownLabel = "下へ移動",
                        separatorStartInset = 50.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) { item ->
                        val absIndex = upcomingItems.firstOrNull { it.second === item }?.first
                            ?: (upcomingStartIdx + upcomingTracks.indexOf(item))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(role = Role.Button) { onPlayQueueItem(absIndex) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TrackArtwork(
                                track = item,
                                modifier = Modifier.size(36.dp),
                                cornerRadius = 7.dp,
                                iconSize = 16.dp,
                                sizeTier = ArtworkSizeTier.THUMBNAIL,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.artist.ifBlank { "LiquidMusic" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = Color.White.copy(alpha = 0.64f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = "キューから削除") {
                                        onRemoveQueueItem(absIndex)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.XMark),
                                    contentDescription = "キューから削除",
                                    size = 13.dp,
                                    tint = Color.White.copy(alpha = 0.56f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingControlsColumn(
    track: Track,
    playbackState: PlaybackUiState,
    audioEffectState: AudioEffectState,
    outputDevice: AudioOutputDevice,
    isFavorite: Boolean,
    stageMode: NowPlayingStageMode,
    showMetadataRow: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenTrackMenu: (Rect) -> Unit,
    onGoToArtist: () -> Unit,
    onShowOutputSwitcher: () -> Unit,
    onOpenEqualizerSheet: () -> Unit,
    onSliderDragStateChange: (Boolean) -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var moreAnchor by remember { mutableStateOf<Rect?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val (systemVolume, onSystemVolumeChange) = rememberSystemMusicVolumeState()
    var isVolumeDragging by remember { mutableStateOf(false) }
    var volumeDragFraction by remember { mutableFloatStateOf(systemVolume) }

    val durationMs = playbackState.durationMs.coerceAtLeast(0L)
    val liveFraction = if (durationMs > 0L) {
        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownFraction = if (isScrubbing) scrubFraction else liveFraction
    val shownPositionMs = if (isScrubbing) (durationMs * scrubFraction).roundToLong() else playbackState.positionMs
    val remainingMs = (durationMs - shownPositionMs).coerceAtLeast(0L)
    val shownVolume = if (isVolumeDragging) volumeDragFraction else systemVolume

    Column(
        modifier = modifier.padding(top = 6.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showMetadataRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist.ifBlank { "LiquidMusic" },
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onGoToArtist),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (isFavorite) "お気に入りを解除" else "お気に入りに追加",
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onToggleFavorite()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(
                            if (isFavorite) Heroicons.Solid.Star else Heroicons.Outline.Star,
                        ),
                        contentDescription = if (isFavorite) "お気に入りを解除" else "お気に入りに追加",
                        size = 22.dp,
                        tint = Color.White.copy(alpha = 0.92f),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .onGloballyPositioned { moreAnchor = it.boundsInWindow() }
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "曲のメニュー") {
                            haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            moreAnchor?.let(onOpenTrackMenu)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(Heroicons.Outline.EllipsisHorizontal),
                        contentDescription = "曲のメニュー",
                        size = 22.dp,
                        tint = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
        }

        // Apple Music-style thumbless white seek bar + timestamps & EQ sheet pill
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GlasmioSlider(
                value = shownFraction,
                onValueChange = { next ->
                    isScrubbing = true
                    scrubFraction = next
                },
                onDragStateChange = { dragging ->
                    isScrubbing = dragging
                    onSliderDragStateChange(dragging)
                },
                onValueChangeFinished = {
                    val targetMs = (durationMs * scrubFraction).roundToLong()
                    isScrubbing = false
                    onSeekTo(targetMs)
                },
                enabled = durationMs > 0L,
                sliderStyle = GlasmioSliderStyle.Thumbless,
                minimumTrackTintColor = Color.White.copy(alpha = 0.88f),
                maximumTrackTintColor = Color.White.copy(alpha = 0.24f),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDurationMs(shownPositionMs).ifEmpty { "0:00" },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.56f),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (audioEffectState.equalizerEnabled) Color.White.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.12f),
                        )
                        .clickable(role = Role.Button, onClickLabel = "イコライザ設定を開く") {
                            haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            onOpenEqualizerSheet()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(Heroicons.Outline.AdjustmentsHorizontal),
                        contentDescription = null,
                        size = 11.dp,
                        tint = Color.White.copy(alpha = 0.88f),
                    )
                    Text(
                        text = if (audioEffectState.equalizerEnabled) "EQ ON" else "EQ",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                    )
                }
                Text(
                    text = "-${formatDurationMs(remainingMs).ifEmpty { "0:00" }}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.56f),
                )
            }
        }

        // Main transport controls using original softly-rounded LiquidMusic vectors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NowPlayingTransportButton(
                icon = LiquidMusicIcons.TransportBack,
                contentDescription = "前の曲",
                touchSize = 56.dp,
                iconSize = 36.dp,
                pressedScale = 0.86f,
                onClick = onSkipPrevious,
            )
            if (playbackState.isBuffering) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "読み込み中") {
                            onTogglePlayPause()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    GlasmioProgressIndicator(color = Color.White, modifier = Modifier.size(34.dp))
                }
            } else {
                NowPlayingTransportButton(
                    icon = if (playbackState.isPlaying) LiquidMusicIcons.TransportPause else LiquidMusicIcons.TransportPlay,
                    contentDescription = if (playbackState.isPlaying) "一時停止" else "再生",
                    touchSize = 68.dp,
                    iconSize = 48.dp,
                    pressedScale = 0.84f,
                    onClick = onTogglePlayPause,
                )
            }
            NowPlayingTransportButton(
                icon = LiquidMusicIcons.TransportForward,
                contentDescription = "次の曲",
                touchSize = 56.dp,
                iconSize = 36.dp,
                pressedScale = 0.86f,
                onClick = onSkipNext,
            )
        }

        // Volume slider (real AudioManager.STREAM_MUSIC, thumbless Apple Music style)
        GlasmioSlider(
            value = shownVolume,
            onValueChange = { next ->
                volumeDragFraction = next
                onSystemVolumeChange(next)
            },
            onDragStateChange = { dragging ->
                isVolumeDragging = dragging
                if (dragging) {
                    volumeDragFraction = systemVolume
                }
                onSliderDragStateChange(dragging)
            },
            sliderStyle = GlasmioSliderStyle.Thumbless,
            minimumTrackTintColor = Color.White.copy(alpha = 0.88f),
            maximumTrackTintColor = Color.White.copy(alpha = 0.24f),
            minimumValueContent = {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Spk),
                    contentDescription = "音量小",
                    size = 14.dp,
                    tint = Color.White.copy(alpha = 0.62f),
                )
            },
            maximumValueContent = {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Solid.SpeakerWave),
                    contentDescription = "音量大",
                    size = 16.dp,
                    tint = Color.White.copy(alpha = 0.62f),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )

        // Bottom footer: 3 evenly spaced icons — Lyrics / PlaybackDevice / Queue
        val deviceIcon = when (outputDevice.type) {
            AudioOutputType.BLUETOOTH -> LiquidMusicIcons.Spkbt
            AudioOutputType.WIRED_HEADSET, AudioOutputType.USB_AUDIO -> LiquidMusicIcons.Headphones
            else -> LiquidMusicIcons.PlaybackDevice
        }
        val showDeviceSubtitle = outputDevice.type != AudioOutputType.SPEAKER && outputDevice.name.isNotBlank()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                FooterModeButton(
                    icon = if (stageMode == NowPlayingStageMode.LYRICS) {
                        LiquidMusicIcons.Qbubfill
                    } else {
                        LiquidMusicIcons.Qbub
                    },
                    contentDescription = "歌詞表示",
                    active = stageMode == NowPlayingStageMode.LYRICS,
                    onClick = onToggleLyrics,
                )
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "出力先を切替") {
                            haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            onShowOutputSwitcher()
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics { contentDescription = "出力先: ${outputDevice.name.ifBlank { "この端末" }}" },
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(deviceIcon),
                        contentDescription = null,
                        size = 24.dp,
                        tint = if (showDeviceSubtitle) Color.White else Color.White.copy(alpha = 0.72f),
                    )
                    if (showDeviceSubtitle) {
                        Text(
                            text = outputDevice.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White.copy(alpha = 0.76f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 108.dp),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                FooterModeButton(
                    icon = LiquidMusicIcons.QueueList,
                    contentDescription = "再生待ちキュー",
                    active = stageMode == NowPlayingStageMode.QUEUE,
                    onClick = onToggleQueue,
                )
            }
        }
    }
}

@Composable
private fun NowPlayingTransportButton(
    icon: ImageVector,
    contentDescription: String,
    touchSize: Dp,
    iconSize: Dp,
    pressedScale: Float,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "TransportScale",
    )

    Box(
        modifier = Modifier
            .size(touchSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        LiquidIcon(
            symbol = GlassSymbol.Vector(icon),
            contentDescription = contentDescription,
            size = iconSize,
            tint = Color.White,
        )
    }
}

@Composable
private fun FooterModeButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (active) Color.White.copy(alpha = 0.86f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            LiquidIcon(
                symbol = GlassSymbol.Vector(icon),
                contentDescription = contentDescription,
                size = 22.dp,
                tint = if (active) Color(0xFF1A1B1E) else Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun rememberSystemMusicVolumeState(): Pair<Float, (Float) -> Unit> {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(AudioManager::class.java)
    }
    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var volumeIndex by remember(audioManager) {
        mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0)
    }
    val lastAppliedIndexRef = remember { mutableIntStateOf(volumeIndex) }

    DisposableEffect(context, audioManager) {
        if (audioManager == null) {
            return@DisposableEffect onDispose {}
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val updated = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                volumeIndex = updated
                lastAppliedIndexRef.intValue = updated
            }
        }
        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val fraction = (volumeIndex.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
    val onVolumeChange: (Float) -> Unit = remember(audioManager, maxVolume) {
        { nextFraction ->
            if (audioManager != null) {
                val targetIndex = (nextFraction.coerceIn(0f, 1f) * maxVolume).roundToInt().coerceIn(0, maxVolume)
                if (targetIndex != lastAppliedIndexRef.intValue) {
                    lastAppliedIndexRef.intValue = targetIndex
                    volumeIndex = targetIndex
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
                }
            }
        }
    }
    return fraction to onVolumeChange
}

@Composable
private fun NowPlayingEmptyBody(
    outputDevice: AudioOutputDevice,
    onShowOutputSwitcher: () -> Unit,
    onStartDemoPlayback: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LiquidIcon(
            symbol = GlassSymbol.Vector(LiquidMusicIcons.Note),
            contentDescription = null,
            size = 64.dp,
            tint = Color.White.copy(alpha = 0.65f),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "再生中の項目なし",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "リストから曲を選ぶか、下のボタンでマイステーションを再生できます。",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.72f),
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LiquidButton(
                title = "マイステーション",
                onClick = onStartDemoPlayback,
                style = ButtonStyle.Prominent,
            )
            LiquidButton(
                title = "閉じる",
                onClick = onDismiss,
                style = ButtonStyle.Regular,
            )
        }
        Spacer(Modifier.height(20.dp))
        val name = outputDevice.name.ifBlank { "この端末" }
        Text(
            text = "出力先: $name（タップして切替）",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.75f),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onShowOutputSwitcher)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
