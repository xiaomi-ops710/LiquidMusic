package com.amiami.liquidmusic.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.BuildConfig
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.components.LiquidMusicSegments
import com.amiami.liquidmusic.ui.theme.LiquidMusicAccents
import com.amiami.liquidmusic.ui.theme.LiquidMusicThemeState
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidGlassHost
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidIconButton
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSwitch
import dev.liquiddroid.liquid.ButtonStyle
import dev.liquiddroid.liquid.GlassAppearance

/**
 * Minimal Phase 0 verification screen.
 * Confirms LiquidDroid Compose backdrop rendering, theme switching, accent colors,
 * LiquidButton / LiquidSwitch / LiquidSegments, and custom SVG icon resolution.
 */
@Composable
fun Phase0VerificationScreen(
    themeState: LiquidMusicThemeState,
    onThemeChange: (LiquidMusicThemeState) -> Unit,
) {
    var tapCount by rememberSaveable { mutableIntStateOf(0) }
    val supportsRefraction = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val appearanceItems = listOf(
        GlassAppearance.System to "自動",
        GlassAppearance.Light to "ライト",
        GlassAppearance.Dark to "ダーク",
    )

    LiquidGlassHost(
        modifier = Modifier.fillMaxSize(),
        backdrop = {
            Phase0Backdrop(accent = themeState.accent)
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                recipe = GlassRecipe.RegularLarge,
                alignment = Alignment.CenterStart,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Note),
                            contentDescription = null,
                            size = 24.dp,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "LiquidMusic · Phase 0",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "${BuildConfig.APPLICATION_ID} (${BuildConfig.VERSION_NAME})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "API ${Build.VERSION.SDK_INT} · ${
                            if (supportsRefraction) "AGSL Refraction Ready" else "Android 12 Blur Fallback"
                        } · SVG Icons: ${LiquidMusicIcons.all.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            LiquidMusicSegments(
                items = appearanceItems,
                selected = themeState.appearance,
                onSelected = { onThemeChange(themeState.copy(appearance = it)) },
                modifier = Modifier.fillMaxWidth(),
            )

            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                recipe = GlassRecipe.RegularLarge,
                alignment = Alignment.CenterStart,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Liquid Glass & Haptics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (supportsRefraction) {
                        ToggleRow(
                            label = "背景の屈折効果 (Refraction)",
                            checked = themeState.refraction,
                            onCheckedChange = { onThemeChange(themeState.copy(refraction = it)) },
                        )
                    }
                    ToggleRow(
                        label = "透明度を下げる",
                        checked = themeState.reducedTransparency,
                        onCheckedChange = { onThemeChange(themeState.copy(reducedTransparency = it)) },
                    )
                    ToggleRow(
                        label = "ハプティクス",
                        checked = themeState.haptics,
                        onCheckedChange = { onThemeChange(themeState.copy(haptics = it)) },
                    )
                    ToggleRow(
                        label = "強いタップ (Stronger taps)",
                        checked = themeState.strongHaptics,
                        enabled = themeState.haptics,
                        onCheckedChange = { onThemeChange(themeState.copy(strongHaptics = it)) },
                    )
                }
            }

            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                recipe = GlassRecipe.RegularLarge,
                alignment = Alignment.CenterStart,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "アクセントカラー",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LiquidMusicAccents.forEach { option ->
                            val selected = option.color == themeState.accent
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(option.color)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                width = 2.5.dp,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                shape = CircleShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        onThemeChange(themeState.copy(accent = option.color))
                                    }
                                    .semantics { contentDescription = option.label },
                            )
                        }
                    }
                }
            }

            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                recipe = GlassRecipe.RegularLarge,
                alignment = Alignment.CenterStart,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "IconResolver 検証（SVG / Named）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        LiquidIconButton(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Pthome),
                            contentDescription = "ホーム",
                            onClick = { tapCount++ },
                        )
                        LiquidIconButton(
                            symbol = GlassSymbol.Named("magnifyingglass"),
                            contentDescription = "検索",
                            onClick = { tapCount++ },
                        )
                        LiquidIconButton(
                            symbol = GlassSymbol.Named("play.fill"),
                            contentDescription = "再生",
                            prominent = true,
                            onClick = { tapCount++ },
                        )
                        LiquidIconButton(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Qbub),
                            contentDescription = "歌詞",
                            onClick = { tapCount++ },
                        )
                        LiquidIconButton(
                            symbol = GlassSymbol.Named("gearshape"),
                            contentDescription = "設定",
                            onClick = { tapCount++ },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LiquidButton(
                            title = "Glass ($tapCount)",
                            onClick = { tapCount++ },
                            modifier = Modifier.weight(1f),
                            style = ButtonStyle.Regular,
                        )
                        LiquidButton(
                            title = "Prominent",
                            onClick = { tapCount++ },
                            modifier = Modifier.weight(1f),
                            style = ButtonStyle.Prominent,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun Phase0Backdrop(accent: Color) {
    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.42f),
                        bg,
                        Color(0xFF0A84FF).copy(alpha = 0.30f),
                    ),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 64.dp, end = 24.dp)
                .size(200.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.45f)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 80.dp, start = 20.dp)
                .size(220.dp)
                .clip(CircleShape)
                .background(Color(0xFFBF5AF2).copy(alpha = 0.35f)),
        )
    }
}
