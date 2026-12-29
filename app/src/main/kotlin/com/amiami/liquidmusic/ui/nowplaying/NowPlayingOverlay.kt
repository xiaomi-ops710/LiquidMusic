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
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.amiami.liquidmusic.data.lyrics.LrcParser
import com.amiami.liquidmusic.data.lyrics.LyricSyncInterpolator
import com.amiami.liquidmusic.data.lyrics.LyricsRepository
import com.amiami.liquidmusic.domain.model.LyricLine
import com.amiami.liquidmusic.domain.model.Lyrics
import com.amiami.liquidmusic.domain.model.RepeatMode
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.playback.PlaybackUiState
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
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidWallpaperLayer
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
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
private const val QUEUE_ROW_HEIGHT_DP = 60f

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

@Immutable
internal data class NowPlayingMorphLayout(
    val artSizeDp: Float,
    val artXDp: Float,
    val artYDp: Float,
    val artCornerDp: Float,
    val artShadowDp: Float,
    val metaStartXDp: Float,
    val metaYDp: Float,
    val panelTopDp: Float,
    val panelAlpha: Float,
    val panelTranslationYDp: Float,
    val titleFontSp: Float,
    val artistFontSp: Float,
)

/**
 * Pure geometry calculator for the shared-element-style morph between full Artwork view (`p = 0`)
 * and compact Lyrics / Queue header (`p = 1`). Guarantees zero artwork/metadata overlap across
 * tall and short screens.
 */
internal object NowPlayingMorphGeometry {
    const val COMPACT_ART_SIZE_DP = 48f
    const val COMPACT_META_START_X_DP = 60f
    const val META_ROW_HEIGHT_DP = 52f
    const val ART_TO_META_GAP_DP = 18f
    const val COMPACT_PANEL_TOP_DP = 60f

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun compute(
        stageWidthDp: Float,
        stageHeightDp: Float,
        compactProgress: Float,
    ): NowPlayingMorphLayout {
        val p = compactProgress.coerceIn(0f, 1f)
        val safeW = stageWidthDp.coerceAtLeast(160f)
        val safeH = stageHeightDp.coerceAtLeast(220f)

        val maxArtWidth = minOf(safeW * 0.94f, 368f)
        val maxArtHeight = (safeH - META_ROW_HEIGHT_DP - ART_TO_META_GAP_DP - 20f).coerceAtLeast(120f)
        val artSize0 = minOf(maxArtWidth, maxArtHeight)
        val totalBlock0 = artSize0 + ART_TO_META_GAP_DP + META_ROW_HEIGHT_DP
        val artY0 = ((safeH - totalBlock0) / 2f).coerceAtLeast(4f)
        val artX0 = (safeW - artSize0) / 2f
        val metaY0 = artY0 + artSize0 + ART_TO_META_GAP_DP

        // Shrink & lift artwork first so it clears vertically before metadata glides up beside it
        val artT = smoothStep(0f, 0.72f, p)
        val metaSlideT = smoothStep(0.55f, 1f, p)
        val metaIndentT = smoothStep(0.50f, 1f, p)
        val panelT = smoothStep(0.35f, 1f, p)

        val artSize = lerp(artSize0, COMPACT_ART_SIZE_DP, artT)
        val artX = lerp(artX0, 0f, artT)
        val artY = lerp(artY0, 0f, artT)
        val metaY = lerp(metaY0, 0f, metaSlideT)
        val metaStartX = lerp(0f, COMPACT_META_START_X_DP, metaIndentT)

        return NowPlayingMorphLayout(
            artSizeDp = artSize,
            artXDp = artX,
            artYDp = artY,
            artCornerDp = lerp(14f, 8f, artT),
            artShadowDp = lerp(24f, 8f, artT),
            metaStartXDp = metaStartX,
            metaYDp = metaY,
            panelTopDp = COMPACT_PANEL_TOP_DP,
            panelAlpha = panelT,
            panelTranslationYDp = lerp(26f, 0f, panelT),
            titleFontSp = lerp(21f, 16.5f, p),
            artistFontSp = lerp(17.5f, 14f, p),
        )
    }
}

/**
 * Pure vertical reorder threshold math for the transparent queue drag handle.
 */
internal object QueueDragReorderMath {
    const val SWAP_THRESHOLD_RATIO = 0.55f

    fun computeTargetIndex(
        currentIndex: Int,
        dragOffsetPx: Float,
        rowHeightPx: Float,
        itemCount: Int,
    ): Int {
        if (itemCount <= 1 || rowHeightPx <= 1f) return currentIndex.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        val threshold = rowHeightPx * SWAP_THRESHOLD_RATIO
        return when {
            dragOffsetPx >= threshold && currentIndex < itemCount - 1 -> currentIndex + 1
            dragOffsetPx <= -threshold && currentIndex > 0 -> currentIndex - 1
            else -> currentIndex
        }
    }
}

/**
 * Full-screen Apple Music × YouTube Music hybrid Now Playing overlay (Phase 6.5):
 * - Dynamic artwork-extracted gradient background recorded into [surfaceBackdrop].
 * - Shared-element-style spring morph animating a single [TrackArtwork] instance and metadata row
 *   between large Artwork view and compact Lyrics / Queue header (respecting `reduceMotion`).
 * - Synced lyrics via [LyricsRepository] with 60ms speed-aware monotonic sync, O(log N) binary
 *   search highlighting, interlude `♪` markers, smooth vertical fade mask, tap-to-seek, and
 *   manual-scroll pause with jump-to-current pill (timing offset moved into TrackContextMenu).
 * - Transparent dark-surface reorderable queue with 4 capsule pill toggles (Shuffle / Repeat /
 *   Autoplay ∞ / Crossfade) and centered Apple Music-style empty state.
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
    onToggleAutoplay: () -> Unit,
    onToggleCrossfade: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onGoToArtist: (String) -> Unit,
    onShowOutputSwitcher: () -> Unit,
    onOpenEqualizerSheet: () -> Unit,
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

    val sheetDismissPointer = Modifier.pointerInput(density, scope) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (currentSliderDragging) return@awaitEachGesture

            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            var totalDx = 0f
            var totalDy = 0f
            var axis = 0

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

    // Track last secondary mode so Artwork <- Lyrics/Queue keeps outgoing panel visible during fade-out
    var lastSecondaryMode by remember {
        mutableStateOf(
            if (stageMode == NowPlayingStageMode.QUEUE) NowPlayingStageMode.QUEUE else NowPlayingStageMode.LYRICS,
        )
    }
    LaunchedEffect(stageMode) {
        if (stageMode != NowPlayingStageMode.ARTWORK) {
            lastSecondaryMode = stageMode
        }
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
                                    NowPlayingTwoColumnStage(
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
                                        onToggleShuffle = onToggleShuffle,
                                        onCycleRepeat = onCycleRepeat,
                                        onToggleAutoplay = onToggleAutoplay,
                                        onToggleCrossfade = onToggleCrossfade,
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
                                // Portrait mode: single continuous Artwork + Metadata morph above fixed controls
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    NowPlayingMorphStage(
                                        stageMode = stageMode,
                                        lastSecondaryMode = lastSecondaryMode,
                                        track = track,
                                        isFavorite = isFavorite,
                                        playbackState = playbackState,
                                        livePositionMs = liveLyricsPositionMs,
                                        lyrics = lyricsData,
                                        lyricsLoading = lyricsLoading,
                                        lyricOffsetSec = lyricOffsetSec,
                                        reduceMotion = reduceMotion,
                                        onTapCompactArtwork = { onStageModeChange(NowPlayingStageMode.ARTWORK) },
                                        onToggleFavorite = { onToggleFavorite(track) },
                                        onOpenTrackMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                                        onGoToArtist = {
                                            onDismiss()
                                            onGoToArtist(track.artist)
                                        },
                                        onSeekTo = handleSeekTo,
                                        onRetryLyrics = { lyricsRetryNonce++ },
                                        onToggleShuffle = onToggleShuffle,
                                        onCycleRepeat = onCycleRepeat,
                                        onToggleAutoplay = onToggleAutoplay,
                                        onToggleCrossfade = onToggleCrossfade,
                                        onPlayQueueItem = onPlayQueueItem,
                                        onMoveQueueItem = onMoveQueueItem,
                                        onRemoveQueueItem = onRemoveQueueItem,
                                        onClearUpcoming = onClearUpcoming,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .widthIn(max = 480.dp),
                                    )

                                    NowPlayingControlsColumn(
                                        track = track,
                                        playbackState = playbackState,
                                        audioEffectState = audioEffectState,
                                        outputDevice = outputDevice,
                                        isFavorite = isFavorite,
                                        stageMode = stageMode,
                                        showMetadataRow = false,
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

/**
 * Shared-element-style portrait stage housing:
 * 1. Lyrics / Queue panel fading & sliding in beneath the compact header
 * 2. Single persistent [TrackArtwork] morphing smoothly between large centered square and 48dp top-left
 * 3. Single persistent Title / Artist / ☆ / ... row morphing smoothly beside the compact artwork
 */
@Composable
private fun NowPlayingMorphStage(
    stageMode: NowPlayingStageMode,
    lastSecondaryMode: NowPlayingStageMode,
    track: Track,
    isFavorite: Boolean,
    playbackState: PlaybackUiState,
    livePositionMs: Long,
    lyrics: Lyrics?,
    lyricsLoading: Boolean,
    lyricOffsetSec: Double,
    reduceMotion: Boolean,
    onTapCompactArtwork: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenTrackMenu: (Rect) -> Unit,
    onGoToArtist: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onToggleCrossfade: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var moreAnchor by remember { mutableStateOf<Rect?>(null) }

    val compactProgress by animateFloatAsState(
        targetValue = if (stageMode == NowPlayingStageMode.ARTWORK) 0f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 320f),
        label = "NpCompactMorph",
    )
    val artPlayScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying || reduceMotion) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 280f),
        label = "ArtworkPlayScale",
    )
    val effectiveArtScale = artPlayScale + (1f - artPlayScale) * compactProgress.coerceIn(0f, 1f)

    BoxWithConstraints(modifier = modifier) {
        val geom = NowPlayingMorphGeometry.compute(
            stageWidthDp = maxWidth.value,
            stageHeightDp = maxHeight.value,
            compactProgress = compactProgress,
        )

        // Layer 1: Secondary panel (Lyrics or Queue) fading & sliding in beneath compact header
        if (compactProgress > 0.02f || stageMode != NowPlayingStageMode.ARTWORK) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = geom.panelTopDp.dp, bottom = 6.dp)
                    .graphicsLayer {
                        alpha = geom.panelAlpha
                        translationY = geom.panelTranslationYDp.dp.toPx()
                    },
            ) {
                Crossfade(
                    targetState = lastSecondaryMode,
                    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 180),
                    label = "NpSecondaryCrossfade",
                ) { panelMode ->
                    if (panelMode == NowPlayingStageMode.QUEUE) {
                        NowPlayingQueueStage(
                            playbackState = playbackState,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleAutoplay = onToggleAutoplay,
                            onToggleCrossfade = onToggleCrossfade,
                            onPlayQueueItem = onPlayQueueItem,
                            onMoveQueueItem = onMoveQueueItem,
                            onRemoveQueueItem = onRemoveQueueItem,
                            onClearUpcoming = onClearUpcoming,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        NowPlayingLyricsStage(
                            trackId = track.id,
                            lyrics = lyrics,
                            isLoading = lyricsLoading,
                            livePositionMs = livePositionMs,
                            lyricOffsetSec = lyricOffsetSec,
                            reduceMotion = reduceMotion,
                            onSeekTo = onSeekTo,
                            onRetry = onRetryLyrics,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // Layer 2: Single shared TrackArtwork (zero bitmap reload or flicker)
        val artShape = RoundedCornerShape(geom.artCornerDp.dp)
        Box(
            modifier = Modifier
                .offset(x = geom.artXDp.dp, y = geom.artYDp.dp)
                .size(geom.artSizeDp.dp)
                .graphicsLayer {
                    scaleX = effectiveArtScale
                    scaleY = effectiveArtScale
                }
                .shadow(geom.artShadowDp.dp, artShape)
                .clip(artShape)
                .then(
                    if (compactProgress > 0.7f) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = "ジャケット表示へ戻る",
                            onClick = onTapCompactArtwork,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            TrackArtwork(
                track = track,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = geom.artCornerDp.dp,
                iconSize = (geom.artSizeDp * 0.25f).coerceIn(18f, 84f).dp,
                sizeTier = ArtworkSizeTier.FULL,
            )
        }

        // Layer 3: Single shared Title / Artist / ☆ / ... metadata row
        Row(
            modifier = Modifier
                .offset(y = geom.metaYDp.dp)
                .fillMaxWidth()
                .height(NowPlayingMorphGeometry.META_ROW_HEIGHT_DP.dp)
                .padding(start = geom.metaStartXDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = geom.titleFontSp.sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist.ifBlank { "LiquidMusic" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = geom.artistFontSp.sp,
                    ),
                    color = Color.White.copy(alpha = 0.64f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onGoToArtist),
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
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
                    .size(42.dp)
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
}

@Composable
private fun NowPlayingTwoColumnStage(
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
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onToggleCrossfade: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying || reduceMotion) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 280f),
        label = "ArtworkScaleWide",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Crossfade(
            targetState = mode,
            animationSpec = if (reduceMotion) snap() else tween(durationMillis = 200),
            label = "WideStageCrossfade",
        ) { target ->
            when (target) {
                NowPlayingStageMode.ARTWORK -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .widthIn(max = 368.dp)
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
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                NowPlayingStageMode.QUEUE -> {
                    NowPlayingQueueStage(
                        playbackState = playbackState,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleAutoplay = onToggleAutoplay,
                        onToggleCrossfade = onToggleCrossfade,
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
    modifier: Modifier = Modifier,
) {
    // Timing offset controls live inside TrackContextMenu ("...") -> LyricOffsetOverlay
    // so the lyrics list enjoys the full viewport height.
    Box(modifier = modifier) {
        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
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
                    modifier = Modifier.fillMaxSize(),
                )
            }

            lyrics != null && lyrics.plain.isNotBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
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
                    modifier = Modifier.fillMaxSize(),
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
            contentPadding = PaddingValues(top = 24.dp, bottom = 72.dp),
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
    onToggleAutoplay: () -> Unit,
    onToggleCrossfade: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentIdx = playbackState.currentIndex
    val upcomingStartIdx = if (currentIdx >= 0) currentIdx + 1 else 0
    val upcomingTracks = remember(playbackState.queue, upcomingStartIdx) {
        if (upcomingStartIdx < playbackState.queue.size) {
            playbackState.queue.subList(upcomingStartIdx, playbackState.queue.size).toList()
        } else {
            emptyList()
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Apple Music-style 4 horizontal rounded capsule toggles (Shuffle / Repeat / Autoplay ∞ / Crossfade)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QueueModePillButton(
                icon = LiquidMusicIcons.Shuffle,
                contentDescription = "シャッフル",
                active = playbackState.shuffleEnabled,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f),
            )
            QueueModePillButton(
                icon = if (playbackState.repeatMode == RepeatMode.ONE) {
                    LiquidMusicIcons.Repeat1
                } else {
                    LiquidMusicIcons.Repeat
                },
                contentDescription = when (playbackState.repeatMode) {
                    RepeatMode.OFF -> "リピート オフ"
                    RepeatMode.ALL -> "全曲リピート"
                    RepeatMode.ONE -> "1曲リピート"
                },
                active = playbackState.repeatMode != RepeatMode.OFF,
                onClick = onCycleRepeat,
                modifier = Modifier.weight(1f),
            )
            QueueModePillButton(
                icon = LiquidMusicIcons.Infinity,
                contentDescription = "自動再生",
                active = playbackState.autoplayEnabled,
                onClick = onToggleAutoplay,
                modifier = Modifier.weight(1f),
            )
            QueueModePillButton(
                icon = LiquidMusicIcons.Xfade,
                contentDescription = "クロスフェード",
                active = playbackState.crossfadeEnabled,
                onClick = onToggleCrossfade,
                modifier = Modifier.weight(1f),
            )
        }

        if (upcomingTracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "このキューにはミュージックがありません。",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "次に再生 (${upcomingTracks.size})",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                    color = Color.White.copy(alpha = 0.92f),
                )
                Text(
                    text = "消去",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClearUpcoming)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            NowPlayingReorderableQueueList(
                items = upcomingTracks,
                onMove = { fromRel, toRel ->
                    onMoveQueueItem(upcomingStartIdx + fromRel, upcomingStartIdx + toRel)
                },
                onPlayItem = { relIdx ->
                    onPlayQueueItem(upcomingStartIdx + relIdx)
                },
                onRemoveItem = { relIdx ->
                    onRemoveQueueItem(upcomingStartIdx + relIdx)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun QueueModePillButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val bgColor by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(durationMillis = 150),
        label = "QueuePillBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) Color(0xFF1A1B1E) else Color.White.copy(alpha = 0.85f),
        animationSpec = tween(durationMillis = 150),
        label = "QueuePillTint",
    )

    Box(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(role = Role.Button, onClickLabel = contentDescription) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        LiquidIcon(
            symbol = GlassSymbol.Vector(icon),
            contentDescription = contentDescription,
            size = 19.dp,
            tint = iconTint,
        )
    }
}

/**
 * Transparent dark-gradient reorderable queue list replacing `GlasmioReorderableGroup`
 * (whose `GlasmioGroupedList` paints an opaque white card when `LocalGroupedListBackgroundAlpha`
 * is `1.0f`). Rows sit directly on the NowPlaying gradient with subtle translucent hairlines and
 * matching top/bottom fade masks.
 */
@Composable
private fun NowPlayingReorderableQueueList(
    items: List<Track>,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onPlayItem: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowHeightPx = with(density) { QUEUE_ROW_HEIGHT_DP.dp.toPx() }
    val scrollState = rememberScrollState()

    var previewItems by remember(items) { mutableStateOf(items) }
    var draggingStartIndex by remember { mutableStateOf<Int?>(null) }
    var draggingCurrentIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .verticalFadeMask()
            .verticalScroll(scrollState, enabled = draggingCurrentIndex == null),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 36.dp),
        ) {
            previewItems.forEachIndexed { index, track ->
                val isDragging = draggingCurrentIndex == index
                key("${track.id}_$index") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 2f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            },
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(QUEUE_ROW_HEIGHT_DP.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isDragging) Color.White.copy(alpha = 0.16f)
                                        else Color.Transparent,
                                    )
                                    .clickable(enabled = draggingCurrentIndex == null, role = Role.Button) {
                                        onPlayItem(index)
                                    }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TrackArtwork(
                                    track = track,
                                    modifier = Modifier.size(44.dp),
                                    cornerRadius = 8.dp,
                                    iconSize = 18.dp,
                                    sizeTier = ArtworkSizeTier.THUMBNAIL,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.artist.ifBlank { "LiquidMusic" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                        color = Color.White.copy(alpha = 0.64f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button, onClickLabel = "キューから削除") {
                                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            onRemoveItem(index)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LiquidIcon(
                                        symbol = GlassSymbol.Vector(Heroicons.Outline.XMark),
                                        contentDescription = "キューから削除",
                                        size = 14.dp,
                                        tint = Color.White.copy(alpha = 0.56f),
                                    )
                                }
                                val a11yActions = buildList {
                                    if (index > 0) {
                                        add(
                                            CustomAccessibilityAction("上へ移動") {
                                                onMove(index, index - 1)
                                                true
                                            },
                                        )
                                    }
                                    if (index < previewItems.lastIndex) {
                                        add(
                                            CustomAccessibilityAction("下へ移動") {
                                                onMove(index, index + 1)
                                                true
                                            },
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = QUEUE_ROW_HEIGHT_DP.dp)
                                        .semantics {
                                            contentDescription = "順番を変更"
                                            role = Role.Button
                                            customActions = a11yActions
                                        }
                                        .pointerInput(items, rowHeightPx) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    previewItems = items
                                                    draggingStartIndex = index
                                                    draggingCurrentIndex = index
                                                    dragOffsetY = 0f
                                                    haptics.performHapticFeedback(
                                                        HapticFeedbackType.GestureThresholdActivate,
                                                    )
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    val cur = draggingCurrentIndex ?: return@detectVerticalDragGestures
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val target = QueueDragReorderMath.computeTargetIndex(
                                                        currentIndex = cur,
                                                        dragOffsetPx = dragOffsetY,
                                                        rowHeightPx = rowHeightPx,
                                                        itemCount = previewItems.size,
                                                    )
                                                    if (target != cur) {
                                                        val mutable = previewItems.toMutableList()
                                                        val moved = mutable.removeAt(cur)
                                                        mutable.add(target, moved)
                                                        previewItems = mutable
                                                        dragOffsetY += (cur - target) * rowHeightPx
                                                        draggingCurrentIndex = target
                                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    }
                                                },
                                                onDragEnd = {
                                                    val from = draggingStartIndex
                                                    val to = draggingCurrentIndex
                                                    draggingStartIndex = null
                                                    draggingCurrentIndex = null
                                                    dragOffsetY = 0f
                                                    haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                                    if (from != null && to != null && from != to) {
                                                        onMove(from, to)
                                                    } else {
                                                        previewItems = items
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggingStartIndex = null
                                                    draggingCurrentIndex = null
                                                    dragOffsetY = 0f
                                                    previewItems = items
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LiquidIcon(
                                        symbol = GlassSymbol.Vector(Heroicons.Outline.Bars3),
                                        contentDescription = "順番を変更",
                                        size = 20.dp,
                                        tint = Color.White.copy(alpha = if (isDragging) 0.90f else 0.48f),
                                    )
                                }
                            }
                            if (index < previewItems.lastIndex && !isDragging) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 60.dp, end = 8.dp)
                                        .height(0.5.dp)
                                        .background(Color.White.copy(alpha = 0.12f)),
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
        modifier = modifier.padding(top = 4.dp, bottom = 4.dp),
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
                        .clickable(role = Role.Button, onClickLabel = "イコライザー設定を開く") {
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
                        text = if (audioEffectState.equalizerEnabled) "EQ オン" else "EQ",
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
                .padding(vertical = 8.dp),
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
