package com.amiami.liquidmusic.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import dev.liquiddroid.compose.GlassAlertButton
import dev.liquiddroid.compose.GlassAlertRole
import dev.liquiddroid.compose.LiquidAlert
import dev.liquiddroid.compose.LiquidSheet
import dev.liquiddroid.compose.material3.SnackbarHost
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow

@Composable
fun LiquidConfirmDialog(
    visible: Boolean,
    title: String,
    message: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelLabel: String = "キャンセル",
    destructive: Boolean = false,
) {
    LiquidAlert(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        buttons = listOf(
            GlassAlertButton(
                label = cancelLabel,
                onClick = onDismiss,
                role = GlassAlertRole.Cancel,
            ),
            GlassAlertButton(
                label = confirmLabel,
                onClick = onConfirm,
                role = if (destructive) GlassAlertRole.Destructive else GlassAlertRole.Default,
            ),
        ),
    )
}

@Composable
fun LiquidInputDialog(
    visible: Boolean,
    title: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initialValue: String = "",
    message: String? = null,
    confirmLabel: String = "OK",
    cancelLabel: String = "キャンセル",
    allowEmpty: Boolean = false,
) {
    var fieldValue by remember(visible, initialValue) {
        mutableStateOf(TextFieldValue(initialValue))
    }
    LaunchedEffect(visible, initialValue) {
        if (visible) {
            fieldValue = TextFieldValue(initialValue)
        }
    }
    val trimmed = fieldValue.text.trim()
    val canSubmit = allowEmpty || trimmed.isNotEmpty()

    LiquidAlert(
        visible = visible,
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        buttons = listOf(
            GlassAlertButton(
                label = cancelLabel,
                onClick = onDismiss,
                role = GlassAlertRole.Cancel,
            ),
            GlassAlertButton(
                label = confirmLabel,
                enabled = canSubmit,
                onClick = { onConfirm(trimmed) },
                role = GlassAlertRole.Default,
            ),
        ),
    ) {
        GlasmioAlertFieldGroup {
            GlasmioAlertTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                placeholder = placeholder,
                singleLine = true,
            )
        }
    }
}

@Composable
fun TrackInfoSheet(
    track: Track?,
    onDismiss: () -> Unit,
) {
    var lastTrack by remember { mutableStateOf<Track?>(null) }
    if (track != null) lastTrack = track
    val shown = track ?: lastTrack

    LiquidSheet(
        visible = track != null,
        onDismissRequest = onDismiss,
        fitContent = true,
        title = "曲の情報",
    ) {
        if (shown != null) {
            val colors = LocalGlassColors.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TrackArtwork(
                        track = shown,
                        modifier = Modifier.size(64.dp),
                        cornerRadius = 12.dp,
                        iconSize = 26.dp,
                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = shown.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.content,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = shown.artist.ifBlank { "LiquidMusic" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                GlasmioGroupedList {
                    GlasmioListRow(
                        title = "アルバム",
                        detail = shown.album.ifBlank { "—" },
                        showTopSeparator = false,
                        showDisclosure = false,
                    )
                    val duration = formatDurationMs(shown.durationMs)
                    if (duration.isNotEmpty()) {
                        GlasmioListRow(
                            title = "長さ",
                            detail = duration,
                            showDisclosure = false,
                        )
                    }
                    GlasmioListRow(
                        title = "配信元",
                        detail = sourceDisplayName(shown.source),
                        showDisclosure = false,
                    )
                    val storage = when {
                        shown.isDownloaded || shown.isLocal -> {
                            val mb = shown.fileSizeBytes?.let { " (%.1f MB)".format(it / 1_048_576.0) }.orEmpty()
                            "端末内$mb"
                        }
                        else -> "ストリーミング"
                    }
                    GlasmioListRow(
                        title = "保存先",
                        detail = storage,
                        showDisclosure = false,
                    )
                }
            }
        }
    }
}

@Composable
fun AddExternalUrlDialog(
    visible: Boolean,
    onConfirm: (url: String, title: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var urlValue by remember(visible) { mutableStateOf(TextFieldValue("")) }
    var titleValue by remember(visible) { mutableStateOf(TextFieldValue("")) }
    LaunchedEffect(visible) {
        if (visible) {
            urlValue = TextFieldValue("")
            titleValue = TextFieldValue("")
        }
    }
    val trimmedUrl = urlValue.text.trim()
    val validUrl = trimmedUrl.startsWith("http://", ignoreCase = true) ||
        trimmedUrl.startsWith("https://", ignoreCase = true)

    LiquidAlert(
        visible = visible,
        onDismissRequest = onDismiss,
        title = "URL から追加",
        message = "直接再生できる音声ファイル（mp3 / m4a / flac / ogg など）の URL を入力してください。",
        buttons = listOf(
            GlassAlertButton(
                label = "キャンセル",
                onClick = onDismiss,
                role = GlassAlertRole.Cancel,
            ),
            GlassAlertButton(
                label = "追加",
                enabled = validUrl,
                onClick = { onConfirm(trimmedUrl, titleValue.text.trim()) },
                role = GlassAlertRole.Default,
            ),
        ),
    ) {
        GlasmioAlertFieldGroup {
            GlasmioAlertTextField(
                value = urlValue,
                onValueChange = { urlValue = it },
                placeholder = "https://example.com/audio.mp3",
                singleLine = true,
            )
            GlasmioAlertTextField(
                value = titleValue,
                onValueChange = { titleValue = it },
                placeholder = "タイトル（任意）",
                singleLine = true,
            )
        }
    }
}

@Composable
fun HiddenTracksSheet(
    visible: Boolean,
    tracks: List<Track>,
    onRestore: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    LiquidSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        fitContent = true,
        title = "非表示・おすすめを減らした曲",
    ) {
        val colors = LocalGlassColors.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tracks.isEmpty()) {
                Text(
                    text = "非表示の曲はありません。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryContent,
                )
            } else {
                tracks.forEach { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TrackArtwork(
                            track = track,
                            modifier = Modifier.size(42.dp),
                            cornerRadius = 8.dp,
                            iconSize = 18.dp,
                            sizeTier = ArtworkSizeTier.THUMBNAIL,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist.ifBlank { "LiquidMusic" },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { onRestore(track) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "元に戻す",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LiquidToastHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    )
}

private fun sourceDisplayName(source: AudioSource): String = when (source) {
    AudioSource.YOUTUBE -> "YouTube"
    AudioSource.AUDIUS -> "Audius"
    AudioSource.ITUNES -> "iTunes (30秒)"
    AudioSource.INTERNET_ARCHIVE -> "Internet Archive"
    AudioSource.WIKIMEDIA_COMMONS -> "Wikimedia Commons"
    AudioSource.JAMENDO -> "Jamendo"
    AudioSource.UPLOAD -> "端末内ファイル"
    AudioSource.URL -> "外部URL / デモ"
}
