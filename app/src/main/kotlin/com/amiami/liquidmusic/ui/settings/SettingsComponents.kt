package com.amiami.liquidmusic.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.theme.SettingsInfoRowPolicy
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSwitch
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.glasmioControlBackground

internal object Ios26Palette {
    val DarkPageBg = Color(0xFF000000)
    val LightPageBg = Color(0xFFF2F2F7)
    val DarkCardBg = Color(0xFF1C1C1E)
    val LightCardBg = Color(0xFFFFFFFF)
    val DarkSeparator = Color(0xFF38383A)
    val LightSeparator = Color(0x2E3C3C43)

    val IconGray = Color(0xFF8E8E93)
    val IconBlue = Color(0xFF0A84FF)
    val IconIndigo = Color(0xFF5E5CE6)
    val IconCyan = Color(0xFF32ADE6)
    val IconPink = Color(0xFFFA2D48)
    val IconPurple = Color(0xFFBF5AF2)
    val IconOrange = Color(0xFFFF9F0A)
    val IconGreen = Color(0xFF30D158)
    val IconRed = Color(0xFFFF453A)
    val IconTeal = Color(0xFF30B0C7)
}

@Composable
internal fun ios26PageBackground(): Color =
    if (LocalGlassColors.current.isDark) Ios26Palette.DarkPageBg else Ios26Palette.LightPageBg

@Composable
internal fun ios26CardBackground(): Color =
    if (LocalGlassColors.current.isDark) Ios26Palette.DarkCardBg else Ios26Palette.LightCardBg

@Composable
internal fun ios26SeparatorColor(): Color =
    if (LocalGlassColors.current.isDark) Ios26Palette.DarkSeparator else Ios26Palette.LightSeparator

/**
 * iOS 26-style top bar with circular Liquid Glass `<` back button and centered title.
 */
@Composable
internal fun Ios26SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    backContentDescription: String = "戻る",
    showBackButton: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val pageBg = ios26PageBackground()
    val scrimBrush = remember(pageBg) {
        Brush.verticalGradient(
            0f to pageBg,
            0.72f to pageBg.copy(alpha = 0.98f),
            0.90f to pageBg.copy(alpha = 0.72f),
            1f to pageBg.copy(alpha = 0.0f),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(scrimBrush)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
    ) {
        if (showBackButton) {
            LiquidPane(
                recipe = GlassRecipe.RegularSmall,
                shape = CircleShape,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onBack()
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(44.dp),
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.ChevronLeft),
                    contentDescription = backContentDescription,
                    size = 20.dp,
                    tint = colors.content,
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 17.5.sp,
            ),
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 60.dp),
        )

        if (trailing != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailing()
            }
        }
    }
}

/**
 * iOS 26 inset grouped rounded card container (`24.dp` corners) with optional header & footer caption.
 */
@Composable
internal fun Ios26GroupedCard(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalGlassColors.current
    val cardBg = ios26CardBackground()
    val shape = remember { RoundedCornerShape(24.dp) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                ),
                color = colors.secondaryContent,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 7.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .glasmioControlBackground(color = cardBg, shape = shape),
            content = content,
        )

        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                ),
                color = colors.secondaryContent,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 7.dp),
            )
        }
    }
}

/**
 * iOS 26 squircle category icon badge:
 * - Dark mode: sleek dark tinted squircle with crisp glass rim and glowing category-colored glyph.
 * - Light mode: vibrant filled squircle with pure white glyph.
 */
@Composable
internal fun Ios26CategorySquircleIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    iconSize: Dp = 17.dp,
) {
    val isDark = LocalGlassColors.current.isDark
    val shape = remember { RoundedCornerShape(8.dp) }
    val bgBrush = remember(isDark, tint) {
        if (isDark) {
            Brush.linearGradient(
                listOf(
                    Color(0xFF2B2B30),
                    Color(0xFF1A1A1E),
                ),
            )
        } else {
            Brush.linearGradient(
                listOf(
                    tint.copy(alpha = 0.92f),
                    tint,
                ),
            )
        }
    }
    val darkRimBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.06f),
            ),
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgBrush)
            .then(
                if (isDark) {
                    Modifier.border(
                        width = 0.75.dp,
                        brush = darkRimBrush,
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        LiquidIcon(
            symbol = GlassSymbol.Vector(icon),
            contentDescription = null,
            size = iconSize,
            tint = if (isDark) tint else Color.White,
        )
    }
}

@Composable
internal fun Ios26RowSeparator(
    indentStart: Dp = 16.dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentStart)
            .height(0.5.dp)
            .background(ios26SeparatorColor()),
    )
}

@Composable
internal fun Ios26NavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    detail: String? = null,
    icon: ImageVector? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    showTopSeparator: Boolean = true,
    showChevron: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current
    val sepIndent = if (icon != null) 58.dp else 16.dp

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Ios26RowSeparator(indentStart = sepIndent)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background(if (highlighted) accent.copy(alpha = 0.12f) else Color.Transparent)
                .clickable(role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onClick()
                }
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Ios26CategorySquircleIcon(icon = icon, tint = iconColor)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryContent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                    color = colors.secondaryContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            }
            if (showChevron) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.ChevronRight),
                    contentDescription = null,
                    size = 14.dp,
                    tint = colors.secondaryContent.copy(alpha = 0.55f),
                )
            }
        }
    }
}

@Composable
internal fun Ios26ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    showTopSeparator: Boolean = true,
    highlighted: Boolean = false,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    val sepIndent = if (icon != null) 58.dp else 16.dp

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Ios26RowSeparator(indentStart = sepIndent)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background(if (highlighted) accent.copy(alpha = 0.12f) else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Ios26CategorySquircleIcon(icon = icon, tint = iconColor)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                    color = if (enabled) colors.content else colors.secondaryContent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryContent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            LiquidSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = title },
            )
        }
    }
}

@Composable
internal fun Ios26ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    detail: String? = null,
    destructive: Boolean = false,
    accentTitle: Boolean = false,
    enabled: Boolean = true,
    showTopSeparator: Boolean = true,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val textColor = when {
        !enabled -> colors.secondaryContent.copy(alpha = 0.55f)
        destructive -> MaterialTheme.colorScheme.error
        accentTitle -> MaterialTheme.colorScheme.primary
        else -> colors.content
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Ios26RowSeparator(indentStart = 16.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clickable(enabled = enabled, role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onClick()
                }
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.5.sp,
                        fontWeight = if (accentTitle || destructive) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = textColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryContent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = colors.secondaryContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun Ios26ChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showTopSeparator: Boolean = true,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Ios26RowSeparator(indentStart = 16.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.RadioButton) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onClick()
                }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryContent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.Check),
                    contentDescription = "選択中",
                    size = 18.dp,
                    tint = accent,
                )
            }
        }
    }
}

@Composable
internal fun Ios26ValueInfoRow(
    title: String,
    value: String,
    showTopSeparator: Boolean = true,
) {
    val colors = LocalGlassColors.current
    val stacked = SettingsInfoRowPolicy.shouldStack(title, value)
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Ios26RowSeparator(indentStart = 16.dp)
        }
        if (stacked) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                    color = colors.secondaryContent,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                    color = colors.secondaryContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 168.dp),
                )
            }
        }
    }
}

/**
 * Circular radio indicator matching the Light/Dark preview cards in iOS 26 Appearance settings.
 */
@Composable
internal fun Ios26RadioCircle(
    selected: Boolean,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(
                if (selected) {
                    Modifier.background(accent)
                } else {
                    Modifier.border(1.75.dp, colors.secondaryContent.copy(alpha = 0.55f), CircleShape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            LiquidIcon(
                symbol = GlassSymbol.Vector(Heroicons.Outline.Check),
                contentDescription = "選択中",
                size = 13.dp,
                tint = Color.White,
            )
        }
    }
}

/**
 * Floating bottom Liquid Glass search pill (iOS 26 Settings style) that automatically rises above
 * the software keyboard via `imePadding()` and never obscures list content.
 */
@Composable
internal fun Ios26FloatingSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "設定を検索",
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidPane(
            recipe = GlassRecipe.RegularMedium,
            shape = CircleShape,
            alignment = Alignment.CenterStart,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.MagnifyingGlass),
                    contentDescription = "検索",
                    size = 18.dp,
                    tint = colors.secondaryContent,
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.5.sp,
                            color = colors.content,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "検索をクリア") {
                                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                onClear()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(Heroicons.Solid.XCircle),
                            contentDescription = "クリア",
                            size = 18.dp,
                            tint = colors.secondaryContent,
                        )
                    }
                }
            }
        }
    }
}
