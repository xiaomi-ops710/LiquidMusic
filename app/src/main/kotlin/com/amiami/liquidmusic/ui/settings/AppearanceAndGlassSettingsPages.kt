package com.amiami.liquidmusic.ui.settings

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.ArtworkCornerStyle
import com.amiami.liquidmusic.domain.model.ArtworkQuality
import com.amiami.liquidmusic.domain.model.NavigationMode
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.TopTab
import com.amiami.liquidmusic.ui.theme.LiquidMusicAccents
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import com.amiami.liquidmusic.ui.theme.resolvePreviewGlassColors
import com.amiami.liquidmusic.ui.components.LiquidMusicSegments
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberStaticLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSliderStyle
import kotlin.math.roundToInt

/**
 * iOS 26-style 「外観モード」 subpage:
 * - Side-by-side Light / Dark visual mockup cards with radio circles
 * - 「自動（システムに合わせる）」 toggle
 * - 「Liquid Glass >」 entry row with live mode readout
 * - 6 accent color swatches
 * - Text size slider + Bold text toggle
 * - Artwork corner radius selector + Reduce Motion / Parallax toggles
 */
@Composable
internal fun AppearanceModePage(
    settings: AppSettings,
    controlLensBackdrop: Backdrop,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onOpenLiquidGlass: () -> Unit,
    onAccentChange: (String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onBoldTextChange: (Boolean) -> Unit,
    onArtworkCornerChange: (ArtworkCornerStyle) -> Unit,
    onReduceMotionChange: (Boolean) -> Unit,
    onReduceParallaxChange: (Boolean) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (settings.appearance) {
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
        AppearanceMode.AUTO -> systemDark
    }
    val isAuto = settings.appearance == AppearanceMode.AUTO

    var draggingFont by remember { mutableStateOf(false) }
    var fontDraft by remember { mutableFloatStateOf(settings.fontScale) }
    LaunchedEffect(settings.fontScale, draggingFont) {
        if (!draggingFont) fontDraft = settings.fontScale
    }
    val shownFontPct = ((if (draggingFont) fontDraft else settings.fontScale) * 100f).roundToInt()

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // 1. Light / Dark 2-column preview + Auto toggle (matches iOS 26 screenshot #2)
        item(key = "appearance_cards", contentType = "preview_cards") {
            Ios26GroupedCard(
                header = "外観モード",
                footer = "“自動”では、端末のシステム設定に基づいてライトとダークが切り替わります。",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppearancePreviewOption(
                        label = "ライト",
                        darkPreview = false,
                        selected = !effectiveDark,
                        accent = accent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onAppearanceChange(AppearanceMode.LIGHT)
                        },
                    )
                    AppearancePreviewOption(
                        label = "ダーク",
                        darkPreview = true,
                        selected = effectiveDark,
                        accent = accent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onAppearanceChange(AppearanceMode.DARK)
                        },
                    )
                }

                Ios26ToggleRow(
                    title = "自動",
                    subtitle = if (isAuto) "システム設定に連動中" else null,
                    checked = isAuto,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "appearance_mode",
                    onCheckedChange = { auto ->
                        if (auto) {
                            onAppearanceChange(AppearanceMode.AUTO)
                        } else {
                            onAppearanceChange(if (systemDark) AppearanceMode.DARK else AppearanceMode.LIGHT)
                        }
                    },
                )
            }
        }

        // 2. Liquid Glass entry row
        item(key = "appearance_glass_link", contentType = "group") {
            Ios26GroupedCard(
                footer = "Liquid Glass は、背後のコンテンツに合わせてダイナミックに変化します。",
            ) {
                Ios26NavigationRow(
                    title = "Liquid Glass",
                    detail = if (settings.isGlassTinted) "色合い調整" else "よりクリア",
                    showTopSeparator = false,
                    onClick = onOpenLiquidGlass,
                )
            }
        }

        // 3. Accent color palette (6 colors)
        item(key = "appearance_accent", contentType = "accent") {
            val selectedColor = parseAccentColor(settings.accentHex)
            val selectedLabel = LiquidMusicAccents.firstOrNull { it.color == selectedColor }?.label ?: "カスタム"
            Ios26GroupedCard(
                header = "アクセントカラー",
                footer = "現在: $selectedLabel",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "accent_color") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiquidMusicAccents.forEachIndexed { idx, option ->
                        val hex = AppSettings.ACCENT_PALETTE_HEX.getOrNull(idx) ?: AppSettings.DEFAULT_ACCENT_HEX
                        val isSelected = selectedColor == option.color
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(option.color)
                                .then(
                                    if (isSelected) {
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
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.Check),
                                    contentDescription = null,
                                    size = 16.dp,
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Text size & Bold text
        item(key = "appearance_text", contentType = "text_controls") {
            Ios26GroupedCard(
                header = "テキスト表示",
                footer = "アプリ内の文字サイズを調整します。",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "font_scale") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "テキストサイズを変更",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = colors.content,
                        )
                        Text(
                            text = "$shownFontPct%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "A",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = colors.secondaryContent,
                        )
                        GlasmioSlider(
                            value = (if (draggingFont) fontDraft else settings.fontScale).coerceIn(0.85f, 1.30f),
                            onValueChange = { next ->
                                fontDraft = ((next * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.30f)
                            },
                            onValueChangeFinished = {
                                val snapped = ((fontDraft * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.30f)
                                if (snapped != settings.fontScale) {
                                    onFontScaleChange(snapped)
                                }
                            },
                            onDragStateChange = { dragging ->
                                draggingFont = dragging
                                if (dragging) fontDraft = settings.fontScale
                            },
                            valueRange = 0.85f..1.30f,
                            backdrop = controlLensBackdrop,
                            sliderStyle = GlasmioSliderStyle.Default,
                            minimumTrackTintColor = accent,
                            maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "A",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            color = colors.secondaryContent,
                        )
                    }
                }

                Ios26ToggleRow(
                    title = "文字を太くする",
                    checked = settings.boldText,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "bold_text",
                    onCheckedChange = onBoldTextChange,
                )
            }
        }

        // 5. Artwork corner radius style
        item(key = "appearance_artwork_corner", contentType = "artwork_corner") {
            Ios26GroupedCard(
                header = "アートワーク角丸",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "artwork_corner") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LiquidMusicSegments(
                        items = ArtworkCornerStyle.entries.map { it to it.labelJa },
                        selected = settings.artworkCornerStyle,
                        onSelected = onArtworkCornerChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkCornerStyle.entries.forEach { style ->
                            val isSelected = settings.artworkCornerStyle == style
                            val r = (10f * style.radiusScale).dp
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.RadioButton) { onArtworkCornerChange(style) }
                                    .padding(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(r))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(accent.copy(alpha = 0.9f), Color(0xFF5E5CE6)),
                                            ),
                                        )
                                        .then(
                                            if (isSelected) Modifier.border(2.dp, colors.content, RoundedCornerShape(r))
                                            else Modifier,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LiquidIcon(
                                        symbol = GlassSymbol.Vector(LiquidMusicIcons.Note),
                                        contentDescription = null,
                                        size = 18.dp,
                                        tint = Color.White,
                                    )
                                }
                                Text(
                                    text = style.labelJa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) accent else colors.secondaryContent,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Motion & Parallax
        item(key = "appearance_motion", contentType = "group") {
            Ios26GroupedCard(
                header = "モーションと視覚効果",
            ) {
                Ios26ToggleRow(
                    title = "モーション軽減",
                    subtitle = "画面遷移やアニメーションを抑える",
                    checked = settings.reduceMotion,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "reduce_motion",
                    onCheckedChange = onReduceMotionChange,
                )
                Ios26ToggleRow(
                    title = "視差効果を減らす",
                    subtitle = "背景の視差効果を抑える",
                    checked = settings.reduceParallax,
                    showTopSeparator = true,
                    onCheckedChange = onReduceParallaxChange,
                )
            }
        }
    }
}

@Composable
private fun AppearancePreviewOption(
    label: String,
    darkPreview: Boolean,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        PhoneThemePreviewCard(darkPreview = darkPreview)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
            ),
            color = colors.content,
        )
        Ios26RadioCircle(selected = selected, accent = accent)
    }
}

/**
 * Pure Compose Canvas miniature iOS 26 lock-screen / music glass preview (Light & Dark variants).
 */
@Composable
private fun PhoneThemePreviewCard(
    darkPreview: Boolean,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .size(width = 88.dp, height = 154.dp)
            .clip(shape)
            .border(
                width = 1.dp,
                color = if (darkPreview) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f),
                shape = shape,
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val bgColors = if (darkPreview) {
                listOf(Color(0xFF151828), Color(0xFF282F4B), Color(0xFF101320))
            } else {
                listOf(Color(0xFFE7D8C7), Color(0xFFF6EFE6), Color(0xFF9C8D7E))
            }
            drawRect(brush = Brush.verticalGradient(bgColors))

            // Sweeping sculptural ribbon 1
            val wave1 = Path().apply {
                moveTo(0f, size.height * 0.28f)
                cubicTo(
                    size.width * 0.45f, size.height * 0.08f,
                    size.width * 0.65f, size.height * 0.52f,
                    size.width, size.height * 0.34f,
                )
                lineTo(size.width, size.height * 0.68f)
                cubicTo(
                    size.width * 0.55f, size.height * 0.80f,
                    size.width * 0.35f, size.height * 0.44f,
                    0f, size.height * 0.64f,
                )
                close()
            }
            drawPath(
                path = wave1,
                brush = Brush.linearGradient(
                    colors = if (darkPreview) {
                        listOf(Color(0xFF475178), Color(0xFF1B2036), Color(0xFF63709E))
                    } else {
                        listOf(Color(0xFF8B7158), Color(0xFFFDFBF7), Color(0xFFB59E85))
                    },
                    start = Offset(0f, size.height * 0.2f),
                    end = Offset(size.width, size.height * 0.7f),
                ),
            )

            // Sweeping sculptural ribbon 2
            val wave2 = Path().apply {
                moveTo(0f, size.height * 0.66f)
                cubicTo(
                    size.width * 0.35f, size.height * 0.56f,
                    size.width * 0.65f, size.height * 0.88f,
                    size.width, size.height * 0.72f,
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(
                path = wave2,
                brush = Brush.linearGradient(
                    colors = if (darkPreview) {
                        listOf(Color(0xFF2B324D), Color(0xFF0E111C))
                    } else {
                        listOf(Color(0xFFD8CEC2), Color(0xFF6D5E52))
                    },
                ),
            )

            // Two frosted Liquid Glass card strips in center
            val glassFill = if (darkPreview) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.58f)
            val glassBorder = if (darkPreview) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.85f)
            val barW = size.width * 0.80f
            val barX = (size.width - barW) / 2f
            listOf(0.45f, 0.59f).forEach { yFrac ->
                drawRoundRect(
                    color = glassFill,
                    topLeft = Offset(barX, size.height * yFrac),
                    size = Size(barW, size.height * 0.11f),
                    cornerRadius = CornerRadius(12f, 12f),
                )
                drawRoundRect(
                    color = glassBorder,
                    topLeft = Offset(barX, size.height * yFrac),
                    size = Size(barW, size.height * 0.11f),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f),
                )
            }
        }

        // Mock clock "9:41"
        Text(
            text = "9:41",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            ),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp),
        )
    }
}

/**
 * iOS 26-style 「Liquid Glass」 subpage (matches screenshot #3):
 * - Top large Live Preview Card running real `LiquidGlassHost` over a vibrant original architectural
 *   horizon + "ようこそ LiquidMusic へ" backdrop with interactive glass circular button & search pill.
 * - 「クリア ↔ 色合い調整」 slider card with left/right glass icons (`Glclear` / `Glfill`).
 * - Detailed refraction (API 33+), refraction strength, blur/diffusion, reduced transparency,
 *   adaptive color, and HDR highlight controls.
 */
@Composable
internal fun LiquidGlassPage(
    settings: AppSettings,
    controlLensBackdrop: Backdrop,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onUpdateGlass: (
        refractionEnabled: Boolean?,
        refractionStrength: Float?,
        glassBlur: Float?,
        glassTint: Float?,
        adaptiveColor: Boolean?,
        hdrHighlights: Boolean?,
        reducedTransparency: Boolean?,
    ) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    val supportsRefraction = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    // Clear (0.0) <-> Tinted (1.0) unified slider maps smoothly to glassBlur (0.6..6.4) & glassTint (0.20..0.85)
    val initialClearTint = remember(settings.glassBlur) {
        ((settings.glassBlur - 0.6f) / 5.8f).coerceIn(0f, 1f)
    }
    var draggingClearTint by remember { mutableStateOf(false) }
    var clearTintDraft by remember { mutableFloatStateOf(initialClearTint) }
    LaunchedEffect(settings.glassBlur, draggingClearTint) {
        if (!draggingClearTint) {
            clearTintDraft = ((settings.glassBlur - 0.6f) / 5.8f).coerceIn(0f, 1f)
        }
    }
    val shownClearTint = if (draggingClearTint) clearTintDraft else initialClearTint

    var draggingRefr by remember { mutableStateOf(false) }
    var refrDraft by remember { mutableFloatStateOf(settings.refractionStrength) }
    LaunchedEffect(settings.refractionStrength, draggingRefr) {
        if (!draggingRefr) refrDraft = settings.refractionStrength
    }
    val shownRefr = if (draggingRefr) refrDraft else settings.refractionStrength

    var draggingBlur by remember { mutableStateOf(false) }
    var blurDraft by remember { mutableFloatStateOf(settings.glassBlur) }
    LaunchedEffect(settings.glassBlur, draggingBlur) {
        if (!draggingBlur) blurDraft = settings.glassBlur
    }
    val shownBlur = if (draggingBlur) blurDraft else settings.glassBlur

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // 1. Live Preview Card (faithful to screenshot #3, 100% original LiquidMusic scene)
        item(key = "glass_live_preview", contentType = "glass_preview") {
            LiquidGlassLivePreviewCard(
                settings = settings,
                clearTintFraction = shownClearTint,
                liveBlur = shownBlur,
                liveRefractionStrength = shownRefr,
                supportsRefraction = supportsRefraction,
            )
        }

        // 2. Clear <-> Tinted slider card with Glclear / Glfill icons
        item(key = "glass_clear_tint_slider", contentType = "slider") {
            Ios26GroupedCard(
                footer = "“クリア”を選択すると透明度が高くなり、“色合い調整”を選択すると不透明度が上がってコンテンツやコントロールのコントラストが強くなります。",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "liquid_glass_style") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(LiquidMusicIcons.Glclear),
                        contentDescription = "クリア",
                        size = 22.dp,
                        tint = colors.secondaryContent,
                    )
                    GlasmioSlider(
                        value = shownClearTint,
                        onValueChange = { next ->
                            clearTintDraft = next
                        },
                        onValueChangeFinished = {
                            val mappedBlur = (0.6f + clearTintDraft * 5.8f).coerceIn(0f, 8f)
                            val mappedTint = (0.20f + clearTintDraft * 0.65f).coerceIn(0f, 1f)
                            onUpdateGlass(null, null, mappedBlur, mappedTint, null, null, null)
                        },
                        onDragStateChange = { dragging ->
                            draggingClearTint = dragging
                            if (dragging) clearTintDraft = shownClearTint
                        },
                        backdrop = controlLensBackdrop,
                        sliderStyle = GlasmioSliderStyle.Default,
                        minimumTrackTintColor = accent,
                        maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                        modifier = Modifier.weight(1f),
                    )
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(LiquidMusicIcons.Glfill),
                        contentDescription = "色合い調整",
                        size = 22.dp,
                        tint = colors.secondaryContent,
                    )
                }
            }
        }

        // 3. Detailed Optical / Shader Settings
        item(key = "glass_optical_details", contentType = "group") {
            Ios26GroupedCard(
                header = "光学エフェクトの詳細",
                footer = if (supportsRefraction) {
                    "Android 13 以降ではライブ屈折が利用できます。"
                } else {
                    "この端末（API ${Build.VERSION.SDK_INT}）ではブラーで動作します。"
                },
            ) {
                if (supportsRefraction) {
                    Ios26ToggleRow(
                        title = "背景の屈折",
                        subtitle = "ガラスの縁で背景を屈折させる",
                        checked = settings.glassRefractionEnabled,
                        showTopSeparator = false,
                        highlighted = highlightedItemId == "glass_refraction",
                        onCheckedChange = { enabled ->
                            onUpdateGlass(enabled, null, null, null, null, null, null)
                        },
                    )
                }

                Ios26ToggleRow(
                    title = "透明度を下げる",
                    subtitle = "不透明度を上げて見やすくする",
                    checked = settings.reducedTransparency,
                    showTopSeparator = supportsRefraction,
                    onCheckedChange = { reduced ->
                        onUpdateGlass(null, null, null, null, null, null, reduced)
                    },
                )

                Ios26ToggleRow(
                    title = "適応色",
                    subtitle = "背景の明るさに合わせて文字色を調整",
                    checked = settings.adaptiveColor,
                    showTopSeparator = true,
                    onCheckedChange = { adaptive ->
                        onUpdateGlass(null, null, null, null, adaptive, null, null)
                    },
                )

                if (supportsRefraction) {
                    Ios26ToggleRow(
                        title = "HDR ハイライト",
                        subtitle = "対応画面でガラスの光沢を強調",
                        checked = settings.hdrHighlights,
                        enabled = !settings.reducedTransparency,
                        showTopSeparator = true,
                        onCheckedChange = { hdr ->
                            onUpdateGlass(null, null, null, null, null, hdr, null)
                        },
                    )
                }

                // Blur / optical diffusion fine slider
                Ios26RowSeparator(indentStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "ブラー / 光学拡散",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.content,
                        )
                        Text(
                            text = String.format("%.1f", if (draggingBlur) blurDraft else settings.glassBlur),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.secondaryContent,
                        )
                    }
                    GlasmioSlider(
                        value = shownBlur.coerceIn(0f, 8f),
                        onValueChange = { next ->
                            blurDraft = next
                        },
                        onValueChangeFinished = {
                            onUpdateGlass(null, null, blurDraft.coerceIn(0f, 8f), null, null, null, null)
                        },
                        onDragStateChange = { dragging ->
                            draggingBlur = dragging
                            if (dragging) blurDraft = settings.glassBlur
                        },
                        valueRange = 0f..8f,
                        backdrop = controlLensBackdrop,
                        sliderStyle = GlasmioSliderStyle.Default,
                        minimumTrackTintColor = accent,
                        maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (supportsRefraction && settings.glassRefractionEnabled) {
                    Ios26RowSeparator(indentStart = 16.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "屈折強度",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.content,
                            )
                            Text(
                                text = String.format("%.2fx", shownRefr),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.secondaryContent,
                            )
                        }
                        GlasmioSlider(
                            value = shownRefr.coerceIn(0f, 2f),
                            onValueChange = { next ->
                                refrDraft = next
                            },
                            onValueChangeFinished = {
                                onUpdateGlass(null, refrDraft.coerceIn(0f, 2f), null, null, null, null, null)
                            },
                            onDragStateChange = { dragging ->
                                draggingRefr = dragging
                                if (dragging) refrDraft = settings.refractionStrength
                            },
                            valueRange = 0f..2f,
                            backdrop = controlLensBackdrop,
                            sliderStyle = GlasmioSliderStyle.Default,
                            minimumTrackTintColor = accent,
                            maximumTrackTintColor = colors.content.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dedicated leaf static `LayerBackdrop` live preview card over an original LiquidMusic sunlit
 * glass-pavilion canvas scene so users see Clear <-> Tinted, Refraction, and Reduced Transparency
 * changes live without nesting `LiquidGlassHost` or referencing parent Settings backdrops.
 */
@Composable
private fun LiquidGlassLivePreviewCard(
    settings: AppSettings,
    clearTintFraction: Float,
    liveBlur: Float,
    liveRefractionStrength: Float,
    supportsRefraction: Boolean,
) {
    val colors = LocalGlassColors.current
    val baseAppearance = LocalGlassAppearance.current
    val shape = RoundedCornerShape(26.dp)
    val accent = MaterialTheme.colorScheme.primary
    val previewStyle = remember(colors.isDark, clearTintFraction, settings.reducedTransparency, settings.adaptiveColor) {
        resolvePreviewGlassColors(
            isDark = colors.isDark,
            clearTintFraction = clearTintFraction,
            reducedTransparency = settings.reducedTransparency,
            adaptiveColor = settings.adaptiveColor,
        )
    }
    val liveDiffusion = remember(liveBlur, clearTintFraction) {
        ((liveBlur / 8f).coerceIn(0f, 1f) * 0.7f + clearTintFraction * 0.3f).coerceIn(0f, 1f)
    }
    val previewAppearance = remember(
        baseAppearance,
        settings.glassRefractionEnabled,
        supportsRefraction,
        settings.reducedTransparency,
        settings.adaptiveColor,
        liveDiffusion,
        liveRefractionStrength,
    ) {
        baseAppearance.copy(
            liquidGlassEnabled = supportsRefraction && settings.glassRefractionEnabled && !settings.reducedTransparency && liveRefractionStrength > 0.01f,
            reduceTransparency = settings.reducedTransparency,
            adaptiveColorScheme = settings.adaptiveColor,
            glassDiffusion = liveDiffusion,
        )
    }
    val previewRecipe = when {
        previewStyle.useClearRecipe -> GlassRecipe.Clear
        clearTintFraction < 0.75f -> GlassRecipe.RegularSmall
        else -> GlassRecipe.RegularMedium
    }
    val previewBackdrop = rememberStaticLayerBackdrop()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(292.dp)
            .clip(shape)
            .border(
                0.75.dp,
                if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                shape,
            ),
    ) {
        // Layer 1 (recorded leaf background — strictly zero glass controls or nested backdrops inside)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(previewBackdrop, reuseContent = true)
                .trackBackdropPosition(previewBackdrop),
        ) {
                    // Original architectural wave & garden horizon scene (zero trademark assets)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Sky gradient
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color(0xFF77B2F5),
                                0.42f to Color(0xFFC9E2FA),
                                0.64f to Color(0xFFE7F0F7),
                                1f to Color(0xFF1A241E),
                            ),
                        )

                        // Soft daylight cloud glow
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.40f),
                                radius = size.width * 0.36f,
                            ),
                            center = Offset(size.width * 0.18f, size.height * 0.40f),
                            radius = size.width * 0.36f,
                        )

                        // Sweeping modern concert hall / pavilion curved white fins
                        val finCount = 4
                        for (i in 0 until finCount) {
                            val topY = size.height * (0.04f + i * 0.15f)
                            val botY = topY + size.height * 0.085f
                            val finPath = Path().apply {
                                moveTo(size.width * (0.34f + i * 0.015f), topY + size.height * 0.24f)
                                cubicTo(
                                    size.width * 0.48f, topY - size.height * 0.02f,
                                    size.width * 0.76f, topY - size.height * 0.08f,
                                    size.width * 1.04f, topY - size.height * 0.12f,
                                )
                                lineTo(size.width * 1.04f, botY - size.height * 0.04f)
                                cubicTo(
                                    size.width * 0.76f, botY + size.height * 0.01f,
                                    size.width * 0.50f, botY + size.height * 0.05f,
                                    size.width * (0.36f + i * 0.015f), botY + size.height * 0.22f,
                                )
                                close()
                            }
                            // Glass atrium shadow band between fins
                            drawPath(
                                path = finPath,
                                brush = Brush.linearGradient(
                                    listOf(Color(0xFFECEBE4), Color(0xFFF9F8F3), Color(0xFFD5D7D2)),
                                    start = Offset(size.width * 0.35f, topY),
                                    end = Offset(size.width, botY),
                                ),
                            )
                            val glassBand = Path().apply {
                                moveTo(size.width * (0.38f + i * 0.015f), botY + size.height * 0.20f)
                                cubicTo(
                                    size.width * 0.54f, botY + size.height * 0.03f,
                                    size.width * 0.80f, botY - size.height * 0.01f,
                                    size.width * 1.04f, botY - size.height * 0.04f,
                                )
                                lineTo(size.width * 1.04f, botY + size.height * 0.05f)
                                cubicTo(
                                    size.width * 0.78f, botY + size.height * 0.09f,
                                    size.width * 0.55f, botY + size.height * 0.12f,
                                    size.width * (0.40f + i * 0.015f), botY + size.height * 0.25f,
                                )
                                close()
                            }
                            drawPath(
                                path = glassBand,
                                brush = Brush.linearGradient(
                                    listOf(Color(0xFF28486B), Color(0xFF3E6C99), Color(0xFF1E3247)),
                                ),
                            )
                        }

                        // Lush green grove on the left & park pathway
                        val foliage = Path().apply {
                            moveTo(0f, size.height * 0.56f)
                            cubicTo(
                                size.width * 0.14f, size.height * 0.44f,
                                size.width * 0.28f, size.height * 0.50f,
                                size.width * 0.42f, size.height * 0.65f,
                            )
                            cubicTo(
                                size.width * 0.66f, size.height * 0.60f,
                                size.width * 0.86f, size.height * 0.58f,
                                size.width, size.height * 0.64f,
                            )
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(
                            path = foliage,
                            brush = Brush.verticalGradient(
                                listOf(Color(0xFF476930), Color(0xFF2B411E), Color(0xFF141B14)),
                                startY = size.height * 0.46f,
                                endY = size.height,
                            ),
                        )

                        // Dark bottom vignette strictly confined below the floating glass pills (0.84..1.0)
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.84f to Color.Transparent,
                                0.94f to Color.Black.copy(alpha = 0.48f),
                                1f to Color.Black.copy(alpha = 0.82f),
                            ),
                        )
                    }

                    // Bold white headline peeking beneath the floating Liquid Glass controls
                    Text(
                        text = "ようこそ LiquidMusic へ",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 23.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
        }

        // Layer 2 (sibling foreground glass controls sampling ONLY previewBackdrop)
        GlasmioBackdropProvider(previewBackdrop) {
            CompositionLocalProvider(LocalGlassAppearance provides previewAppearance) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Status badge top-right
                    val modeBadge = buildString {
                        append(if (clearTintFraction >= 0.45f) "色合い調整" else "よりクリア")
                        if (supportsRefraction && settings.glassRefractionEnabled) append(" · 屈折 ON")
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp)
                            .clip(CircleShape)
                            .background(previewStyle.badgeBackgroundColor)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = modeBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = previewStyle.badgeForegroundColor,
                        )
                    }

                    // Foreground floating Liquid Glass controls (menu circle + search pill)
                    val previewTintMod = if (previewStyle.tintAlpha > 0.001f) {
                        Modifier.background(previewStyle.tintColor.copy(alpha = previewStyle.tintAlpha))
                    } else {
                        Modifier
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 34.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LiquidPane(
                            recipe = previewRecipe,
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(previewTintMod),
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.Bars3),
                                    contentDescription = null,
                                    size = 20.dp,
                                    tint = previewStyle.foregroundColor,
                                )
                            }
                        }

                        LiquidPane(
                            recipe = previewRecipe,
                            shape = CircleShape,
                            alignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(previewTintMod)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.MagnifyingGlass),
                                    contentDescription = null,
                                    size = 18.dp,
                                    tint = previewStyle.secondaryForegroundColor,
                                )
                                Text(
                                    text = "検索",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = previewStyle.secondaryForegroundColor,
                                )
                                Spacer(Modifier.weight(1f))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 「表示と操作」 subpage: navigation layout, startup tab, artwork quality, and haptics controls.
 */
@Composable
internal fun DisplayAndControlsPage(
    settings: AppSettings,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onNavigationModeChange: (NavigationMode) -> Unit,
    onStartupTabChange: (String) -> Unit,
    onArtworkQualityChange: (ArtworkQuality) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onStrongHapticsChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "display_nav_mode", contentType = "segments") {
            Ios26GroupedCard(
                header = "ナビゲーション表示",
                footer = "タブレットや横幅の広い画面での初期レイアウトを設定します。",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "navigation_mode") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(16.dp),
                ) {
                    LiquidMusicSegments(
                        items = listOf(
                            NavigationMode.TABS to "タブバー",
                            NavigationMode.SIDEBAR to "サイドバー",
                        ),
                        selected = settings.navigationMode,
                        onSelected = onNavigationModeChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item(key = "display_startup_tab", contentType = "group") {
            Ios26GroupedCard(
                header = "開始タブ",
                footer = "次回アプリ起動時に最初に開くタブを選択します。",
            ) {
                TopTab.entries.forEachIndexed { idx, tab ->
                    Ios26ChoiceRow(
                        title = tab.labelJa,
                        selected = settings.startupTab == tab.routeKey,
                        showTopSeparator = idx > 0,
                        onClick = { onStartupTabChange(tab.routeKey) },
                    )
                }
            }
        }

        item(key = "display_artwork_quality", contentType = "group") {
            Ios26GroupedCard(
                header = "ジャケット画質優先",
                footer = "“標準”はモバイル通信時のデータ通信量を節約します。“高画質”はフル解像度で表示します。",
            ) {
                ArtworkQuality.entries.forEachIndexed { idx, quality ->
                    Ios26ChoiceRow(
                        title = quality.labelJa,
                        subtitle = if (quality == ArtworkQuality.HIGH) "最大 1200px の高精細ジャケット" else "省データ・高速表示",
                        selected = settings.artworkQuality == quality,
                        showTopSeparator = idx > 0,
                        onClick = { onArtworkQualityChange(quality) },
                    )
                }
            }
        }

        item(key = "display_haptics", contentType = "group") {
            Ios26GroupedCard(
                header = "ハプティクス",
                footer = "操作時の触覚フィードバックを設定します。",
            ) {
                Ios26ToggleRow(
                    title = "ハプティクス",
                    checked = settings.hapticsEnabled,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "haptics",
                    onCheckedChange = onHapticsChange,
                )
                Ios26ToggleRow(
                    title = "強いタップ",
                    subtitle = "操作時の振動を強める",
                    checked = settings.strongHaptics,
                    enabled = settings.hapticsEnabled,
                    showTopSeparator = true,
                    onCheckedChange = onStrongHapticsChange,
                )
                Ios26ActionRow(
                    title = "ハプティクスをテスト",
                    accentTitle = true,
                    enabled = settings.hapticsEnabled,
                    showTopSeparator = true,
                    onClick = {
                        haptics.performHapticFeedback(
                            if (settings.strongHaptics) HapticFeedbackType.LongPress else HapticFeedbackType.SegmentTick,
                        )
                    },
                )
            }
        }
    }
}
