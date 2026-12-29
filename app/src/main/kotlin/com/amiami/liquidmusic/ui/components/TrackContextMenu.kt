package com.amiami.liquidmusic.ui.components

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.domain.model.Track
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem

import java.util.Locale
import kotlin.math.abs

/**
 * Shared formatter for synced-lyrics timing offset labels inside `TrackContextMenu` and
 * `LyricOffsetOverlay`.
 */
object LyricOffsetFormatter {
    fun formatOffsetLabel(offsetSec: Double): String =
        if (abs(offsetSec) < 0.05) {
            "±0.0秒"
        } else {
            String.format(Locale.US, "%+.1f秒", offsetSec)
        }

    fun formatMenuSubtitle(offsetSec: Double): String =
        "現在: ${formatOffsetLabel(offsetSec)}"
}

@Immutable
data class TrackMenuRequest(
    val track: Track,
    val anchorBounds: Rect,
    val playlistId: String? = null,
)

/**
 * Cascading Liquid Glass track context menu wired to favorite, share, queue, playlists,
 * offline download/removal, hide/dislike, artist/album navigation, song info, and library
 * add/remove actions.
 */
@Composable
fun TrackContextMenuHost(
    request: TrackMenuRequest?,
    isFavorite: Boolean,
    isInLibrary: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isDisliked: Boolean,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onPlayLast: (Track) -> Unit,
    onAddToPlaylist: (playlistId: String, track: Track) -> Unit,
    onRemoveFromPlaylist: (playlistId: String, track: Track) -> Unit,
    onRequestNewPlaylist: (Track) -> Unit,
    onGoToArtist: (Track) -> Unit,
    onGoToAlbum: (Track) -> Unit,
    onShowInfo: (Track) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveDownload: (Track) -> Unit,
    onToggleDisliked: (Track) -> Unit,
    onAddToLibrary: (Track) -> Unit,
    onRemoveFromLibrary: (Track) -> Unit,
    showLyricsAction: Boolean = false,
    isLyricsVisible: Boolean = false,
    onShowLyrics: (() -> Unit)? = null,
    showLyricTimingAction: Boolean = false,
    lyricOffsetSec: Double = 0.0,
    onOpenLyricTiming: (() -> Unit)? = null,
) {
    val active = request ?: return
    val context = LocalContext.current
    val track = active.track
    val canDownloadOffline = track.source != AudioSource.YOUTUBE &&
        !track.isLocal &&
        !track.streamUrl.isNullOrBlank() &&
        track.streamUrl.startsWith("http", ignoreCase = true)

    val headerActions = remember(track, isFavorite) {
        listOf(
            GlasmioCascadingMenuItem(
                title = if (isFavorite) "解除" else "お気に入り",
                systemName = if (isFavorite) "star.fill" else "star",
                checked = isFavorite,
                onClick = { onToggleFavorite(track) },
            ),
            GlasmioCascadingMenuItem(
                title = "共有",
                systemName = "square.and.arrow.up",
                onClick = {
                    val shareText = buildString {
                        append(track.title)
                        if (track.artist.isNotBlank()) append(" - ${track.artist}")
                        track.streamUrl?.takeIf { it.startsWith("http") }?.let {
                            append('\n')
                            append(it)
                        }
                    }
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, track.title)
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(intent, "共有"))
                    }
                },
            ),
        )
    }

    val playlistChildren = remember(playlists, track) {
        playlists.filter { !it.isFolder }.map { playlist ->
            GlasmioCascadingMenuItem(
                title = playlist.name,
                systemName = "music.note.list",
                onClick = { onAddToPlaylist(playlist.id, track) },
            )
        } + GlasmioCascadingMenuItem(
            title = "新規プレイリスト…",
            systemName = "plus",
            separatorBefore = playlists.any { !it.isFolder },
            onClick = { onRequestNewPlaylist(track) },
        )
    }

    val menuItems = remember(
        track,
        isInLibrary,
        isDownloaded,
        isDownloading,
        canDownloadOffline,
        isDisliked,
        active.playlistId,
        playlistChildren,
        showLyricsAction,
        isLyricsVisible,
        showLyricTimingAction,
        lyricOffsetSec,
    ) {
        buildList {
            // Group 1: Playlist & Queue
            add(
                GlasmioCascadingMenuItem(
                    title = "プレイリストに追加",
                    systemName = "text.badge.plus",
                    children = playlistChildren,
                ),
            )
            add(
                GlasmioCascadingMenuItem(
                    title = "次に再生",
                    systemName = "play.next",
                    onClick = { onPlayNext(track) },
                ),
            )
            add(
                GlasmioCascadingMenuItem(
                    title = "最後に再生",
                    systemName = "play.last",
                    onClick = { onPlayLast(track) },
                ),
            )

            // Group 2: Album / Artist navigation (with 2nd-line subtitles), Lyrics, Info
            val hasAlbum = track.album.isNotBlank() || !track.collectionId.isNullOrBlank()
            if (hasAlbum) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "アルバムへ移動",
                        subtitle = track.album.takeIf { it.isNotBlank() },
                        systemName = "music.square",
                        separatorBefore = true,
                        onClick = { onGoToAlbum(track) },
                    ),
                )
            }
            add(
                GlasmioCascadingMenuItem(
                    title = "アーティストへ移動",
                    subtitle = track.artist.takeIf { it.isNotBlank() },
                    systemName = "mic",
                    separatorBefore = !hasAlbum,
                    onClick = { onGoToArtist(track) },
                ),
            )
            if (showLyricsAction && onShowLyrics != null) {
                add(
                    GlasmioCascadingMenuItem(
                        title = if (isLyricsVisible) "歌詞を閉じる" else "歌詞をすべて表示",
                        systemName = "quote.bubble",
                        onClick = onShowLyrics,
                    ),
                )
            }
            if (showLyricTimingAction && onOpenLyricTiming != null) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "歌詞タイミング補正",
                        subtitle = LyricOffsetFormatter.formatMenuSubtitle(lyricOffsetSec),
                        systemName = "clock",
                        onClick = onOpenLyricTiming,
                    ),
                )
            }
            add(
                GlasmioCascadingMenuItem(
                    title = "情報を見る",
                    systemName = "info.circle",
                    onClick = { onShowInfo(track) },
                ),
            )

            // Group 3: Preference / Hide
            add(
                GlasmioCascadingMenuItem(
                    title = if (isDisliked) "非表示を解除" else "おすすめを減らす",
                    systemName = if (isDisliked) "checkmark" else "hand.thumbsdown",
                    separatorBefore = true,
                    onClick = { onToggleDisliked(track) },
                ),
            )

            // Group 4: Download & Removal
            var needsGroup4Separator = true
            if (isDownloaded) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "ダウンロードしたものを削除",
                        systemName = "xmark.circle",
                        destructive = false,
                        separatorBefore = true,
                        onClick = { onRemoveDownload(track) },
                    ),
                )
                needsGroup4Separator = false
            } else if (isDownloading) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "ダウンロード中…",
                        systemName = "arrow.down.circle",
                        enabled = false,
                        separatorBefore = true,
                        onClick = {},
                    ),
                )
                needsGroup4Separator = false
            } else if (canDownloadOffline) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "オフライン保存",
                        systemName = "arrow.down.circle",
                        separatorBefore = true,
                        onClick = { onDownloadOffline(track) },
                    ),
                )
                needsGroup4Separator = false
            }
            if (!active.playlistId.isNullOrBlank()) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "このプレイリストから削除",
                        systemName = "trash",
                        destructive = true,
                        separatorBefore = needsGroup4Separator,
                        onClick = { onRemoveFromPlaylist(active.playlistId, track) },
                    ),
                )
                needsGroup4Separator = false
            }
            if (isInLibrary) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "ライブラリから削除",
                        systemName = "trash",
                        destructive = true,
                        separatorBefore = needsGroup4Separator,
                        onClick = { onRemoveFromLibrary(track) },
                    ),
                )
            } else {
                add(
                    GlasmioCascadingMenuItem(
                        title = "ライブラリに追加",
                        systemName = "plus",
                        separatorBefore = needsGroup4Separator,
                        onClick = { onAddToLibrary(track) },
                    ),
                )
            }
        }
    }

    GlasmioCascadingMenu(
        anchorBounds = active.anchorBounds,
        items = menuItems,
        headerActions = headerActions,
        title = track.title,
        expandedDescription = "展開済み",
        collapsedDescription = "折りたたまれました",
        onDismiss = onDismiss,
        backdrop = LocalBlurBackdrop.current,
        useAccentIcons = false,
    )
}
