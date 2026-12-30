package com.amiami.liquidmusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.ui.theme.resolveSegmentPillStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import kotlin.math.roundToInt

/**
 * Clean Liquid-Glass-styled segmented control replacing Glasmio's `LiquidSegments`
 * (`GlasmioSegmentedControl` / `NativeControlLens(SegmentedIndicator)`), whose multi-plane
 * `BlendMode.PLUS` shader renders pitch-black on API 37 (Android 17) in both Light & Dark modes.
 *
 * Zero `NativeControlLens` and zero `LayerBackdrop` sampling (strictly DAG-safe everywhere).
 * Supports both tap and horizontal drag scrubbing with spring-animated pill motion, subtle
 * press magnification, and top-lit specular border highlights.
 */
@Composable
fun <T> LiquidMusicSegments(
    items: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 36.dp,
) {
    if (items.isEmpty()) return
    val colors = LocalGlassColors.current
    val style = remember(colors.isDark) { resolveSegmentPillStyle(colors.isDark) }
    val haptics = LocalHapticFeedback.current

    val currentItems by rememberUpdatedState(items)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelected by rememberUpdatedState(onSelected)

    val selectedIndex = items.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(selectedIndex.toFloat()) }

    val animatedIndex by animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else selectedIndex.toFloat(),
        animationSpec = if (isDragging) spring(dampingRatio = 1f, stiffness = 1800f)
        else spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "SegmentPillSlide",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
        label = "SegmentPillScale",
    )
    val glowBoost by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 0.10f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "SegmentPillGlow",
    )

    val pillBrush = remember(style) {
        Brush.verticalGradient(listOf(style.pillTopColor, style.pillBottomColor))
    }
    val rimBrush = remember(style) {
        Brush.verticalGradient(listOf(style.rimTopColor, style.rimBottomColor))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(style.trackColor)
            .padding(3.dp)
            .pointerInput(enabled, items.size) {
                if (!enabled) return@pointerInput
                val count = currentItems.size
                if (count <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slotW = size.width.toFloat() / count.toFloat()
                    if (slotW <= 0f) return@awaitEachGesture

                    val initialIdx = (down.position.x / slotW).toInt().coerceIn(0, count - 1)
                    isPressed = true
                    var startedDrag = false
                    var lastIdx = initialIdx
                    var startX = down.position.x
                    val touchSlop = viewConfiguration.touchSlop

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val finalItem = currentItems.getOrNull(lastIdx)?.first
                            if (finalItem != null && finalItem != currentSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                currentOnSelected(finalItem)
                            } else if (!startedDrag) {
                                val tapIdx = (change.position.x / slotW).toInt().coerceIn(0, count - 1)
                                val tapItem = currentItems.getOrNull(tapIdx)?.first
                                if (tapItem != null && tapItem != currentSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    currentOnSelected(tapItem)
                                }
                            }
                            change.consume()
                            break
                        }

                        val dx = change.position.x - startX
                        if (!startedDrag && kotlin.math.abs(dx) > touchSlop) {
                            startedDrag = true
                            isDragging = true
                        }
                        if (startedDrag) {
                            change.consume()
                            val clampedFrac = (change.position.x / slotW - 0.5f)
                                .coerceIn(0f, (count - 1).toFloat())
                            dragIndexFloat = clampedFrac
                            val hoverIdx = clampedFrac.roundToInt().coerceIn(0, count - 1)
                            if (hoverIdx != lastIdx) {
                                lastIdx = hoverIdx
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                val hovered = currentItems.getOrNull(hoverIdx)?.first
                                if (hovered != null && hovered != currentSelected) {
                                    currentOnSelected(hovered)
                                }
                            }
                        }
                    }
                    isDragging = false
                    isPressed = false
                }
            },
    ) {
        val segmentWidth = maxWidth / items.size
        val segmentHeight = maxHeight

        // Sliding frosted pill (no NativeControlLens!)
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .height(segmentHeight)
                .offset {
                    IntOffset(
                        x = (animatedIndex * segmentWidth.toPx()).roundToInt(),
                        y = 0,
                    )
                }
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = if (colors.isDark) 4.dp else 2.5.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = style.shadowAlpha),
                    spotColor = Color.Black.copy(alpha = style.shadowAlpha),
                )
                .clip(CircleShape)
                .background(pillBrush)
                .then(
                    if (glowBoost > 0.001f) {
                        Modifier.background(Color.White.copy(alpha = glowBoost))
                    } else {
                        Modifier
                    },
                )
                .border(0.6.dp, rimBrush, CircleShape),
        )

        // Foreground labels
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { idx, (_, label) ->
                val isSelected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) style.selectedTextColor else style.unselectedTextColor,
                    animationSpec = tween(durationMillis = 150),
                    label = "SegmentLabelColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.RadioButton
                            semanticsSelected = isSelected
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}
