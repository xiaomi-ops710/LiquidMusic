package com.amiami.liquidmusic.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.TopTab
import com.amiami.liquidmusic.ui.theme.resolveTabPillStyle
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import kotlin.math.abs
import kotlin.math.roundToInt

private fun TopTab.iconVector(): ImageVector = when (this) {
    TopTab.HOME -> Heroicons.Solid.Home
    TopTab.NEW -> Heroicons.Solid.Squares2x2
    TopTab.RADIO -> Heroicons.Solid.Signal
    TopTab.LIBRARY -> LiquidMusicIcons.Ptlib
}

/**
 * Phone floating Liquid Glass bottom dock replacing `GlasmioNavigationBarWithTrailingItem`
 * (whose `NativeControlLens(TabBarIndicator)` renders pitch-black on API 37 HWUI in both Light
 * and Dark modes).
 *
 * - Outer dock capsule & detached Search circle are authentic `LiquidPane` surfaces sampling
 *   the sibling `barBackdrop` (strictly acyclic DAG).
 * - Active tab pill uses a non-blackening frosted gradient + top-lit specular border with
 *   spring slide, horizontal drag scrubbing, and press magnification.
 * - Matches `MiniPlayerLayoutMetrics` compact morph geometry seamlessly via deferred
 *   `.layout` / `.graphicsLayer` reads of [compactProgress].
 */
@Composable
fun LiquidMusicPhoneBottomDock(
    items: List<TopTab>,
    selectedTab: TopTab,
    isHorizontalStyle: Boolean,
    compactProgress: State<Float>,
    dockHeight: Dp,
    onSelectTab: (TopTab) -> Unit,
    onSelectSearch: () -> Unit,
    onExpand: () -> Unit,
    onSearchBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    compactCircleSize: Dp = CompactBottomControlSize,
) {
    val colors = LocalGlassColors.current
    val style = remember(colors.isDark, colors.accent) {
        resolveTabPillStyle(isDark = colors.isDark, accent = colors.accent)
    }
    val haptics = LocalHapticFeedback.current
    val compactInset = ((dockHeight - compactCircleSize) / 2f).coerceAtLeast(0.dp)
    val searchGap = 10.dp
    var lastSearchBounds by remember { mutableStateOf<Rect?>(null) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight),
    ) {
        // Left morphing tab dock pill (authentic LiquidPane glass shell)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .layout { measurable, constraints ->
                    val p = compactProgress.value.coerceIn(0f, 1f)
                    val expandedWidthPx = (constraints.maxWidth - dockHeight.roundToPx() - searchGap.roundToPx())
                        .coerceAtLeast(compactCircleSize.roundToPx())
                    val compactWidthPx = compactCircleSize.roundToPx()
                    val widthPx = (expandedWidthPx + (compactWidthPx - expandedWidthPx) * p).roundToInt()
                    val heightPx = lerp(dockHeight, compactCircleSize, p).roundToPx()
                    val insetXPx = lerp(0.dp, compactInset, p).roundToPx()
                    val offsetYPx = ((constraints.maxHeight - heightPx) / 2f).roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(widthPx, heightPx))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(insetXPx, offsetYPx)
                    }
                },
        ) {
            LiquidPane(
                recipe = GlassRecipe.RegularMedium,
                shape = CircleShape,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Expanded interactive tab strip
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = compactProgress.value.coerceIn(0f, 1f)
                                alpha = (1f - p / 0.45f).coerceIn(0f, 1f)
                            },
                    ) {
                        FrostedSlidingTabStrip(
                            items = items,
                            selectedTab = selectedTab,
                            style = style,
                            isDark = colors.isDark,
                            verticalLayout = !isHorizontalStyle,
                            interactive = compactProgress.value < 0.5f,
                            onSelectTab = onSelectTab,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                        )
                    }

                    // Compact active-tab icon circle (tap expands dock & MiniPlayer)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = compactProgress.value.coerceIn(0f, 1f)
                                alpha = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
                            }
                            .then(
                                if (compactProgress.value >= 0.5f) {
                                    Modifier.clickable(
                                        role = Role.Button,
                                        onClickLabel = "タブバーを展開",
                                    ) {
                                        onExpand()
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(selectedTab.iconVector()),
                            contentDescription = selectedTab.labelJa,
                            size = 22.dp,
                            tint = style.selectedTextColor,
                        )
                    }
                }
            }
        }

        // Right detached circular Search button (authentic interactive LiquidPane)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .layout { measurable, constraints ->
                    val p = compactProgress.value.coerceIn(0f, 1f)
                    val sizePx = lerp(dockHeight, compactCircleSize, p).roundToPx()
                    val insetXPx = lerp(0.dp, compactInset, p).roundToPx()
                    val offsetYPx = ((constraints.maxHeight - sizePx) / 2f).roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(sizePx, sizePx))
                    layout(sizePx + insetXPx, constraints.maxHeight) {
                        placeable.placeRelative(0, offsetYPx)
                    }
                }
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val rect = coords.boundsInWindow()
                        if (rect != lastSearchBounds) {
                            lastSearchBounds = rect
                            onSearchBoundsChanged(rect)
                        }
                    }
                },
        ) {
            LiquidPane(
                recipe = GlassRecipe.RegularSmall,
                shape = CircleShape,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onSelectSearch()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Solid.MagnifyingGlass),
                    contentDescription = "検索",
                    size = 22.dp,
                    tint = colors.content,
                )
            }
        }
    }
}

/**
 * Tablet top tab bar replacing `GlasmioTabBar` (whose `NativeControlLens(TabBarIndicator)` renders
 * pitch-black on API 37 HWUI in both Light and Dark modes).
 */
@Composable
fun LiquidMusicTabletTopTabBar(
    items: List<TopTab>,
    selectedTab: TopTab,
    isSearchSelected: Boolean,
    sidebarToggleLabel: String,
    onSelectTab: (TopTab) -> Unit,
    onSelectSearch: () -> Unit,
    onSidebarToggle: () -> Unit,
    onSearchBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val style = remember(colors.isDark, colors.accent) {
        resolveTabPillStyle(isDark = colors.isDark, accent = colors.accent)
    }
    val haptics = LocalHapticFeedback.current
    var lastSearchBounds by remember { mutableStateOf<Rect?>(null) }

    LiquidPane(
        recipe = GlassRecipe.RegularMedium,
        shape = CircleShape,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Sidebar toggle button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = sidebarToggleLabel) {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onSidebarToggle()
                    },
                contentAlignment = Alignment.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Sidebar),
                    contentDescription = sidebarToggleLabel,
                    size = 19.dp,
                    tint = colors.content,
                )
            }

            // Center frosted sliding tab strip
            FrostedSlidingTabStrip(
                items = items,
                selectedTab = if (isSearchSelected) null else selectedTab,
                style = style,
                isDark = colors.isDark,
                verticalLayout = false,
                interactive = true,
                onSelectTab = onSelectTab,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )

            // Search button
            val searchBg = if (isSearchSelected) {
                Brush.verticalGradient(listOf(style.pillTopColor, style.pillBottomColor))
            } else {
                null
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .then(if (searchBg != null) Modifier.background(searchBg) else Modifier)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            val rect = coords.boundsInWindow()
                            if (rect != lastSearchBounds) {
                                lastSearchBounds = rect
                                onSearchBoundsChanged(rect)
                            }
                        }
                    }
                    .clickable(role = Role.Button, onClickLabel = "検索") {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onSelectSearch()
                    },
                contentAlignment = Alignment.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Solid.MagnifyingGlass),
                    contentDescription = "検索",
                    size = 18.dp,
                    tint = if (isSearchSelected) style.selectedTextColor else colors.content,
                )
            }
        }
    }
}

@Composable
private fun FrostedSlidingTabStrip(
    items: List<TopTab>,
    selectedTab: TopTab?,
    style: com.amiami.liquidmusic.ui.theme.SelectionPillStyle,
    isDark: Boolean,
    verticalLayout: Boolean,
    interactive: Boolean,
    onSelectTab: (TopTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val currentItems by rememberUpdatedState(items)
    val currentSelected by rememberUpdatedState(selectedTab)
    val currentOnSelect by rememberUpdatedState(onSelectTab)

    val selectedIndex = selectedTab?.let { target -> items.indexOf(target) } ?: -1
    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(selectedIndex.coerceAtLeast(0).toFloat()) }

    val animatedIndex by animateFloatAsState(
        targetValue = if (isDragging) dragIndexFloat else selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = if (isDragging) spring(dampingRatio = 1f, stiffness = 1800f)
        else spring(dampingRatio = 0.76f, stiffness = 420f),
        label = "TabPillSlide",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
        label = "TabPillScale",
    )
    val glowBoost by animateFloatAsState(
        targetValue = if (isPressed || isDragging) 0.12f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "TabPillGlow",
    )

    val pillBrush = remember(style) {
        Brush.verticalGradient(listOf(style.pillTopColor, style.pillBottomColor))
    }
    val rimBrush = remember(style) {
        Brush.verticalGradient(listOf(style.rimTopColor, style.rimBottomColor))
    }

    BoxWithConstraints(
        modifier = modifier.pointerInput(interactive, items.size) {
            if (!interactive) return@pointerInput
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
                val startX = down.position.x
                val touchSlop = viewConfiguration.touchSlop

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (startedDrag) {
                            val tab = currentItems.getOrNull(lastIdx)
                            if (tab != null && tab != currentSelected) {
                                currentOnSelect(tab)
                            }
                        } else {
                            val tapIdx = (change.position.x / slotW).toInt().coerceIn(0, count - 1)
                            val tab = currentItems.getOrNull(tapIdx)
                            if (tab != null) {
                                currentOnSelect(tab)
                            }
                        }
                        change.consume()
                        break
                    }

                    val dx = change.position.x - startX
                    if (!startedDrag && abs(dx) > touchSlop) {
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
                        }
                    }
                }
                isDragging = false
                isPressed = false
            }
        },
    ) {
        val tabWidth = maxWidth / items.size
        val tabHeight = maxHeight

        // Non-blackening frosted sliding pill indicator
        if (selectedIndex >= 0 || isDragging) {
            Box(
                modifier = Modifier
                    .width(tabWidth)
                    .height(tabHeight)
                    .offset {
                        IntOffset(
                            x = (animatedIndex * tabWidth.toPx()).roundToInt(),
                            y = 0,
                        )
                    }
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .shadow(
                        elevation = if (isDark) 3.dp else 2.dp,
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
                    .border(0.75.dp, rimBrush, CircleShape),
            )
        }

        // Foreground tab icons & labels
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { idx, tab ->
                val isSelected = if (isDragging) idx == dragIndexFloat.roundToInt() else idx == selectedIndex
                val tint by animateColorAsState(
                    targetValue = if (isSelected) style.selectedTextColor else style.unselectedTextColor,
                    animationSpec = tween(durationMillis = 150),
                    label = "TabTint",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.Tab
                            semanticsSelected = isSelected
                            contentDescription = tab.labelJa
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (verticalLayout) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(tab.iconVector()),
                                contentDescription = null,
                                size = 21.dp,
                                tint = tint,
                            )
                            Text(
                                text = tab.labelJa,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 6.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(tab.iconVector()),
                                contentDescription = null,
                                size = 18.dp,
                                tint = tint,
                            )
                            Text(
                                text = tab.labelJa,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
