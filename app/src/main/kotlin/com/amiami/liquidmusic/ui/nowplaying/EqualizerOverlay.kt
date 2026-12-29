package com.amiami.liquidmusic.ui.nowplaying

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import com.amiami.liquidmusic.domain.model.SpatialReverbPreset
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
import io.github.neoruaa.glasmio.ui.GlasmioSliderTrackConfiguration
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Pure responsive layout rule preventing EQ header / enable switch mid-word wrapping
 * on narrow screens (e.g. 360dp) or enlarged font scales (MIGRATION_PLAN UI Fix #4).
 */
internal object EqualizerLayoutPolicy {
    const val STACKED_WIDTH_THRESHOLD_DP = 300f

    fun shouldUseStackedHeader(availableWidthDp: Float, fontScale: Float): Boolean =
        availableWidthDp < STACKED_WIDTH_THRESHOLD_DP * fontScale.coerceAtLeast(1f)
}

private val PRESET_LABELS: List<Pair<EqualizerPreset, String>> =
    EqualizerPreset.entries.map { it to it.labelJa }

private val REVERB_LABELS: List<Pair<SpatialReverbPreset, String>> =
    SpatialReverbPreset.entries.map { it to it.labelJa }

private val PREVIEW_BANDS: List<EqualizerBandInfo> =
    EqualizerPresetCalculator.TEN_BAND_FREQUENCIES_HZ.mapIndexed { idx, hz ->
        EqualizerBandInfo(
            index = idx,
            centerFreqHz = hz,
            label = EqualizerPresetCalculator.formatFrequencyLabel(hz),
            levelMb = 0,
        )
    }

private val CENTER_ZERO_TRACK_CONFIG = GlasmioSliderTrackConfiguration(
    ticks = listOf(GlasmioSliderTrackConfiguration.Tick(0.5f, "0.0 dB")),
    allowsTickValuesOnly = false,
    neutralValue = 0.5f,
)

/**
 * In-window Liquid Glass Equalizer, Preamp, BassBoost, LoudnessEnhancer, Virtualizer, and
 * Spatial Reverb overlay (Phase 6.5):
 * - 100% natural Japanese labels with clear イコライザー オン/オフ toggle.
 * - Every slider uses LiquidDroid's Liquid Glass `GlasmioSlider` (`GlasmioSliderStyle.Default`).
 * - Pull-down-to-dismiss gesture is attached exclusively to the grabber + header bar so vertical
 *   scrolling through the 10 EQ bands and enhancement controls never conflicts.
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
    onSetPreampGain: (Int) -> Unit,
    onResetEqualizer: () -> Unit,
    onSetBassBoostEnabled: (Boolean) -> Unit,
    onSetBassBoostStrength: (Int) -> Unit,
    onSetLoudnessEnabled: (Boolean) -> Unit,
    onSetLoudnessGain: (Int) -> Unit,
    onSetVirtualizerEnabled: (Boolean) -> Unit,
    onSetVirtualizerStrength: (Int) -> Unit,
    onSetSpatialReverbPreset: (SpatialReverbPreset) -> Unit,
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(32f),
    ) {
        val maxSheetHeight = maxHeight * 0.88f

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
                    .heightIn(max = maxSheetHeight)
                    .graphicsLayer {
                        val hiddenOffset = size.height.coerceAtLeast(1f)
                        translationY = (1f - progress.value) * hiddenOffset + dragOffsetY.value
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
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
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        // Fixed grabber + header area owns pull-down-to-dismiss gesture
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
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
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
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

                            // Responsive EQ header (UI Fix #4: zero mid-word wrapping at 360dp / 1.3x)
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
                                                detail = if (isEqActive) "オン" else "オフ",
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
                                            text = if (isEqActive) "オン" else "オフ",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isEqActive) accent else colors.secondaryContent,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        LiquidSwitch(
                                            checked = isEqActive,
                                            onCheckedChange = onSetEqualizerEnabled,
                                        )
                                        EqCloseButton(onClick = onDismiss)
                                    }
                                }
                            }

                            val engineBadge = when {
                                !hardwareReady -> "再生開始後にハードウェア EQ へ反映されます"
                                state.isExtendedBandEngine -> "10バンド高音質エンジン有効"
                                else -> "5バンド標準 EQ"
                            }
                            Text(
                                text = engineBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.secondaryContent,
                            )
                        }

                        // Scrollable EQ body
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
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
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.content.copy(alpha = if (colors.isDark) 0.08f else 0.05f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )

                            // Preamp / Input gain (DynamicsProcessing)
                            if (state.preampSupported || !hardwareReady) {
                                GlasmioGroupedList {
                                    GlasmioListRow(
                                        title = "プリアンプ（入力ゲイン）",
                                        detail = String.format("%+.1f dB", state.preampMb / 100.0),
                                        showTopSeparator = false,
                                        showDisclosure = false,
                                    )
                                    EqBipolarGlasmioSliderBox(
                                        valueMb = state.preampMb,
                                        valueRange = AudioEffectController.MIN_PREAMP_MB.toFloat()..AudioEffectController.MAX_PREAMP_MB.toFloat(),
                                        enabled = hardwareReady && state.preampSupported,
                                        active = isEqActive,
                                        backdrop = backdrop,
                                        accent = accent,
                                        inactiveTrackColor = colors.content.copy(alpha = 0.16f),
                                        inactiveTintColor = colors.secondaryContent,
                                        onValueChangeMb = onSetPreampGain,
                                    )
                                }
                            }

                            // Horizontal Liquid Glass GlasmioSlider rows per frequency band
                            GlasmioGroupedList {
                                shownBands.forEachIndexed { idx, band ->
                                    EqBandGlasmioSliderRow(
                                        band = band,
                                        minMb = state.minBandLevelMb,
                                        maxMb = state.maxBandLevelMb,
                                        enabled = hardwareReady,
                                        active = isEqActive,
                                        showTopSeparator = idx > 0,
                                        backdrop = backdrop,
                                        accent = accent,
                                        onLevelChange = { nextMb -> onSetBandLevel(band.index, nextMb) },
                                    )
                                }
                            }

                            // BassBoost, LoudnessEnhancer, and Virtualizer
                            GlasmioGroupedList {
                                GlasmioListRow(
                                    title = "低音ブースト",
                                    detail = if (state.bassBoostEnabled) "${state.bassBoostStrength / 10}%" else "オフ",
                                    showTopSeparator = false,
                                    showDisclosure = false,
                                    trailing = {
                                        LiquidSwitch(
                                            checked = state.bassBoostEnabled,
                                            onCheckedChange = onSetBassBoostEnabled,
                                        )
                                    },
                                )
                                EqUnipolarGlasmioSliderBox(
                                    value = state.bassBoostStrength,
                                    maxValue = AudioEffectController.MAX_BASS_STRENGTH,
                                    enabled = state.bassBoostSupported || state.bassBoostEnabled,
                                    active = state.bassBoostEnabled,
                                    backdrop = backdrop,
                                    accent = accent,
                                    inactiveTrackColor = colors.content.copy(alpha = 0.16f),
                                    inactiveTintColor = colors.secondaryContent,
                                    onValueChange = onSetBassBoostStrength,
                                )

                                GlasmioListRow(
                                    title = "音圧ブースト（ラウドネス）",
                                    detail = if (state.loudnessEnabled) {
                                        String.format("+%.1f dB", state.loudnessTargetGainMb / 100.0)
                                    } else {
                                        "オフ"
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
                                EqUnipolarGlasmioSliderBox(
                                    value = state.loudnessTargetGainMb,
                                    maxValue = AudioEffectController.MAX_LOUDNESS_GAIN_MB,
                                    enabled = state.loudnessSupported || state.loudnessEnabled,
                                    active = state.loudnessEnabled,
                                    backdrop = backdrop,
                                    accent = accent,
                                    inactiveTrackColor = colors.content.copy(alpha = 0.16f),
                                    inactiveTintColor = colors.secondaryContent,
                                    onValueChange = onSetLoudnessGain,
                                )

                                val virtUnsupported = hardwareReady && !state.virtualizerSupported
                                GlasmioListRow(
                                    title = "バーチャライザー（立体音響）",
                                    detail = when {
                                        virtUnsupported -> "非対応端末"
                                        state.virtualizerEnabled -> "${state.virtualizerStrength / 10}%"
                                        else -> "オフ"
                                    },
                                    showTopSeparator = true,
                                    showDisclosure = false,
                                    trailing = {
                                        LiquidSwitch(
                                            checked = state.virtualizerEnabled && !virtUnsupported,
                                            enabled = !virtUnsupported,
                                            onCheckedChange = onSetVirtualizerEnabled,
                                        )
                                    },
                                )
                                EqUnipolarGlasmioSliderBox(
                                    value = state.virtualizerStrength,
                                    maxValue = AudioEffectController.MAX_VIRTUALIZER_STRENGTH,
                                    enabled = (state.virtualizerSupported || !hardwareReady) && !virtUnsupported,
                                    active = state.virtualizerEnabled,
                                    backdrop = backdrop,
                                    accent = accent,
                                    inactiveTrackColor = colors.content.copy(alpha = 0.16f),
                                    inactiveTintColor = colors.secondaryContent,
                                    onValueChange = onSetVirtualizerStrength,
                                )
                            }

                            // Spatial Reverb preset selector
                            val reverbUnsupported = hardwareReady && !state.reverbSupported
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "空間リバーブ",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.content,
                                    )
                                    Text(
                                        text = if (reverbUnsupported) "非対応端末" else state.reverbPreset.labelJa,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondaryContent,
                                    )
                                }
                                GlasmioScrollableTabRow(
                                    items = REVERB_LABELS,
                                    selected = state.reverbPreset,
                                    onSelected = { preset ->
                                        if (!reverbUnsupported) {
                                            onSetSpatialReverbPreset(preset)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer { alpha = if (reverbUnsupported) 0.45f else 1f },
                                )
                            }

                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqBandGlasmioSliderRow(
    band: EqualizerBandInfo,
    minMb: Int,
    maxMb: Int,
    enabled: Boolean,
    active: Boolean,
    showTopSeparator: Boolean,
    backdrop: Backdrop,
    accent: Color,
    onLevelChange: (Int) -> Unit,
) {
    val colors = LocalGlassColors.current
    var dragging by remember(band.index) { mutableStateOf(false) }
    var dragPreview by remember(band.index) { mutableFloatStateOf(band.levelMb.toFloat()) }
    LaunchedEffect(band.levelMb, dragging) {
        if (!dragging) {
            dragPreview = band.levelMb.toFloat()
        }
    }
    val displayedMb = if (dragging) {
        ((dragPreview / 50f).roundToInt() * 50).coerceIn(minMb, maxMb)
    } else {
        band.levelMb.coerceIn(minMb, maxMb)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = band.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                ),
                color = colors.secondaryContent,
                maxLines = 1,
                modifier = Modifier.width(50.dp),
            )
            GlasmioSlider(
                value = (if (dragging) dragPreview else band.levelMb.toFloat())
                    .coerceIn(minMb.toFloat(), maxMb.toFloat()),
                onValueChange = { next ->
                    dragPreview = next
                    val stepped = ((next / 50f).roundToInt() * 50).coerceIn(minMb, maxMb)
                    if (stepped != band.levelMb) {
                        onLevelChange(stepped)
                    }
                },
                onDragStateChange = { isDragging ->
                    dragging = isDragging
                    if (isDragging) {
                        dragPreview = band.levelMb.toFloat()
                    }
                },
                valueRange = minMb.toFloat()..maxMb.toFloat(),
                enabled = enabled,
                backdrop = backdrop,
                trackConfiguration = CENTER_ZERO_TRACK_CONFIG,
                sliderStyle = GlasmioSliderStyle.Default,
                minimumTrackTintColor = if (active && enabled) accent else colors.secondaryContent,
                maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = String.format("%+.1f dB", displayedMb / 100.0),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = if (active) colors.content else colors.secondaryContent,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(52.dp),
            )
        }
    }
}

@Composable
private fun EqBipolarGlasmioSliderBox(
    valueMb: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    active: Boolean,
    backdrop: Backdrop,
    accent: Color,
    inactiveTrackColor: Color,
    inactiveTintColor: Color,
    onValueChangeMb: (Int) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(valueMb.toFloat()) }
    LaunchedEffect(valueMb, dragging) {
        if (!dragging) dragValue = valueMb.toFloat()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        GlasmioSlider(
            value = (if (dragging) dragValue else valueMb.toFloat()).coerceIn(valueRange),
            onValueChange = { next ->
                dragValue = next
                val stepped = ((next / 50f).roundToInt() * 50)
                    .coerceIn(valueRange.start.roundToInt(), valueRange.endInclusive.roundToInt())
                if (stepped != valueMb) {
                    onValueChangeMb(stepped)
                }
            },
            onDragStateChange = { isDragging ->
                dragging = isDragging
                if (isDragging) dragValue = valueMb.toFloat()
            },
            valueRange = valueRange,
            enabled = enabled,
            backdrop = backdrop,
            trackConfiguration = CENTER_ZERO_TRACK_CONFIG,
            sliderStyle = GlasmioSliderStyle.Default,
            minimumTrackTintColor = if (active && enabled) accent else inactiveTintColor,
            maximumTrackTintColor = inactiveTrackColor,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EqUnipolarGlasmioSliderBox(
    value: Int,
    maxValue: Int,
    enabled: Boolean,
    active: Boolean,
    backdrop: Backdrop,
    accent: Color,
    inactiveTrackColor: Color,
    inactiveTintColor: Color,
    onValueChange: (Int) -> Unit,
) {
    val safeMax = maxValue.coerceAtLeast(1).toFloat()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(value.toFloat() / safeMax) }
    LaunchedEffect(value, dragging, safeMax) {
        if (!dragging) dragFraction = (value.toFloat() / safeMax).coerceIn(0f, 1f)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        GlasmioSlider(
            value = (if (dragging) dragFraction else value.toFloat() / safeMax).coerceIn(0f, 1f),
            onValueChange = { next ->
                dragFraction = next
                onValueChange((next * safeMax).roundToInt().coerceIn(0, maxValue))
            },
            onDragStateChange = { isDragging ->
                dragging = isDragging
                if (isDragging) dragFraction = (value.toFloat() / safeMax).coerceIn(0f, 1f)
            },
            enabled = enabled,
            backdrop = backdrop,
            sliderStyle = GlasmioSliderStyle.Default,
            minimumTrackTintColor = if (active && enabled) accent else inactiveTintColor,
            maximumTrackTintColor = inactiveTrackColor,
            modifier = Modifier.fillMaxWidth(),
        )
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
