package com.amiami.liquidmusic.ui.shell

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.theme.LiquidMusicAccents
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSegments
import dev.liquiddroid.compose.LiquidSwitch
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.launch

/**
 * In-window Liquid Glass quick settings overlay (appearance, accent color, refraction,
 * reduced transparency, haptics, notification permission).
 *
 * Hosted directly in the app window rather than a cross-window `Dialog` sheet so opening,
 * scrim-tapping, swiping down, and reopening respond deterministically on every single tap.
 */
@Composable
fun QuickSettingsOverlay(
    visible: Boolean,
    backdrop: Backdrop,
    settings: AppSettings,
    notificationPermissionGranted: Boolean,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onAccentChange: (String) -> Unit,
    onRefractionChange: (Boolean) -> Unit,
    onReducedTransparencyChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenEqualizer: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var mounted by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(if (visible) 1f else 0f) } // 0f = hidden, 1f = shown
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            mounted = true
            dragOffsetY.snapTo(0f)
            if (reduceMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
            }
        } else if (mounted) {
            if (reduceMotion) {
                progress.snapTo(0f)
            } else {
                progress.animateTo(0f, spring(dampingRatio = 0.94f, stiffness = 480f))
            }
            dragOffsetY.snapTo(0f)
            mounted = false
        }
    }

    if (!mounted) return

    BackHandler(enabled = visible) { onDismiss() }

    val supportsRefraction = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val appearanceItems = remember {
        listOf(
            AppearanceMode.AUTO to "自動",
            AppearanceMode.LIGHT to "ライト",
            AppearanceMode.DARK to "ダーク",
        )
    }
    val dismissThresholdPx = with(density) { 84.dp.toPx() }
    val colors = LocalGlassColors.current
    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(30f),
    ) {
        // Dimmed backdrop scrim (tap outside to close)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = if (colors.isDark) 0.56f else 0.30f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        // Bottom-anchored Liquid Glass sheet card
        GlasmioBackdropProvider(backdrop) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val hiddenOffset = size.height.coerceAtLeast(1f)
                        translationY = (1f - progress.value) * hiddenOffset + dragOffsetY.value
                    }
                    // Consume taps on non-interactive sheet surface so they never fall through to the scrim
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
                                if (dragOffsetY.value >= dismissThresholdPx) {
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 440f))
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 440f))
                                }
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
                        // Top drag grabber
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 38.dp, height = 4.5.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContent.copy(alpha = 0.45f)),
                            )
                        }

                        // Header with title and explicit close button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "外観・Liquid Glass 設定",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.content,
                            )
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.secondaryContent.copy(alpha = 0.16f))
                                    .clickable(role = Role.Button, onClickLabel = "閉じる") {
                                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        onDismiss()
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

                        LiquidSegments(
                            items = appearanceItems,
                            selected = settings.appearance,
                            onSelected = onAppearanceChange,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "アクセントカラー",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.secondaryContent,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                LiquidMusicAccents.forEachIndexed { idx, option ->
                                    val hex = AppSettings.ACCENT_PALETTE_HEX.getOrNull(idx)
                                        ?: AppSettings.DEFAULT_ACCENT_HEX
                                    val selected = parseAccentColor(settings.accentHex) == option.color
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(option.color)
                                            .then(
                                                if (selected) {
                                                    Modifier.border(2.5.dp, colors.content, CircleShape)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clickable(role = Role.RadioButton) {
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                onAccentChange(hex)
                                            }
                                            .semantics { contentDescription = option.label },
                                    )
                                }
                            }
                        }

                        GlasmioGroupedList {
                            if (supportsRefraction) {
                                GlasmioListRow(
                                    title = "背景の屈折 (Refraction)",
                                    showTopSeparator = false,
                                    showDisclosure = false,
                                    trailing = {
                                        LiquidSwitch(
                                            checked = settings.glassRefractionEnabled,
                                            onCheckedChange = onRefractionChange,
                                        )
                                    },
                                )
                            }
                            GlasmioListRow(
                                title = "透明度を下げる",
                                showTopSeparator = supportsRefraction,
                                showDisclosure = false,
                                trailing = {
                                    LiquidSwitch(
                                        checked = settings.reducedTransparency,
                                        onCheckedChange = onReducedTransparencyChange,
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = "ハプティクス",
                                showDisclosure = false,
                                trailing = {
                                    LiquidSwitch(
                                        checked = settings.hapticsEnabled,
                                        onCheckedChange = onHapticsChange,
                                    )
                                },
                            )
                            if (onOpenEqualizer != null) {
                                GlasmioListRow(
                                    title = "イコライザー・音質設定",
                                    showDisclosure = true,
                                    onClick = {
                                        onDismiss()
                                        onOpenEqualizer()
                                    },
                                )
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                GlasmioListRow(
                                    title = "通知権限 (POST_NOTIFICATIONS)",
                                    detail = if (notificationPermissionGranted) "許可済み" else "未許可",
                                    showDisclosure = !notificationPermissionGranted,
                                    onClick = if (notificationPermissionGranted) null else onRequestNotificationPermission,
                                )
                            }
                        }

                        Text(
                            text = "詳細設定（全10セクション・2ペイン）は Phase 7 で実装します。",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = colors.secondaryContent,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
