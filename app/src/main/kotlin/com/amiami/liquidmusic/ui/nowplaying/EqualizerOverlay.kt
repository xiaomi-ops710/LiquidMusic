package com.amiami.liquidmusic.ui.nowplaying

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.playback.audiofx.AudioEffectController
import com.amiami.liquidmusic.playback.audiofx.AudioEffectState
import com.amiami.liquidmusic.playback.audiofx.EqualizerBandInfo
import com.amiami.liquidmusic.playback.audiofx.EqualizerPresetCalculator
import com.amiami.liquidmusic.ui.icons.Heroicons
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSwitch
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioScrollableTabRow
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSliderStyle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure responsive layout rule preventing EQ header / bypass switch mid-word wrapping
 * on narrow screens (e.g. 360dp) or enlarged font scales (MIGRATION_PLAN UI Fix #4).
 */
internal object EqualizerLayoutPolicy {
    const val STACKED_WIDTH_THRESHOLD_DP = 300f

    fun shouldUseStackedHeader(availableWidthDp: Float, fontScale: Float): Boolean =
        availableWidthDp < STACKED_WIDTH_THRESHOLD_DP * fontScale.coerceAtLeast(1f)
}

private val PRESET_LABELS: List<Pair<EqualizerPreset, String>> = listOf(
    EqualizerPreset.FLAT to "Flat",
    EqualizerPreset.ROCK to "Rock",
    EqualizerPreset.POP to "Pop",
    EqualizerPreset.JAZZ to "Jazz",
    EqualizerPreset.CLASSICAL to "Classical",
    EqualizerPreset.BASS_BOOST to "Bass Boost",
    EqualizerPreset.CUSTOM to "Custom",
)

private val PREVIEW_BANDS: List<EqualizerBandInfo> =
    EqualizerPresetCalculator.DEFAULT_BAND_FREQUENCIES_HZ.mapIndexed { idx, hz ->
        EqualizerBandInfo(
            index = idx,
            centerFreqHz = hz,
            label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
            levelMb = 0,
        )
    }

/**
 * In-window Liquid Glass Equalizer, BassBoost, and LoudnessEnhancer overlay.
 *
 * Keeps vertical multi-band sliders and the frequency response curve in lightweight plain Compose
 * so dragging responds instantaneously at 120Hz while Liquid Glass stays on the outer sheet surface.
 */
@Composable
fun EqualizerOverlay(
    visible: Boolean,
    backdrop: Backdrop,
    audioEffectStateFlow: StateFlow<AudioEffectState>,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onSetBandLevel: (bandIndex: Int, levelMb: Int) -> Unit,
    onResetEqualizer: () -> Unit,
    onSetBassBoostEnabled: (Boolean) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    onSetLoudnessEnabled: (Boolean) -> Unit,
    onSetLoudnessGain: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var mounted by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            mounted = true
            dragOffsetY.snapTo(0f)
            if (reduceMotion) progress.snapTo(1f)
            else progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
        } else if (mounted) {
            if (reduceMotion) progress.snapTo(0f)
            else progress.animateTo(0f, spring(dampingRatio = 0.94f, stiffness = 480f))
            dragOffsetY.snapTo(0f)
            mounted = false
        }
    }

    if (!mounted) return

    BackHandler(enabled = visible) { onDismiss() }

    val state by audioEffectStateFlow.collectAsState()
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    val dismissThresholdPx = with(density) { 88.dp.toPx() }
    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val shownBands = state.bands.ifEmpty { PREVIEW_BANDS }
    val hardwareReady = state.equalizerSupported && state.bands.isNotEmpty()
    val isEqActive = state.equalizerEnabled

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(32f),
    ) {
        // Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = if (colors.isDark) 0.58f else 0.34f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        GlasmioBackdropProvider(backdrop) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val hiddenOffset = size.height.coerceAtLeast(1f)
                        translationY = (1f - progress.value) * hiddenOffset + dragOffsetY.value
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .pointerInput(dismissThresholdPx) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                if (next > 0f || dragAmount > 0f) {
                                    change.consume()
                                    scope.launch { dragOffsetY.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                if (dragOffsetY.value >= dismissThresholdPx) onDismiss()
                                else scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 440f)) }
                            },
                            onDragCancel = {
                                scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 440f)) }
                            },
                        )
                    },
            ) {
                LiquidPane(
                    recipe = GlassRecipe.RegularLarge,
                    shape = sheetShape,
                    alignment = Alignment.TopStart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Grabber
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(width = 38.dp, height = 4.5.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContent.copy(alpha = 0.45f)),
                            )
                        }

                        // Responsive EQ header (UI Fix #4: zero awkward mid-word wrapping at 360dp / 1.3x)
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stacked = EqualizerLayoutPolicy.shouldUseStackedHeader(
                                availableWidthDp = maxWidth.value,
                                fontScale = density.fontScale,
                            )
                            if (stacked) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "イコライザー",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.content,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        EqCloseButton(onClick = onDismiss)
                                    }
                                    GlasmioGroupedList {
                                        GlasmioListRow(
                                            title = "イコライザー有効",
                                            showTopSeparator = false,
                                            showDisclosure = false,
                                            trailing = {
                                                LiquidSwitch(
                                                    checked = isEqActive,
                                                    onCheckedChange = onSetEqualizerEnabled,
                                                )
                                            },
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "イコライザー",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.content,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "バイパス",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                        color = colors.secondaryContent,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    LiquidSwitch(
                                        checked = !isEqActive,
                                        onCheckedChange = { bypassed -> onSetEqualizerEnabled(!bypassed) },
                                    )
                                    EqCloseButton(onClick = onDismiss)
                                }
                            }
                        }

                        if (!hardwareReady) {
                            Text(
                                text = "再生中にハードウェア EQ へ反映されます",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryContent,
                            )
                        }

                        // Presets row + Reset
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlasmioScrollableTabRow(
                                items = PRESET_LABELS,
                                selected = state.preset,
                                onSelected = onSelectPreset,
                                contentPadding = PaddingValues(horizontal = 0.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "リセット",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onResetEqualizer()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }

                        // Frequency response curve
                        EqResponseCurve(
                            bands = shownBands,
                            minMb = state.minBandLevelMb,
                            maxMb = state.maxBandLevelMb,
                            active = isEqActive,
                            accent = accent,
                            guideColor = colors.separator,
                            labelColor = colors.secondaryContent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.content.copy(alpha = if (colors.isDark) 0.08f else 0.05f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )

                        // Vertical multi-band sliders (plain Compose for crisp 120Hz dragging)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            shownBands.forEach { band ->
                                VerticalEqBandSlider(
                                    band = band,
                                    minMb = state.minBandLevelMb,
                                    maxMb = state.maxBandLevelMb,
                                    enabled = hardwareReady,
                                    active = isEqActive,
                                    accent = accent,
                                    trackColor = colors.content.copy(alpha = if (colors.isDark) 0.18f else 0.14f),
                                    textColor = colors.content,
                                    secondaryTextColor = colors.secondaryContent,
                                    onLevelChange = { nextMb -> onSetBandLevel(band.index, nextMb) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // BassBoost & LoudnessEnhancer
                        GlasmioGroupedList {
                            GlasmioListRow(
                                title = "Bass Boost",
                                detail = if (state.bassBoostEnabled) "${(state.bassBoostStrength / 10)}%" else "OFF",
                                showTopSeparator = false,
                                showDisclosure = false,
                                trailing = {
                                    LiquidSwitch(
                                        checked = state.bassBoostEnabled,
                                        onCheckedChange = onSetBassBoostEnabled,
                                    )
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                var bassDrag by remember(state.bassBoostStrength) {
                                    mutableFloatStateOf(state.bassBoostStrength.toFloat() / AudioEffectController.MAX_BASS_STRENGTH)
                                }
                                GlasmioSlider(
                                    value = bassDrag,
                                    onValueChange = { next ->
                                        bassDrag = next
                                        onSetBassBoostStrength((next * AudioEffectController.MAX_BASS_STRENGTH).roundToInt())
                                    },
                                    enabled = state.bassBoostSupported || state.bassBoostEnabled,
                                    sliderStyle = GlasmioSliderStyle.Thumbless,
                                    minimumTrackTintColor = if (state.bassBoostEnabled) accent else colors.secondaryContent,
                                    maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            GlasmioListRow(
                                title = "Loudness Enhancer",
                                detail = if (state.loudnessEnabled) {
                                    String.format("+%.1f dB", state.loudnessTargetGainMb / 100.0)
                                } else {
                                    "OFF"
                                },
                                showTopSeparator = true,
                                showDisclosure = false,
                                trailing = {
                                    LiquidSwitch(
                                        checked = state.loudnessEnabled,
                                        onCheckedChange = onSetLoudnessEnabled,
                                    )
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                var loudDrag by remember(state.loudnessTargetGainMb) {
                                    mutableFloatStateOf(state.loudnessTargetGainMb.toFloat() / AudioEffectController.MAX_LOUDNESS_GAIN_MB)
                                }
                                GlasmioSlider(
                                    value = loudDrag,
                                    onValueChange = { next ->
                                        loudDrag = next
                                        onSetLoudnessGain((next * AudioEffectController.MAX_LOUDNESS_GAIN_MB).roundToInt())
                                    },
                                    enabled = state.loudnessSupported || state.loudnessEnabled,
                                    sliderStyle = GlasmioSliderStyle.Thumbless,
                                    minimumTrackTintColor = if (state.loudnessEnabled) accent else colors.secondaryContent,
                                    maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EqCloseButton(onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(colors.secondaryContent.copy(alpha = 0.16f))
            .clickable(role = Role.Button, onClickLabel = "閉じる") {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        LiquidIcon(
            symbol = GlassSymbol.Vector(Heroicons.Outline.XMark),
            contentDescription = "閉じる",
            size = 15.dp,
            tint = colors.content,
        )
    }
}

@Composable
private fun EqResponseCurve(
    bands: List<EqualizerBandInfo>,
    minMb: Int,
    maxMb: Int,
    active: Boolean,
    accent: Color,
    guideColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    val span = (maxMb - minMb).coerceAtLeast(1).toFloat()
    val strokeColor = if (active) accent else labelColor.copy(alpha = 0.45f)
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        drawLine(
            color = guideColor.copy(alpha = 0.6f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = guideColor.copy(alpha = 0.25f),
            start = Offset(0f, 4.dp.toPx()),
            end = Offset(size.width, 4.dp.toPx()),
            strokeWidth = 0.75.dp.toPx(),
        )
        drawLine(
            color = guideColor.copy(alpha = 0.25f),
            start = Offset(0f, size.height - 4.dp.toPx()),
            end = Offset(size.width, size.height - 4.dp.toPx()),
            strokeWidth = 0.75.dp.toPx(),
        )
        if (bands.size < 2) return@Canvas

        val pts = bands.mapIndexed { idx, band ->
            val x = size.width * (idx.toFloat() / bands.lastIndex.toFloat())
            val norm = if (active) ((band.levelMb - minMb) / span).coerceIn(0f, 1f) else 0.5f
            val y = size.height * (1f - norm)
            Offset(x, y)
        }
        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(pts.last().x, midY)
            lineTo(pts.first().x, midY)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                0f to strokeColor.copy(alpha = 0.28f),
                1f to strokeColor.copy(alpha = 0.02f),
            ),
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        pts.forEach { p ->
            drawCircle(color = strokeColor, radius = 3.5.dp.toPx(), center = p)
        }
    }
}

@Composable
private fun VerticalEqBandSlider(
    band: EqualizerBandInfo,
    minMb: Int,
    maxMb: Int,
    enabled: Boolean,
    active: Boolean,
    accent: Color,
    trackColor: Color,
    textColor: Color,
    secondaryTextColor: Color,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val span = (maxMb - minMb).coerceAtLeast(1).toFloat()
    val norm = ((band.levelMb - minMb) / span).coerceIn(0f, 1f)
    val dbLabel = String.format("%+.1f", band.levelMb / 100.0)
    val fillTint = if (active && enabled) accent else secondaryTextColor.copy(alpha = 0.55f)

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = dbLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (active) textColor.copy(alpha = 0.85f) else secondaryTextColor,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .width(42.dp)
                .pointerInput(enabled, minMb, maxMb, band.index) {
                    if (!enabled) return@pointerInput
                    var prevMb = band.levelMb
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        fun updateFromY(y: Float) {
                            val fraction = (1f - (y / h)).coerceIn(0f, 1f)
                            val raw = minMb + (fraction * span).roundToInt()
                            val stepped = ((raw / 50.0).roundToInt() * 50).coerceIn(minMb, maxMb)
                            if (stepped == 0 && prevMb != 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            } else if (abs(stepped - prevMb) >= 150) {
                                prevMb = stepped
                            }
                            if (stepped != prevMb) {
                                prevMb = stepped
                                onLevelChange(stepped)
                            }
                        }
                        down.consume()
                        updateFromY(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            updateFromY(change.position.y)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val trackW = 6.dp.toPx()
                val midY = size.height / 2f
                val knobY = size.height * (1f - norm)
                // Background track
                drawLine(
                    color = trackColor,
                    start = Offset(cx, 6.dp.toPx()),
                    end = Offset(cx, size.height - 6.dp.toPx()),
                    strokeWidth = trackW,
                    cap = StrokeCap.Round,
                )
                // Center 0 dB fill
                drawLine(
                    color = fillTint,
                    start = Offset(cx, midY),
                    end = Offset(cx, knobY.coerceIn(6.dp.toPx(), size.height - 6.dp.toPx())),
                    strokeWidth = trackW,
                    cap = StrokeCap.Round,
                )
                // Knob
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(cx, knobY.coerceIn(9.dp.toPx(), size.height - 9.dp.toPx())),
                )
                drawCircle(
                    color = fillTint,
                    radius = 4.dp.toPx(),
                    center = Offset(cx, knobY.coerceIn(9.dp.toPx(), size.height - 9.dp.toPx())),
                )
            }
        }
        Text(
            text = band.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
            color = secondaryTextColor,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}
