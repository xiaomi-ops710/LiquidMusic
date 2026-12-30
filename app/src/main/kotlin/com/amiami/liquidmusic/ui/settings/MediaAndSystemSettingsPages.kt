package com.amiami.liquidmusic.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.BuildConfig
import com.amiami.liquidmusic.data.diagnostics.LogEntry
import com.amiami.liquidmusic.data.local.datastore.YouTubeInstancesCache
import com.amiami.liquidmusic.data.update.GitHubReleaseInfo
import com.amiami.liquidmusic.data.update.GitHubReleaseUpdater
import com.amiami.liquidmusic.data.update.UpdateCheckResult
import com.amiami.liquidmusic.data.update.UpdateDownloadProgress
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AudioQuality
import com.amiami.liquidmusic.domain.model.LyricsAlignment
import com.amiami.liquidmusic.domain.model.LyricsTimingPolicy
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import com.amiami.liquidmusic.domain.model.UpdateCheckFrequency
import com.amiami.liquidmusic.domain.model.YouTubeClientPreference
import com.amiami.liquidmusic.playback.audiofx.AudioEffectState
import com.amiami.liquidmusic.playback.output.AudioOutputDevice
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.theme.LiquidMusicAccents
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import com.amiami.liquidmusic.ui.components.LiquidMusicSegments
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.GlasmioScrollableTabRow
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import io.github.neoruaa.glasmio.ui.GlasmioSliderStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class LibraryStatsSnapshot(
    val trackCount: Int,
    val playlistCount: Int,
    val favoriteCount: Int,
    val recentCount: Int,
    val offlineCount: Int,
    val hiddenCount: Int,
    val totalPlayCount: Int,
)

internal fun formatBytesReadable(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L * 1024L -> String.format("%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        safe >= 1024L * 1024L -> String.format("%.1f MB", safe / (1024.0 * 1024.0))
        safe >= 1024L -> String.format("%.0f KB", safe / 1024.0)
        else -> "$safe B"
    }
}

private val DATE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

internal fun formatEpochTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "未確認"
    return runCatching {
        DATE_TIME_FMT.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
    }.getOrDefault("未確認")
}

// ---------------------------------------------------------------------------
// 1. Profile / Account Page
// ---------------------------------------------------------------------------

@Composable
internal fun ProfileAccountPage(
    settings: AppSettings,
    stats: LibraryStatsSnapshot,
    contentPadding: PaddingValues,
    onRequestEditName: () -> Unit,
    onAvatarColorChange: (String) -> Unit,
    onOpenBackup: () -> Unit,
    onRequestLocalImport: () -> Unit,
    onRequestAddUrl: () -> Unit,
    onShareApp: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val avatarColor = parseAccentColor(settings.profileAvatarColorHex)
    val displayName = settings.userName.ifBlank { "あなた" }
    val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "L"

    val avatarBrush = remember(avatarColor) {
        Brush.linearGradient(
            listOf(avatarColor, avatarColor.copy(alpha = 0.72f)),
        )
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "profile_hero", contentType = "profile_hero") {
            Ios26GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(avatarBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (settings.userName.isBlank()) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(Heroicons.Solid.User),
                                contentDescription = null,
                                size = 36.dp,
                                tint = Color.White,
                            )
                        } else {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp,
                                ),
                                color = Color.White,
                            )
                        }
                    }
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.content,
                    )
                    Text(
                        text = "ローカルプロファイル（クラウド送信なし）",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryContent,
                    )
                }

                Ios26NavigationRow(
                    title = "表示名を変更",
                    detail = displayName,
                    showTopSeparator = true,
                    onClick = onRequestEditName,
                )

                Ios26RowSeparator(indentStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "アイコンカラー",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = colors.secondaryContent,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LiquidMusicAccents.forEachIndexed { idx, option ->
                            val hex = AppSettings.ACCENT_PALETTE_HEX.getOrNull(idx) ?: AppSettings.DEFAULT_ACCENT_HEX
                            val selected = avatarColor == option.color
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(option.color)
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, colors.content, CircleShape)
                                        else Modifier,
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onAvatarColorChange(hex)
                                    }
                                    .semantics { contentDescription = option.label },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    LiquidIcon(
                                        symbol = GlassSymbol.Vector(Heroicons.Outline.Check),
                                        contentDescription = null,
                                        size = 15.dp,
                                        tint = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "profile_stats", contentType = "group") {
            Ios26GroupedCard(header = "ライブラリ統計") {
                Ios26ValueInfoRow("ライブラリ曲数", "${stats.trackCount} 曲", showTopSeparator = false)
                Ios26ValueInfoRow("プレイリスト / フォルダ", "${stats.playlistCount} 件")
                Ios26ValueInfoRow("お気に入りの曲", "${stats.favoriteCount} 曲")
                Ios26ValueInfoRow("オフライン保存済み", "${stats.offlineCount} 曲")
                Ios26ValueInfoRow("最近再生した履歴", "${stats.recentCount} 曲")
                Ios26ValueInfoRow("累計再生回数", "${stats.totalPlayCount} 回")
            }
        }

        item(key = "profile_shortcuts", contentType = "group") {
            Ios26GroupedCard(header = "クイックアクション") {
                Ios26NavigationRow(
                    title = "ローカル音声ファイルを取込",
                    icon = Heroicons.Outline.ArrowUpTray,
                    iconColor = Ios26Palette.IconBlue,
                    showTopSeparator = false,
                    onClick = onRequestLocalImport,
                )
                Ios26NavigationRow(
                    title = "外部 URL をライブラリに追加",
                    icon = Heroicons.Outline.Link,
                    iconColor = Ios26Palette.IconTeal,
                    onClick = onRequestAddUrl,
                )
                Ios26NavigationRow(
                    title = "バックアップと復元へ移動",
                    icon = LiquidMusicIcons.Download,
                    iconColor = Ios26Palette.IconGreen,
                    onClick = onOpenBackup,
                )
                Ios26NavigationRow(
                    title = "LiquidMusic を共有",
                    icon = Heroicons.Outline.ArrowUpOnSquare,
                    iconColor = Ios26Palette.IconPurple,
                    onClick = onShareApp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Playback & Audio Page
// ---------------------------------------------------------------------------

@Composable
internal fun PlaybackAudioPage(
    settings: AppSettings,
    audioEffectState: AudioEffectState,
    outputDevice: AudioOutputDevice,
    activeSleepTimer: SleepTimerMode,
    controlLensBackdrop: Backdrop,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onOpenEqualizer: () -> Unit,
    onAutoHeadroomChange: (Boolean) -> Unit,
    onCrossfadeEnabledChange: (Boolean) -> Unit,
    onCrossfadeDurationChange: (Float) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onAutoplayChange: (Boolean) -> Unit,
    onRememberPlaybackChange: (Boolean) -> Unit,
    onSeekIncrementChange: (Int) -> Unit,
    onAudioQualityChange: (AudioQuality) -> Unit,
    onSleepTimerChange: (SleepTimerMode) -> Unit,
    onOpenOutputSwitcher: () -> Unit,
    onPauseOnBtDisconnectChange: (Boolean) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    var draggingXfade by remember { mutableStateOf(false) }
    var xfadeDraft by remember { mutableFloatStateOf(settings.crossfadeDurationSec) }
    LaunchedEffect(settings.crossfadeDurationSec, draggingXfade) {
        if (!draggingXfade) xfadeDraft = settings.crossfadeDurationSec
    }

    val headroomDetail = when {
        !audioEffectState.autoHeadroomEnabled -> "オフ"
        audioEffectState.headroomAttenuationDb <= -0.05f ->
            String.format("自動 %.1f dB", audioEffectState.headroomAttenuationDb)
        else -> "待機中"
    }
    val eqSummary = buildList {
        if (audioEffectState.equalizerEnabled) add(audioEffectState.preset.labelJa)
        if (audioEffectState.bassBoostEnabled && audioEffectState.bassBoostStrength > 0) add("低音")
        if (audioEffectState.loudnessEnabled && audioEffectState.loudnessTargetGainMb > 0) add("音圧")
        if (audioEffectState.virtualizerEnabled && audioEffectState.virtualizerStrength > 0) add("立体")
    }.joinToString("・").ifEmpty { "オフ" }
    val speedItems = remember { AppSettings.PLAYBACK_SPEEDS.map { it to "${it}x" } }
    val seekItems = remember { AppSettings.SEEK_INCREMENT_OPTIONS_SEC.map { it to "${it}秒" } }
    val sleepOptions = remember {
        listOf(
            SleepTimerMode.Off to "オフ",
            SleepTimerMode.Minutes(15) to "15分",
            SleepTimerMode.Minutes(30) to "30分",
            SleepTimerMode.Minutes(45) to "45分",
            SleepTimerMode.Minutes(60) to "60分",
            SleepTimerMode.EndOfTrack to "曲終了時",
        )
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "playback_audiofx", contentType = "group") {
            Ios26GroupedCard(
                header = "オーディオ",
                footer = "すべてのエフェクトがオフのときはそのまま再生します。",
            ) {
                Ios26NavigationRow(
                    title = "イコライザー",
                    detail = eqSummary,
                    icon = Heroicons.Outline.AdjustmentsHorizontal,
                    iconColor = Ios26Palette.IconPink,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "equalizer_entry",
                    onClick = onOpenEqualizer,
                )
                Ios26ToggleRow(
                    title = "音割れ防止",
                    subtitle = headroomDetail,
                    checked = settings.autoHeadroomEnabled,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "auto_headroom",
                    onCheckedChange = onAutoHeadroomChange,
                )
            }
        }

        item(key = "playback_gapless_xfade", contentType = "group") {
            Ios26GroupedCard(
                header = "曲間再生",
                footer = if (settings.crossfadeEnabled) {
                    "曲の切り替わりを ${String.format("%.1f", settings.crossfadeDurationSec)} 秒で滑らかに繋ぎます。"
                } else {
                    "曲間の無音をなくして連続再生します。"
                },
            ) {
                Ios26ToggleRow(
                    title = "ギャップレス再生",
                    subtitle = "曲間の無音をなくす",
                    checked = !settings.crossfadeEnabled,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "gapless_crossfade",
                    onCheckedChange = { gapless -> onCrossfadeEnabledChange(!gapless) },
                )
                Ios26ToggleRow(
                    title = "クロスフェード",
                    subtitle = if (settings.crossfadeEnabled) "${String.format("%.1f", settings.crossfadeDurationSec)} 秒" else "オフ",
                    checked = settings.crossfadeEnabled,
                    showTopSeparator = true,
                    onCheckedChange = onCrossfadeEnabledChange,
                )
                if (settings.crossfadeEnabled) {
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
                                text = "クロスフェード秒数",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.content,
                            )
                            Text(
                                text = String.format("%.1f 秒", if (draggingXfade) xfadeDraft else settings.crossfadeDurationSec),
                                style = MaterialTheme.typography.labelLarge,
                                color = accent,
                            )
                        }
                        GlasmioSlider(
                            value = (if (draggingXfade) xfadeDraft else settings.crossfadeDurationSec).coerceIn(1f, 12f),
                            onValueChange = { next ->
                                xfadeDraft = ((next * 2f).roundToInt() / 2f).coerceIn(1f, 12f)
                            },
                            onValueChangeFinished = {
                                val snapped = ((xfadeDraft * 2f).roundToInt() / 2f).coerceIn(1f, 12f)
                                if (snapped != settings.crossfadeDurationSec) {
                                    onCrossfadeDurationChange(snapped)
                                }
                            },
                            onDragStateChange = { dragging ->
                                draggingXfade = dragging
                                if (dragging) xfadeDraft = settings.crossfadeDurationSec
                            },
                            valueRange = 1f..12f,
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

        item(key = "playback_speed_mode", contentType = "group") {
            Ios26GroupedCard(
                header = "再生コントロール",
                footer = "音程を保ったまま速度を変更します。",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "playback_speed") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "再生速度",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = colors.content,
                        )
                        Text(
                            text = "${settings.playbackSpeed}x",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                        )
                    }
                    GlasmioScrollableTabRow(
                        items = speedItems,
                        selected = AppSettings.PLAYBACK_SPEEDS.minBy { abs(it - settings.playbackSpeed) },
                        onSelected = onPlaybackSpeedChange,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Ios26ToggleRow(
                    title = "オートプレイ",
                    subtitle = "キュー終了後に関連曲を自動再生",
                    checked = settings.autoplay,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "autoplay",
                    onCheckedChange = onAutoplayChange,
                )
                Ios26ToggleRow(
                    title = "再生位置を記憶",
                    subtitle = "次回起動時に続きから再開",
                    checked = settings.rememberPlayback,
                    showTopSeparator = true,
                    onCheckedChange = onRememberPlaybackChange,
                )

                Ios26RowSeparator(indentStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "seek_increment") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "シーク間隔",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = seekItems,
                        selected = settings.seekIncrementSec,
                        onSelected = onSeekIncrementChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item(key = "playback_quality", contentType = "group") {
            Ios26GroupedCard(header = "音質優先") {
                AudioQuality.entries.forEachIndexed { idx, quality ->
                    Ios26ChoiceRow(
                        title = quality.labelJa,
                        subtitle = when (quality) {
                            AudioQuality.STANDARD -> "約 128 kbps 優先（通信量を抑制）"
                            AudioQuality.HIGH -> "高ビットレート AAC / M4A"
                            AudioQuality.BEST -> "最高ビットレート"
                        },
                        selected = settings.audioQuality == quality,
                        showTopSeparator = idx > 0,
                        onClick = { onAudioQualityChange(quality) },
                    )
                }
            }
        }

        item(key = "playback_sleep_output", contentType = "group") {
            Ios26GroupedCard(header = "スリープタイマーと出力") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "sleep_timer") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "スリープタイマー",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    GlasmioScrollableTabRow(
                        items = sleepOptions,
                        selected = activeSleepTimer,
                        onSelected = onSleepTimerChange,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Ios26NavigationRow(
                    title = "出力先切替",
                    detail = outputDevice.name.ifBlank { "この端末" },
                    icon = LiquidMusicIcons.Spkbt,
                    iconColor = Ios26Palette.IconBlue,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "output_switcher",
                    onClick = onOpenOutputSwitcher,
                )

                Ios26ToggleRow(
                    title = "切断時に一時停止",
                    subtitle = "イヤホンや Bluetooth 切断時",
                    checked = settings.pauseOnBluetoothDisconnect,
                    showTopSeparator = true,
                    onCheckedChange = onPauseOnBtDisconnectChange,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Lyrics Settings Page
// ---------------------------------------------------------------------------

@Composable
internal fun LyricsSettingsPage(
    settings: AppSettings,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onAutoFetchChange: (Boolean) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onAlignmentChange: (LyricsAlignment) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoResumeSecChange: (Float) -> Unit,
    onTimingPolicyChange: (LyricsTimingPolicy) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary

    val previewBrush = remember {
        Brush.linearGradient(listOf(Color(0xFF1F1C2C), Color(0xFF3A2D4F)))
    }
    val fontSizeItems = remember {
        listOf(19 to "小", 23 to "標準", 27 to "大", 31 to "特大")
    }
    val alignItems = remember {
        LyricsAlignment.entries.map { it to it.labelJa }
    }
    val resumeItems = remember {
        AppSettings.LYRICS_AUTO_RESUME_OPTIONS_SEC.map { sec ->
            sec to if (sec % 1f == 0f) "${sec.toInt()}秒" else "${sec}秒"
        }
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "lyrics_preview", contentType = "preview") {
            val align = if (settings.lyricsAlignment == LyricsAlignment.CENTER) TextAlign.Center else TextAlign.Start
            Ios26GroupedCard(header = "プレビュー") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(previewBrush)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "響き渡るメロディに乗せて",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = settings.lyricsFontSizeSp.sp,
                            lineHeight = (settings.lyricsFontSizeSp * 1.35f).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        textAlign = align,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "次のフレーズが静かに待っている",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = settings.lyricsFontSizeSp.sp,
                            lineHeight = (settings.lyricsFontSizeSp * 1.35f).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White.copy(alpha = 0.38f),
                        textAlign = align,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item(key = "lyrics_fetch_display", contentType = "group") {
            Ios26GroupedCard(header = "取得と表示") {
                Ios26ToggleRow(
                    title = "同期歌詞の自動取得",
                    subtitle = "再生開始時に同期歌詞を自動取得",
                    checked = settings.autoFetchLyrics,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "lyrics_auto_fetch",
                    onCheckedChange = onAutoFetchChange,
                )

                Ios26RowSeparator(indentStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "lyrics_style") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "文字サイズ",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = fontSizeItems,
                        selected = settings.lyricsFontSizeSp,
                        onSelected = onFontSizeChange,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "テキスト配置",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = alignItems,
                        selected = settings.lyricsAlignment,
                        onSelected = onAlignmentChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Ios26ToggleRow(
                    title = "表示中は画面を常時点灯",
                    checked = settings.keepScreenOnLyrics,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "lyrics_keep_screen_on",
                    onCheckedChange = onKeepScreenOnChange,
                )
            }
        }

        item(key = "lyrics_sync_behavior", contentType = "group") {
            Ios26GroupedCard(
                header = "スクロールとタイミング表示",
                footer = "手動スクロール後、指定秒数で再生位置へ自動追従します。",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "lyrics_timing_resume") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "自動追従までの時間",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = resumeItems,
                        selected = AppSettings.LYRICS_AUTO_RESUME_OPTIONS_SEC.minBy {
                            abs(it - settings.lyricsAutoResumeSec)
                        },
                        onSelected = onAutoResumeSecChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                LyricsTimingPolicy.entries.forEach { policy ->
                    Ios26ChoiceRow(
                        title = policy.labelJa,
                        subtitle = when (policy) {
                            LyricsTimingPolicy.AUTO -> "同期歌詞があれば自動でハイライト"
                            LyricsTimingPolicy.MANUAL_OFFSET -> "現在のタイミング補正値を常時表示"
                            LyricsTimingPolicy.PLAIN_ONLY -> "同期せずテキスト全体を表示"
                        },
                        selected = settings.lyricsTimingPolicy == policy,
                        showTopSeparator = true,
                        onClick = { onTimingPolicyChange(policy) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Library & Storage Page
// ---------------------------------------------------------------------------

@Composable
internal fun LibraryStoragePage(
    settings: AppSettings,
    stats: LibraryStatsSnapshot,
    cacheUsedBytes: Long,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onCacheLimitChange: (Int) -> Unit,
    onClearAudioCache: () -> Unit,
    onWifiOnlyStreamingChange: (Boolean) -> Unit,
    onWifiOnlyDownloadChange: (Boolean) -> Unit,
    onCacheArtworkOfflineChange: (Boolean) -> Unit,
    onMaxPlayHistoryChange: (Int) -> Unit,
    onMaxSearchHistoryChange: (Int) -> Unit,
    onRequestLocalImport: () -> Unit,
    onOpenHiddenTracks: () -> Unit,
    onRequestClearPlayHistory: () -> Unit,
    onRequestClearSearchHistory: () -> Unit,
    onRequestResetPlayCounts: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary

    val cacheLimitItems = remember {
        AppSettings.CACHE_LIMIT_OPTIONS_MB.map { mb ->
            mb to if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
        }
    }
    val playHistoryItems = remember {
        AppSettings.PLAY_HISTORY_LIMIT_OPTIONS.map { it to "${it}件" }
    }
    val searchHistoryItems = remember {
        AppSettings.SEARCH_HISTORY_LIMIT_OPTIONS.map { it to "${it}件" }
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "storage_cache", contentType = "group") {
            Ios26GroupedCard(
                header = "音声キャッシュ",
                footer = "上限の変更は次回起動時から反映されます。",
            ) {
                Ios26ValueInfoRow(
                    title = "使用量",
                    value = "${formatBytesReadable(cacheUsedBytes)} / ${settings.audioCacheMaxMb} MB",
                    showTopSeparator = false,
                )
                Ios26RowSeparator(indentStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "audio_cache") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "キャッシュ上限",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    GlasmioScrollableTabRow(
                        items = cacheLimitItems,
                        selected = settings.audioCacheMaxMb,
                        onSelected = onCacheLimitChange,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Ios26ActionRow(
                    title = "音声キャッシュをクリア",
                    detail = formatBytesReadable(cacheUsedBytes),
                    destructive = true,
                    showTopSeparator = true,
                    onClick = onClearAudioCache,
                )
            }
        }

        item(key = "storage_network", contentType = "group") {
            Ios26GroupedCard(header = "通信とオフライン保存") {
                Ios26ToggleRow(
                    title = "Wi-Fi のみストリーミング",
                    subtitle = "モバイル通信では保存済みの曲のみ再生",
                    checked = settings.wifiOnlyStreaming,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "wifi_only",
                    onCheckedChange = onWifiOnlyStreamingChange,
                )
                Ios26ToggleRow(
                    title = "Wi-Fi のみオフライン保存",
                    subtitle = "モバイル通信での新規保存を制限",
                    checked = settings.wifiOnlyDownload,
                    showTopSeparator = true,
                    onCheckedChange = onWifiOnlyDownloadChange,
                )
                Ios26ToggleRow(
                    title = "ジャケットをオフライン保存",
                    subtitle = "保存時にアートワーク画像もキャッシュ",
                    checked = settings.cacheArtworkOffline,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "offline_artwork",
                    onCheckedChange = onCacheArtworkOfflineChange,
                )
            }
        }

        item(key = "storage_history_limits", contentType = "group") {
            Ios26GroupedCard(header = "履歴の保持件数") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (highlightedItemId == "history_limits") accent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "再生履歴の最大件数",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = playHistoryItems,
                        selected = settings.maxPlayHistoryCount,
                        onSelected = onMaxPlayHistoryChange,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "検索履歴の最大件数",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = searchHistoryItems,
                        selected = settings.maxSearchHistoryCount,
                        onSelected = onMaxSearchHistoryChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item(key = "storage_library_actions", contentType = "group") {
            Ios26GroupedCard(header = "ライブラリ管理") {
                Ios26NavigationRow(
                    title = "ローカル音声ファイルを取込",
                    subtitle = "MP3 / M4A / FLAC / OGG / WAV を読み込み",
                    icon = Heroicons.Outline.ArrowUpTray,
                    iconColor = Ios26Palette.IconBlue,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "local_import_hidden",
                    onClick = onRequestLocalImport,
                )
                Ios26NavigationRow(
                    title = "非表示曲の管理",
                    detail = "${stats.hiddenCount} 曲",
                    icon = Heroicons.Outline.EyeSlash,
                    iconColor = Ios26Palette.IconOrange,
                    showTopSeparator = true,
                    onClick = onOpenHiddenTracks,
                )
                Ios26ActionRow(
                    title = "再生履歴を消去",
                    detail = "${stats.recentCount} 件",
                    destructive = true,
                    onClick = onRequestClearPlayHistory,
                )
                Ios26ActionRow(
                    title = "検索履歴を消去",
                    destructive = true,
                    onClick = onRequestClearSearchHistory,
                )
                Ios26ActionRow(
                    title = "再生回数カウントをリセット",
                    detail = "${stats.totalPlayCount} 回",
                    destructive = true,
                    onClick = onRequestResetPlayCounts,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. Search & Music Sources Page
// ---------------------------------------------------------------------------

@Composable
internal fun SearchSourcesPage(
    settings: AppSettings,
    instancesCache: YouTubeInstancesCache?,
    refreshingInstances: Boolean,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onDefaultSourceChange: (SearchSource) -> Unit,
    onYouTubePreferredClientChange: (YouTubeClientPreference) -> Unit,
    onYouTubeAutoRotateChange: (Boolean) -> Unit,
    onRefreshPipedInvidious: () -> Unit,
    onEditYouTubeApiKey: () -> Unit,
    onEditJamendoClientId: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onlineSources = listOf(
        SearchSource.YOUTUBE to "YouTube",
        SearchSource.AUDIUS to "Audius",
        SearchSource.ITUNES to "iTunes",
        SearchSource.INTERNET_ARCHIVE to "Internet Archive",
        SearchSource.WIKIMEDIA_COMMONS to "Wikimedia Commons",
        SearchSource.JAMENDO to "Jamendo",
    )

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "sources_default", contentType = "group") {
            Ios26GroupedCard(header = "デフォルト検索ソース") {
                onlineSources.forEachIndexed { idx, (source, label) ->
                    Ios26ChoiceRow(
                        title = label,
                        selected = settings.defaultSearchSource == source,
                        showTopSeparator = idx > 0,
                        onClick = { onDefaultSourceChange(source) },
                    )
                }
            }
        }

        item(key = "sources_youtube_hybrid", contentType = "group") {
            Ios26GroupedCard(
                header = "YouTube 再生クライアント",
                footer = "通常は「自動」と自動ローテーション ON を推奨します。",
            ) {
                Ios26ToggleRow(
                    title = "クライアント自動ローテーション",
                    subtitle = "エラー時に別クライアントへ自動切替",
                    checked = settings.youtubeAutoRotateClients,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "youtube_hybrid",
                    onCheckedChange = onYouTubeAutoRotateChange,
                )
                YouTubeClientPreference.entries.forEach { pref ->
                    Ios26ChoiceRow(
                        title = pref.labelJa,
                        selected = settings.youtubePreferredClient == pref,
                        showTopSeparator = true,
                        onClick = { onYouTubePreferredClientChange(pref) },
                    )
                }
            }
        }

        item(key = "sources_piped_servers", contentType = "group") {
            val serverSummary = if (instancesCache != null) {
                "Piped ${instancesCache.piped.size}件 · Invidious ${instancesCache.invidious.size}件"
            } else {
                "内蔵フォールバック使用中"
            }
            Ios26GroupedCard(
                header = "公開サーバー一覧",
                footer = "最終更新: ${formatEpochTimestamp(instancesCache?.fetchedAtMs ?: 0L)}",
            ) {
                Ios26ValueInfoRow(
                    title = "登録済みサーバー",
                    value = serverSummary,
                    showTopSeparator = false,
                )
                Ios26ActionRow(
                    title = if (refreshingInstances) "取得中…" else "サーバー一覧を更新",
                    accentTitle = true,
                    enabled = !refreshingInstances,
                    showTopSeparator = true,
                    onClick = onRefreshPipedInvidious,
                )
            }
        }

        item(key = "sources_api_keys", contentType = "group") {
            Ios26GroupedCard(
                header = "API キー管理",
                footer = "API キーは端末内にのみ保存され、バックアップには含まれません。",
            ) {
                Ios26NavigationRow(
                    title = "YouTube Data API v3 キー",
                    detail = if (settings.youtubeApiKey.isNotBlank()) "設定済み" else "未設定",
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "api_keys",
                    onClick = onEditYouTubeApiKey,
                )
                Ios26NavigationRow(
                    title = "Jamendo client_id",
                    detail = if (settings.jamendoClientId.isNotBlank()) "設定済み" else "未設定",
                    showTopSeparator = true,
                    onClick = onEditJamendoClientId,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. Backup & Diagnostics Pages
// ---------------------------------------------------------------------------

@Composable
internal fun BackupDataPage(
    logCount: Int,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRequestResetSettings: () -> Unit,
    onOpenDiagnosticsLog: () -> Unit,
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "backup_json_card", contentType = "group") {
            Ios26GroupedCard(
                header = "バックアップと復元",
                footer = "Web 版と互換性のある JSON 形式で保存します。API キーは出力されません。",
            ) {
                Ios26NavigationRow(
                    title = "バックアップを書き出す",
                    icon = Heroicons.Outline.ArrowUpOnSquare,
                    iconColor = Ios26Palette.IconGreen,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "backup_json",
                    onClick = onExportBackup,
                )
                Ios26NavigationRow(
                    title = "バックアップから復元",
                    icon = LiquidMusicIcons.Download,
                    iconColor = Ios26Palette.IconBlue,
                    showTopSeparator = true,
                    onClick = onImportBackup,
                )
            }
        }

        item(key = "backup_diagnostics", contentType = "group") {
            Ios26GroupedCard(header = "診断") {
                Ios26NavigationRow(
                    title = "診断ログ",
                    detail = "${logCount} 件",
                    icon = Heroicons.Outline.InformationCircle,
                    iconColor = Ios26Palette.IconIndigo,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "diagnostics_log",
                    onClick = onOpenDiagnosticsLog,
                )
            }
        }

        item(key = "backup_reset", contentType = "group") {
            Ios26GroupedCard(
                header = "リセット",
                footer = "設定のみを初期値に戻します（曲・API キーは保持）。",
            ) {
                Ios26ActionRow(
                    title = "設定をリセット",
                    destructive = true,
                    showTopSeparator = false,
                    onClick = onRequestResetSettings,
                )
            }
        }
    }
}

@Composable
internal fun DiagnosticsLogPage(
    entries: List<LogEntry>,
    contentPadding: PaddingValues,
    onCopyAll: () -> Unit,
    onClearAll: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val formattedLines = remember(entries) { entries.asReversed().map { it.format() } }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "diag_actions", contentType = "group") {
            Ios26GroupedCard {
                Ios26ActionRow(
                    title = "診断ログをすべてコピー (${entries.size} 件)",
                    accentTitle = true,
                    enabled = entries.isNotEmpty(),
                    showTopSeparator = false,
                    onClick = onCopyAll,
                )
                Ios26ActionRow(
                    title = "診断ログを消去",
                    destructive = true,
                    enabled = entries.isNotEmpty(),
                    showTopSeparator = true,
                    onClick = onClearAll,
                )
            }
        }

        item(key = "diag_body", contentType = "log_body") {
            Ios26GroupedCard(header = "最新ログ（最大 300 件・新しい順）") {
                if (formattedLines.isEmpty()) {
                    Text(
                        text = "記録された診断ログはまだありません。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(18.dp),
                    )
                } else {
                    Text(
                        text = formattedLines.joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.content,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 7. Notifications & System (App Shortcuts + Battery) Page
// ---------------------------------------------------------------------------

@Composable
internal fun NotificationsSystemPage(
    settings: AppSettings,
    notificationGranted: Boolean,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onRequestNotificationPermission: () -> Unit,
    onDynamicShortcutsChange: (Boolean) -> Unit,
    onSyncShortcutsNow: () -> Unit,
) {
    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    val ignoringBatteryOpt = remember(powerManager, context) {
        runCatching { powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false)
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "sys_notifications", contentType = "group") {
            Ios26GroupedCard(
                header = "通知",
                footer = "ロック画面や通知シェードのメディア操作に必要です。",
            ) {
                Ios26ValueInfoRow(
                    title = "通知の許可状態",
                    value = if (notificationGranted) "許可済み" else "未許可",
                    showTopSeparator = false,
                )
                if (!notificationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Ios26ActionRow(
                        title = "通知権限をリクエスト",
                        accentTitle = true,
                        showTopSeparator = true,
                        onClick = onRequestNotificationPermission,
                    )
                }
                Ios26NavigationRow(
                    title = "Android の通知設定を開く",
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "notifications_permission",
                    onClick = { openAppNotificationSettings(context) },
                )
            }
        }

        item(key = "sys_shortcuts", contentType = "group") {
            Ios26GroupedCard(
                header = "ホーム画面ショートカット",
                footer = "アプリアイコン長押しで各画面へすぐ移動できます。",
            ) {
                Ios26ValueInfoRow("静的ショートカット", "検索 / ライブラリ / お気に入り / 最近再生", showTopSeparator = false)
                Ios26ToggleRow(
                    title = "動的ショートカット",
                    subtitle = "マイステーションとピン留め項目を自動登録",
                    checked = settings.dynamicShortcutsEnabled,
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "app_shortcuts",
                    onCheckedChange = onDynamicShortcutsChange,
                )
                Ios26ActionRow(
                    title = "ショートカットを同期",
                    accentTitle = true,
                    enabled = settings.dynamicShortcutsEnabled,
                    showTopSeparator = true,
                    onClick = onSyncShortcutsNow,
                )
            }
        }

        item(key = "sys_battery", contentType = "group") {
            Ios26GroupedCard(
                header = "バックグラウンド再生",
                footer = "再生が途切れる場合は電池設定を「制限なし」にしてください。",
            ) {
                Ios26ValueInfoRow(
                    title = "電池最適化",
                    value = if (ignoringBatteryOpt) "制限なし" else "標準",
                    showTopSeparator = false,
                )
                Ios26NavigationRow(
                    title = "アプリの電池設定を開く",
                    showTopSeparator = true,
                    highlighted = highlightedItemId == "battery_optimization",
                    onClick = { openBatteryOrAppDetailsSettings(context) },
                )
            }
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        openBatteryOrAppDetailsSettings(context)
    }
}

private fun openBatteryOrAppDetailsSettings(context: Context) {
    val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(batteryIntent) }.onFailure {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(details) }
    }
}

// ---------------------------------------------------------------------------
// 8. Updates & About + Licenses Pages
// ---------------------------------------------------------------------------

@Composable
internal fun UpdatesAboutPage(
    settings: AppSettings,
    checkingUpdate: Boolean,
    updateResult: UpdateCheckResult?,
    downloadProgress: UpdateDownloadProgress?,
    downloadingApk: Boolean,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    onAutoUpdateChange: (Boolean) -> Unit,
    onUpdateFrequencyChange: (UpdateCheckFrequency) -> Unit,
    onCheckNow: () -> Unit,
    onDownloadAndInstall: (GitHubReleaseInfo) -> Unit,
    onSkipVersion: (String) -> Unit,
    onClearSkippedVersion: () -> Unit,
    onOpenGitHubUrl: (String) -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary

    val freqItems = remember { UpdateCheckFrequency.entries.map { it to it.labelJa } }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "updates_github", contentType = "group") {
            Ios26GroupedCard(
                header = "ソフトウェアアップデート",
                footer = "最終確認: ${formatEpochTimestamp(settings.lastUpdateCheckEpochMs)}",
            ) {
                Ios26ToggleRow(
                    title = "自動アップデート確認",
                    checked = settings.autoUpdateCheckEnabled,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "github_updates",
                    onCheckedChange = onAutoUpdateChange,
                )

                Ios26RowSeparator(indentStart = 16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "確認頻度",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = colors.content,
                    )
                    LiquidMusicSegments(
                        items = freqItems,
                        selected = settings.updateCheckFrequency,
                        onSelected = onUpdateFrequencyChange,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Ios26ActionRow(
                    title = if (checkingUpdate) "確認中…" else "今すぐ確認",
                    accentTitle = true,
                    enabled = !checkingUpdate && !downloadingApk,
                    showTopSeparator = true,
                    onClick = onCheckNow,
                )

                if (settings.skippedUpdateVersion.isNotBlank()) {
                    Ios26ActionRow(
                        title = "スキップ解除 (${settings.skippedUpdateVersion})",
                        showTopSeparator = true,
                        onClick = onClearSkippedVersion,
                    )
                }
            }
        }

        if (updateResult != null) {
            item(key = "updates_result_card", contentType = "group") {
                Ios26GroupedCard(header = "確認結果") {
                    when (updateResult) {
                        is UpdateCheckResult.UpToDate -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "最新バージョンです",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Ios26Palette.IconGreen,
                                )
                                Text(
                                    text = "現在: ${updateResult.currentVersion} · 最新タグ: ${updateResult.latestTag}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryContent,
                                )
                            }
                        }

                        is UpdateCheckResult.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "確認できませんでした",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = updateResult.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryContent,
                                )
                            }
                        }

                        is UpdateCheckResult.UpdateAvailable -> {
                            val rel = updateResult.release
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "新しいバージョン ${rel.tagName} が利用可能です",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                )
                                if (rel.body.isNotBlank()) {
                                    Text(
                                        text = rel.body,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = colors.content,
                                        maxLines = 12,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (downloadingApk && downloadProgress != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        LinearProgressIndicator(
                                            progress = { downloadProgress.fraction },
                                            color = accent,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            text = "ダウンロード中… ${(downloadProgress.fraction * 100f).roundToInt()}% (${formatBytesReadable(downloadProgress.bytesDownloaded)})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.secondaryContent,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (rel.apkAsset != null) {
                                        LiquidButton(
                                            title = if (downloadingApk) "ダウンロード中…" else "APK をダウンロード",
                                            onClick = { onDownloadAndInstall(rel) },
                                            enabled = !downloadingApk,
                                            style = ButtonStyle.Prominent,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    LiquidButton(
                                        title = "GitHub で開く",
                                        onClick = { onOpenGitHubUrl(rel.htmlUrl) },
                                        style = ButtonStyle.Regular,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Ios26ActionRow(
                                    title = "このバージョンをスキップ",
                                    showTopSeparator = true,
                                    onClick = { onSkipVersion(rel.tagName) },
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "about_version_info", contentType = "group") {
            Ios26GroupedCard(header = "バージョン情報") {
                Ios26ValueInfoRow("アプリ名", "LiquidMusic", showTopSeparator = false)
                Ios26ValueInfoRow("バージョン", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                Ios26ValueInfoRow("パッケージ ID", BuildConfig.APPLICATION_ID)
                Ios26ValueInfoRow("対応 ABI", "arm64-v8a")
                Ios26ValueInfoRow("Android API", "API ${Build.VERSION.SDK_INT}")
                Ios26NavigationRow(
                    title = "GitHub リリースページ",
                    showTopSeparator = true,
                    onClick = { onOpenGitHubUrl(GitHubReleaseUpdater.DEFAULT_RELEASES_WEB_URL) },
                )
            }
        }

        item(key = "about_licenses", contentType = "group") {
            Ios26GroupedCard(header = "ライセンス") {
                Ios26NavigationRow(
                    title = "オープンソースライセンス",
                    subtitle = "GPL-3.0 / Apache-2.0 / MIT",
                    icon = Heroicons.Outline.InformationCircle,
                    iconColor = Ios26Palette.IconGray,
                    showTopSeparator = false,
                    highlighted = highlightedItemId == "licenses",
                    onClick = onOpenLicenses,
                )
            }
        }
    }
}

@Composable
internal fun LicensesPage(
    contentPadding: PaddingValues,
    onCopiedNotice: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val noticesText by produceState(initialValue = "読み込み中…") {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("notices/THIRD_PARTY_NOTICES.md")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            }.getOrElse { "THIRD_PARTY_NOTICES.md の読み込みに失敗しました: ${it.message}" }
        }
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "lic_summary", contentType = "group") {
            Ios26GroupedCard(header = "主要ライセンス概要") {
                Ios26ValueInfoRow("アプリ配布ライセンス", "GPL-3.0-or-later 互換", showTopSeparator = false)
                Ios26ValueInfoRow("LiquidDroid / Glasmio / Media3", "Apache-2.0")
                Ios26ValueInfoRow("AndroidX / OkHttp / Coroutines", "Apache-2.0")
                Ios26ValueInfoRow("NewPipeExtractor", "GPL-3.0-or-later")
                Ios26ValueInfoRow("Heroicons v2.2.0 / jsoup", "MIT")
                Ios26ValueInfoRow("Mozilla Rhino", "MPL-2.0")
                Ios26ActionRow(
                    title = "THIRD_PARTY_NOTICES 全文をコピー",
                    accentTitle = true,
                    showTopSeparator = true,
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("THIRD_PARTY_NOTICES", noticesText))
                        onCopiedNotice()
                    },
                )
            }
        }

        item(key = "lic_full_text", contentType = "notice_body") {
            Ios26GroupedCard(header = "THIRD_PARTY_NOTICES.md") {
                Text(
                    text = noticesText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    ),
                    color = colors.content,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }
        }
    }
}
