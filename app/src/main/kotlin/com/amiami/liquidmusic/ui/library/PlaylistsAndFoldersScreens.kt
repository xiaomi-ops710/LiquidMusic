package com.amiami.liquidmusic.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.data.download.DownloadProgress
import com.amiami.liquidmusic.domain.model.PinItem
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.components.TrackRow
import com.amiami.liquidmusic.ui.discovery.DiscoveryLargeTitle
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem

@Immutable
data class PlaylistMenuRequest(
    val playlist: Playlist,
    val anchorBounds: Rect,
)

/**
 * All playlists & folders grid (`LiquidMusicRoute.Playlists`).
 */
@Composable
fun PlaylistsScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    playlists: List<Playlist>,
    libraryTracks: List<Track>,
    favoriteCount: Int,
    onNavigate: (LiquidMusicRoute) -> Unit,
    onRequestCreatePlaylist: () -> Unit,
    onRequestCreateFolder: () -> Unit,
    onOpenPlaylistMenu: (PlaylistMenuRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackById = remember(libraryTracks) { libraryTracks.associateBy { it.id } }
    val rootItems = remember(playlists) { playlists.filter { it.parentFolderId == null } }

    // First tile is always Favorites, followed by root folders & playlists in a 2-column grid.
    val gridEntries = remember(rootItems, favoriteCount) {
        buildList<Playlist?> {
            add(null) // null represents Favorites tile
            addAll(rootItems)
        }.chunked(2)
    }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "pls_title") {
            DiscoveryLargeTitle(title = "すべてのプレイリスト", collapseProgress = collapseProgress)
        }

        item(key = "pls_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryActionButton(
                    label = "新規プレイリスト",
                    icon = Heroicons.Outline.Plus,
                    style = ButtonStyle.Prominent,
                    onClick = onRequestCreatePlaylist,
                    modifier = Modifier.weight(1f),
                )
                LibraryActionButton(
                    label = "新規フォルダ",
                    icon = Heroicons.Outline.FolderPlus,
                    style = ButtonStyle.Regular,
                    onClick = onRequestCreateFolder,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        itemsIndexed(gridEntries, key = { idx, _ -> "pls_row_$idx" }) { _, pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { entry ->
                    if (entry == null) {
                        FavoritesGridTile(
                            favoriteCount = favoriteCount,
                            onClick = { onNavigate(LiquidMusicRoute.Favorites) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        val plTracks = remember(entry.trackIds, trackById) {
                            entry.trackIds.mapNotNull { trackById[it] }
                        }
                        val childCount = remember(playlists, entry.id) {
                            playlists.count { it.parentFolderId == entry.id }
                        }
                        PlaylistGridTile(
                            playlist = entry,
                            tracks = plTracks,
                            subtitle = if (entry.isFolder) "$childCount プレイリスト" else "${plTracks.size} 曲",
                            onClick = {
                                val target = if (entry.isFolder) {
                                    LiquidMusicRoute.FolderDetail(entry.id)
                                } else {
                                    LiquidMusicRoute.PlaylistDetail(entry.id)
                                }
                                onNavigate(target)
                            },
                            onOpenMenu = { bounds -> onOpenPlaylistMenu(PlaylistMenuRequest(entry, bounds)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Folder detail screen (`LiquidMusicRoute.FolderDetail`).
 */
@Composable
fun FolderDetailScreen(
    folderId: String,
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    playlists: List<Playlist>,
    libraryTracks: List<Track>,
    isPinned: Boolean,
    onNavigate: (LiquidMusicRoute) -> Unit,
    onRequestCreatePlaylistInFolder: (folderId: String) -> Unit,
    onOpenPlaylistMenu: (PlaylistMenuRequest) -> Unit,
    onTogglePin: (Playlist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val folder = playlists.firstOrNull { it.id == folderId && it.isFolder }
    if (folder == null) {
        GlasmioContentUnavailableView(
            configuration = GlasmioContentUnavailableConfiguration.empty(
                text = "フォルダが見つかりません",
                secondaryText = "削除された可能性があります。",
                systemName = "folder",
            ),
            modifier = modifier
                .fillMaxSize()
                .padding(top = contentPadding.calculateTopPadding() + 48.dp),
        )
        return
    }

    val trackById = remember(libraryTracks) { libraryTracks.associateBy { it.id } }
    val children = remember(playlists, folderId) { playlists.filter { it.parentFolderId == folderId } }
    val rows = remember(children) { children.chunked(2) }
    var menuBounds by remember { mutableStateOf<Rect?>(null) }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "fo_title") {
            DiscoveryLargeTitle(title = folder.name, collapseProgress = collapseProgress)
        }
        item(key = "fo_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryActionButton(
                    label = "プレイリスト作成",
                    icon = Heroicons.Outline.Plus,
                    style = ButtonStyle.Prominent,
                    onClick = { onRequestCreatePlaylistInFolder(folder.id) },
                    modifier = Modifier.weight(1f),
                )
                LibraryActionButton(
                    label = if (isPinned) "ピン解除" else "ピン留め",
                    icon = LiquidMusicIcons.Pin,
                    style = ButtonStyle.Regular,
                    onClick = { onTogglePin(folder) },
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.content.copy(alpha = 0.08f))
                        .onGloballyPositioned { menuBounds = it.boundsInWindow() }
                        .clickable(role = Role.Button, onClickLabel = "フォルダメニュー") {
                            menuBounds?.let { onOpenPlaylistMenu(PlaylistMenuRequest(folder, it)) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(Heroicons.Outline.EllipsisHorizontal),
                        contentDescription = "フォルダメニュー",
                        size = 20.dp,
                        tint = colors.content,
                    )
                }
            }
        }
        if (children.isEmpty()) {
            item(key = "fo_empty") {
                GlasmioContentUnavailableView(
                    configuration = GlasmioContentUnavailableConfiguration.empty(
                        text = "このフォルダは空です",
                        secondaryText = "プレイリストを作成するか、既存プレイリストをこのフォルダへ移動できます。",
                        systemName = "folder",
                    ),
                    modifier = Modifier.padding(top = 36.dp),
                )
            }
        } else {
            itemsIndexed(rows, key = { idx, _ -> "fo_row_$idx" }) { _, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { pl ->
                        val plTracks = remember(pl.trackIds, trackById) {
                            pl.trackIds.mapNotNull { trackById[it] }
                        }
                        PlaylistGridTile(
                            playlist = pl,
                            tracks = plTracks,
                            subtitle = "${plTracks.size} 曲",
                            onClick = { onNavigate(LiquidMusicRoute.PlaylistDetail(pl.id)) },
                            onOpenMenu = { bounds -> onOpenPlaylistMenu(PlaylistMenuRequest(pl, bounds)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * Playlist detail screen (`LiquidMusicRoute.PlaylistDetail`) with persistent track reordering
 * and item removal.
 */
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    listState: LazyListState,
    contentPadding: PaddingValues,
    playlists: List<Playlist>,
    libraryTracks: List<Track>,
    currentTrackId: String?,
    loadingTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    dislikedIds: Set<String>,
    activeDownloads: Map<String, DownloadProgress>,
    reduceMotion: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect, playlistId: String) -> Unit,
    onOpenPlaylistMenu: (PlaylistMenuRequest) -> Unit,
    onReorderTracks: (playlistId: String, orderedIds: List<String>) -> Unit,
    onRemoveTrack: (playlistId: String, trackId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val haptics = LocalHapticFeedback.current
    val playlist = playlists.firstOrNull { it.id == playlistId && !it.isFolder }
    if (playlist == null) {
        GlasmioContentUnavailableView(
            configuration = GlasmioContentUnavailableConfiguration.empty(
                text = "プレイリストが見つかりません",
                secondaryText = "削除された可能性があります。",
                systemName = "music.note.list",
            ),
            modifier = modifier
                .fillMaxSize()
                .padding(top = contentPadding.calculateTopPadding() + 48.dp),
        )
        return
    }

    val trackById = remember(libraryTracks) { libraryTracks.associateBy { it.id } }
    val tracks = remember(playlist.trackIds, trackById) {
        playlist.trackIds.mapNotNull { trackById[it] }
    }
    var editMode by rememberSaveable(playlistId) { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "pl_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PlaylistArtworkCollage(
                        tracks = tracks,
                        seed = playlist.name,
                        isFolder = false,
                        cornerRadius = 16.dp,
                        iconSize = 44.dp,
                        modifier = Modifier.size(116.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.content,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val folderName = playlist.parentFolderId?.let { fid ->
                            playlists.firstOrNull { it.id == fid }?.name
                        }
                        Text(
                            text = listOfNotNull(
                                "${tracks.size} 曲",
                                folderName?.let { "フォルダ: $it" },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            LibraryActionButton(
                                label = if (editMode) "完了" else "並び替え・編集",
                                icon = if (editMode) Heroicons.Outline.Check else Heroicons.Outline.ArrowsUpDown,
                                style = if (editMode) ButtonStyle.Prominent else ButtonStyle.Regular,
                                onClick = { editMode = !editMode },
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.content.copy(alpha = 0.08f))
                                    .onGloballyPositioned { menuAnchor = it.boundsInWindow() }
                                    .clickable(role = Role.Button, onClickLabel = "プレイリストメニュー") {
                                        menuAnchor?.let { onOpenPlaylistMenu(PlaylistMenuRequest(playlist, it)) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.EllipsisHorizontal),
                                    contentDescription = "プレイリストメニュー",
                                    size = 20.dp,
                                    tint = colors.content,
                                )
                            }
                        }
                    }
                }

                if (tracks.isNotEmpty() && !editMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LibraryActionButton(
                            label = "再生",
                            icon = Heroicons.Solid.Play,
                            style = ButtonStyle.Prominent,
                            onClick = { onPlayQueue(tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        LibraryActionButton(
                            label = "シャッフル",
                            icon = LiquidMusicIcons.Shuffle,
                            style = ButtonStyle.Regular,
                            onClick = { onPlayQueue(tracks.shuffled(), 0) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item(key = "pl_empty") {
                GlasmioContentUnavailableView(
                    configuration = GlasmioContentUnavailableConfiguration.empty(
                        text = "プレイリストに曲がありません",
                        secondaryText = "各曲の「⋯」メニューから「プレイリストに追加」を選んで追加できます。",
                        systemName = "music.note.list",
                    ),
                    modifier = Modifier.padding(top = 32.dp),
                )
            }
        } else if (editMode) {
            itemsIndexed(tracks, key = { _, tr -> "pledit_${playlist.id}_${tr.id}" }) { idx, track ->
                PlaylistEditTrackRow(
                    track = track,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < tracks.lastIndex,
                    showTopSeparator = idx > 0,
                    onMoveUp = {
                        val ids = tracks.map { it.id }.toMutableList()
                        val item = ids.removeAt(idx)
                        ids.add(idx - 1, item)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onReorderTracks(playlist.id, ids)
                    },
                    onMoveDown = {
                        val ids = tracks.map { it.id }.toMutableList()
                        val item = ids.removeAt(idx)
                        ids.add(idx + 1, item)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onReorderTracks(playlist.id, ids)
                    },
                    onRemove = {
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onRemoveTrack(playlist.id, track.id)
                    },
                )
            }
        } else {
            itemsIndexed(tracks, key = { idx, tr -> "plrow_${playlist.id}_${tr.id}_$idx" }) { idx, track ->
                TrackRow(
                    track = track,
                    isCurrent = track.id == currentTrackId,
                    isPlaying = isPlaying,
                    isFavorite = track.id in favoriteIds,
                    isDisliked = track.id in dislikedIds,
                    isLoading = track.id == loadingTrackId,
                    downloadProgress = activeDownloads[track.id],
                    reduceMotion = reduceMotion,
                    showTopSeparator = idx > 0,
                    onClick = { onPlayQueue(tracks, idx) },
                    onPlayNext = { onPlayNext(track) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds, playlist.id) },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
fun PlaylistContextMenuHost(
    request: PlaylistMenuRequest?,
    allPlaylists: List<Playlist>,
    pins: List<PinItem>,
    onDismiss: () -> Unit,
    onTogglePin: (Playlist) -> Unit,
    onRequestRename: (Playlist) -> Unit,
    onMoveToFolder: (playlistId: String, folderId: String?) -> Unit,
    onRequestDelete: (Playlist) -> Unit,
) {
    val active = request ?: return
    val target = active.playlist
    val routeKey = if (target.isFolder) "folder:${target.id}" else "pl:${target.id}"
    val isPinned = pins.any { it.route == routeKey }
    val folders = remember(allPlaylists, target.id) {
        allPlaylists.filter { it.isFolder && it.id != target.id }
    }

    val items = remember(target, isPinned, folders) {
        buildList {
            add(
                GlasmioCascadingMenuItem(
                    title = if (isPinned) "ピンを外す" else "ピン留め",
                    systemName = "pin",
                    onClick = { onTogglePin(target) },
                ),
            )
            add(
                GlasmioCascadingMenuItem(
                    title = "名前を変更",
                    systemName = "pencil",
                    onClick = { onRequestRename(target) },
                ),
            )
            if (!target.isFolder && folders.isNotEmpty()) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "フォルダへ移動",
                        systemName = "folder",
                        children = folders.map { folder ->
                            GlasmioCascadingMenuItem(
                                title = folder.name,
                                systemName = "folder",
                                checked = target.parentFolderId == folder.id,
                                onClick = { onMoveToFolder(target.id, folder.id) },
                            )
                        },
                    ),
                )
            }
            if (!target.isFolder && target.parentFolderId != null) {
                add(
                    GlasmioCascadingMenuItem(
                        title = "フォルダから出す",
                        systemName = "xmark",
                        onClick = { onMoveToFolder(target.id, null) },
                    ),
                )
            }
            add(
                GlasmioCascadingMenuItem(
                    title = "削除",
                    systemName = "trash",
                    destructive = true,
                    separatorBefore = true,
                    onClick = { onRequestDelete(target) },
                ),
            )
        }
    }

    GlasmioCascadingMenu(
        anchorBounds = active.anchorBounds,
        items = items,
        title = target.name,
        expandedDescription = "展開済み",
        collapsedDescription = "折りたたまれました",
        onDismiss = onDismiss,
        backdrop = LocalBlurBackdrop.current,
    )
}

@Composable
private fun FavoritesGridTile(
    favoriteCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FavoriteStarTileArtwork(
            cornerRadius = 14.dp,
            iconSize = 52.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Column {
            Text(
                text = "お気に入りの曲",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$favoriteCount 曲",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryContent,
                maxLines = 1,
            )
        }
    }
}

private class PlaylistTileCoordsRef {
    var coordinates: LayoutCoordinates? = null
    fun boundsOrNull(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInWindow()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistGridTile(
    playlist: Playlist,
    tracks: List<Track>,
    subtitle: String,
    onClick: () -> Unit,
    onOpenMenu: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val tileCoords = remember { PlaylistTileCoordsRef() }
    val dotsCoords = remember { PlaylistTileCoordsRef() }

    Column(
        modifier = modifier
            .onGloballyPositioned { tileCoords.coordinates = it }
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = { tileCoords.boundsOrNull()?.let(onOpenMenu) },
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            PlaylistArtworkCollage(
                tracks = tracks,
                seed = playlist.name,
                isFolder = playlist.isFolder,
                cornerRadius = 14.dp,
                iconSize = 44.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .onGloballyPositioned { dotsCoords.coordinates = it }
                    .clickable(role = Role.Button, onClickLabel = "${playlist.name}のメニュー") {
                        (dotsCoords.boundsOrNull() ?: tileCoords.boundsOrNull())?.let(onOpenMenu)
                    },
                contentAlignment = Alignment.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.EllipsisHorizontal),
                    contentDescription = null,
                    size = 16.dp,
                    tint = Color.White,
                )
            }
        }
        Column {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryContent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlaylistEditTrackRow(
    track: Track,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    showTopSeparator: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 70.dp, end = 16.dp)
                    .height(0.5.dp)
                    .background(colors.separator),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TrackArtwork(
                track = track,
                cornerRadius = 8.dp,
                iconSize = 18.dp,
                sizeTier = ArtworkSizeTier.THUMBNAIL,
                modifier = Modifier.size(44.dp),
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
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canMoveUp, role = Role.Button, onClickLabel = "上へ移動", onClick = onMoveUp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "↑",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (canMoveUp) colors.content else colors.secondaryContent.copy(alpha = 0.3f),
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canMoveDown, role = Role.Button, onClickLabel = "下へ移動", onClick = onMoveDown),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "↓",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (canMoveDown) colors.content else colors.secondaryContent.copy(alpha = 0.3f),
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "削除", onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(Heroicons.Outline.Trash),
                    contentDescription = "プレイリストから削除",
                    size = 18.dp,
                    tint = Color(0xFFFF453A),
                )
            }
        }
    }
}
