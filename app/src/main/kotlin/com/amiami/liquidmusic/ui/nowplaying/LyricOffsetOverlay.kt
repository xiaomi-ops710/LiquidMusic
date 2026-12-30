package com.amiami.liquidmusic.ui.nowplaying

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.amiami.liquidmusic.ui.components.LyricOffsetFormatter
import com.amiami.liquidmusic.ui.icons.Heroicons
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidIconButton
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalControlLensBackdrop
import io.github.neoruaa.glasmio.glass.LocalControlLensHostBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import com.amiami.liquidmusic.ui.components.rememberOpaqueControlLensBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize

/**
 * Compact in-window Liquid Glass panel for real-time synced lyrics timing adjustment.
 * Uses a light scrim so the user can watch the live synced lyrics behind it while tapping
 * ±0.1s / ±0.5s / reset (persisted per track in Room `lyric_offsets`).
 */
@Composable
fun LyricOffsetOverlay(
    visible: Boolean,
    backdrop: Backdrop,
    offsetSec: Double,
    reduceMotion: Boolean,
    onAdjustOffset: (Double) -> Unit,
    onResetOffset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var mounted by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(if (visible) 1f else 0f) }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            mounted = true
            if (reduceMotion) progress.snapTo(1f)
            else progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
        } else if (mounted) {
            if (reduceMotion) progress.snapTo(0f)
            else progress.animateTo(0f, spring(dampingRatio = 0.94f, stiffness = 480f))
            mounted = false
        }
    }

    if (!mounted) return

    BackHandler(enabled = visible) { onDismiss() }

    val colors = LocalGlassColors.current
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(34f),
    ) {
        // Light scrim keeps live lyrics behind clearly readable during fine-tuning
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.18f))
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
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val hiddenOffset = size.height.coerceAtLeast(1f)
                        translationY = (1f - progress.value) * hiddenOffset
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
                    val sheetLensBackdrop = rememberOpaqueControlLensBackdrop(
                        if (colors.isDark) Color(0xFF242428) else Color(0xFFF2F2F7),
                    )
                    CompositionLocalProvider(
                        LocalGlassBackdrop provides sheetLensBackdrop,
                        LocalControlLensHostBackdrop provides sheetLensBackdrop,
                        LocalControlLensBackdrop provides sheetLensBackdrop,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 4.dp)
                                        .clip(CircleShape)
                                        .background(colors.secondaryContent.copy(alpha = 0.45f)),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "歌詞タイミング補正",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.content,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = LyricOffsetFormatter.formatOffsetLabel(offsetSec),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                    ),
                                    color = colors.content,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.content.copy(alpha = 0.14f))
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                                LiquidIconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        onDismiss()
                                    },
                                    size = 34.dp,
                                ) {
                                    LiquidIcon(
                                        symbol = GlassSymbol.Vector(Heroicons.Outline.XMark),
                                        contentDescription = "閉じる",
                                        size = 15.dp,
                                        tint = colors.content,
                                    )
                                }
                            }

                            Text(
                                text = "歌詞が早い場合は ＋、遅い場合は − で微調整できます（曲ごとに自動保存）",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryContent,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OffsetAdjustPill("-0.5秒", onClick = { onAdjustOffset(-0.5) }, modifier = Modifier.weight(1f))
                                OffsetAdjustPill("-0.1秒", onClick = { onAdjustOffset(-0.1) }, modifier = Modifier.weight(1f))
                                OffsetAdjustPill(
                                    label = "リセット",
                                    emphasized = offsetSec != 0.0,
                                    onClick = onResetOffset,
                                    modifier = Modifier.weight(1.1f),
                                )
                                OffsetAdjustPill("+0.1秒", onClick = { onAdjustOffset(+0.1) }, modifier = Modifier.weight(1f))
                                OffsetAdjustPill("+0.5秒", onClick = { onAdjustOffset(+0.5) }, modifier = Modifier.weight(1f))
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
private fun OffsetAdjustPill(
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    LiquidButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        style = if (emphasized) ButtonStyle.Prominent else ButtonStyle.Regular,
        size = GlasmioButtonSize.Small,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
            ),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
