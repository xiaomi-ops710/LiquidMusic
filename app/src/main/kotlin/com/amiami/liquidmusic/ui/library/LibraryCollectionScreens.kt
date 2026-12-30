package com.amiami.liquidmusic.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.data.download.DownloadProgress
import com.amiami.liquidmusic.data.local.db.OfflineDownloadEntity
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.MediaTile
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.components.TrackRow
import com.amiami.liquidmusic.ui.discovery.DiscoveryLargeTitle
import com.amiami.liquidmusic.ui.discovery.DiscoverySectionHeader
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import com.amiami.liquidmusic.ui.components.LiquidMusicSegments
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import kotlin.math.roundToInt

/**
 * Handles `RecentAdded`, `PlayHistory`, `TopPlayed`, `Songs`, and `Favorites` library routes.
 */
@Composable
fun LibraryTrackListScreen(
    route: LiquidMusicRoute,
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    tracks: List<Track>,
    isPinned: Boolean,
    currentTrackId: String?,
    loadingTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    dislikedIds: Set<String>,
    activeDownloads: Map<String, DownloadProgress>,
    reduceMotion: Boolean,
    onTogglePin: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onRequestSafImport: () -> Unit,
    onRequestAddUrl: () -> Unit,
    onRequestClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val showImportButtons = route == LiquidMusicRoute.RecentAdded || route == LiquidMusicRoute.Songs
    val showClearHistory = route == LiquidMusicRoute.PlayHistory && tracks.isNotEmpty()
    val isFavorites = route == LiquidMusicRoute.Favorites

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
        if (isFavorites) {
            item(key = "fav_hero") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FavoriteStarTileArtwork(
                        modifier = Modifier.size(104.dp),
                        cornerRadius = 18.dp,
                        iconSize = 48.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = route.titleJa,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.content,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${tracks.size} 曲",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryContent,
                        )
                        LibraryActionButton(
                            label = if (isPinned) "ピン解除" else "ピン留め",
                            icon = LiquidMusicIcons.Pin,
                            style = ButtonStyle.Regular,
                            onClick = onTogglePin,
                        )
                    }
                }
            }
        } else {
            item(key = "lcol_title") {
                DiscoveryLargeTitle(title = route.titleJa, collapseProgress = collapseProgress)
            }
            item(key = "lcol_meta") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${tracks.size} 曲",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryContent,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showClearHistory) {
                            LibraryActionButton(
                                label = "履歴消去",
                                icon = Heroicons.Outline.Trash,
                                style = ButtonStyle.Regular,
                                onClick = onRequestClearHistory,
                            )
                        }
                        LibraryActionButton(
                            label = if (isPinned) "ピン解除" else "ピン留め",
                            icon = LiquidMusicIcons.Pin,
                            style = ButtonStyle.Regular,
                            onClick = onTogglePin,
                        )
                    }
                }
            }
        }

        if (showImportButtons) {
            item(key = "lcol_import_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LibraryActionButton(
                        label = "音声を取込",
                        icon = Heroicons.Outline.ArrowUpTray,
                        style = ButtonStyle.Regular,
                        onClick = onRequestSafImport,
                        modifier = Modifier.weight(1f),
                    )
                    LibraryActionButton(
                        label = "URL 追加",
                        icon = Heroicons.Outline.Link,
                        style = ButtonStyle.Regular,
                        onClick = onRequestAddUrl,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (tracks.isEmpty()) {
            item(key = "lcol_empty") {
                val (emptyTitle, emptySub) = when (route) {
                    LiquidMusicRoute.Favorites -> "お気に入りの曲がありません" to "曲の星アイコンや左スワイプで追加できます。"
                    LiquidMusicRoute.PlayHistory -> "再生履歴はまだありません" to "曲を再生するとここに履歴が表示されます。"
                    LiquidMusicRoute.TopPlayed -> "よく再生した曲はまだありません" to "曲を再生するとランキングが作成されます。"
                    else -> "ライブラリに曲がありません" to "音声ファイルを取り込むか、オンラインから追加してください。"
                }
                GlasmioContentUnavailableView(
                    configuration = GlasmioContentUnavailableConfiguration.empty(
                        text = emptyTitle,
                        secondaryText = emptySub,
                        systemName = if (isFavorites) "star" else "music.note",
                    ),
                    modifier = Modifier.padding(top = 36.dp),
                )
            }
        } else {
            item(key = "lcol_play_btns") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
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
            itemsIndexed(tracks, key = { idx, tr -> "lcol_${route.routeKey}_${tr.id}_$idx" }) { idx, track ->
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
                    onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
fun LibraryArtistsScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    libraryTracks: List<Track>,
    onNavigate: (LiquidMusicRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val artists = remember(libraryTracks) { LibraryUiHelpers.groupByArtist(libraryTracks) }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "lart_title") {
            DiscoveryLargeTitle(title = "アーティスト", collapseProgress = collapseProgress)
        }
        if (artists.isEmpty()) {
            item(key = "lart_empty") {
                GlasmioContentUnavailableView(
                    configuration = GlasmioContentUnavailableConfiguration.empty(
                        text = "アーティストがありません",
                        secondaryText = "ライブラリに曲を追加するとここに表示されます。",
                        systemName = "mic",
                    ),
                    modifier = Modifier.padding(top = 36.dp),
                )
            }
        } else {
            itemsIndexed(artists, key = { idx, g -> "lart_${g.name}_$idx" }) { idx, group ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 78.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(colors.separator),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                onNavigate(LiquidMusicRoute.LocalArtistDetail(group.name))
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TrackArtwork(
                            track = group.representativeTrack,
                            cornerRadius = 999.dp,
                            iconSize = 20.dp,
                            sizeTier = ArtworkSizeTier.THUMBNAIL,
                            modifier = Modifier.size(48.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${group.tracks.size} 曲",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryContent,
                            )
                        }
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(Heroicons.Outline.ChevronRight),
                            contentDescription = null,
                            size = 16.dp,
                            tint = colors.secondaryContent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryAlbumsScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    libraryTracks: List<Track>,
    onNavigate: (LiquidMusicRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val albums = remember(libraryTracks) { LibraryUiHelpers.groupByAlbum(libraryTracks) }
    val rows = remember(albums) { albums.chunked(2) }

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
        item(key = "lalb_title") {
            DiscoveryLargeTitle(title = "アルバム", collapseProgress = collapseProgress)
        }
        if (albums.isEmpty()) {
            item(key = "lalb_empty") {
                GlasmioContentUnavailableView(
                    configuration = GlasmioContentUnavailableConfiguration.empty(
                        text = "アルバムがありません",
                        secondaryText = "ライブラリに曲を追加するとここに表示されます。",
                        systemName = "rectangle.stack",
                    ),
                    modifier = Modifier.padding(top = 36.dp),
                )
            }
        } else {
            itemsIndexed(rows, key = { idx, _ -> "lalb_row_$idx" }) { _, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { group ->
                        MediaTile(
                            title = group.title,
                            subtitle = "${group.artist} · ${group.tracks.size} 曲",
                            gradientSeed = group.key,
                            track = group.representativeTrack,
                            width = 160.dp,
                            onClick = { onNavigate(LiquidMusicRoute.LocalAlbumDetail(group.key)) },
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

private enum class DownloadFilterMode {
    ALL,
    OFFLINE,
    LOCAL,
}

/**
 * Phase 5 SAF local audio importer & `OfflineDownloadManager` status / removal screen.
 */
@Composable
fun LibraryDownloadsScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    libraryTracks: List<Track>,
    offlineRecords: List<OfflineDownloadEntity>,
    activeDownloads: Map<String, DownloadProgress>,
    importProgress: Pair<Int, Int>?,
    currentTrackId: String?,
    loadingTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    dislikedIds: Set<String>,
    reduceMotion: Boolean,
    onRequestSafImport: () -> Unit,
    onRequestAddUrl: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onRemoveOfflineDownload: (Track) -> Unit,
    onRetryDownload: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    var filter by rememberSaveable { mutableStateOf(DownloadFilterMode.ALL) }

    val trackById = remember(libraryTracks) { libraryTracks.associateBy { it.id } }
    val offlineTracks = remember(libraryTracks) {
        libraryTracks.filter { it.isDownloaded }.sortedByDescending { it.addedAt }
    }
    val localTracks = remember(libraryTracks) {
        libraryTracks.filter { it.source == AudioSource.UPLOAD || it.source == AudioSource.URL }
            .sortedByDescending { it.addedAt }
    }
    val combinedTracks = remember(offlineTracks, localTracks) {
        (offlineTracks + localTracks).distinctBy { it.id }.sortedByDescending { it.addedAt }
    }
    val shownTracks = when (filter) {
        DownloadFilterMode.ALL -> combinedTracks
        DownloadFilterMode.OFFLINE -> offlineTracks
        DownloadFilterMode.LOCAL -> localTracks
    }

    val totalBytes = remember(offlineRecords, localTracks) {
        val offlineSum = offlineRecords.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val localSum = localTracks.filter { !it.isDownloaded }.sumOf { (it.fileSizeBytes ?: 0L).coerceAtLeast(0L) }
        offlineSum + localSum
    }
    val inProgressItems = remember(activeDownloads) {
        activeDownloads.values.filter {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.PENDING
        }
    }
    val filterItems = remember {
        listOf(
            DownloadFilterMode.ALL to "すべて",
            DownloadFilterMode.OFFLINE to "オフライン保存",
            DownloadFilterMode.LOCAL to "端末内 / URL",
        )
    }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "dl_title") {
            DiscoveryLargeTitle(title = "ダウンロード済み", collapseProgress = collapseProgress)
        }

        if (totalBytes > 0L) {
            item(key = "dl_storage_summary") {
                Text(
                    text = "合計使用容量: ${LibraryUiHelpers.formatFileSizeBytes(totalBytes)} (${shownTracks.size} 項目)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // SAF import & URL addition actions
        item(key = "dl_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LibraryActionButton(
                    label = "SAF で音声を取込",
                    icon = Heroicons.Outline.ArrowUpTray,
                    style = ButtonStyle.Prominent,
                    onClick = onRequestSafImport,
                    modifier = Modifier.weight(1f),
                )
                LibraryActionButton(
                    label = "URL から追加",
                    icon = Heroicons.Outline.Link,
                    style = ButtonStyle.Regular,
                    onClick = onRequestAddUrl,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (importProgress != null) {
            val (done, total) = importProgress
            item(key = "dl_import_banner") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlasmioProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "音声を取り込み中… ($done / $total)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.content,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape),
                    )
                }
            }
        }

        // Active / failed offline downloads
        if (inProgressItems.isNotEmpty()) {
            item(key = "dl_active_header") {
                DiscoverySectionHeader(title = "ダウンロード状況")
            }
            itemsIndexed(inProgressItems, key = { _, dp -> "dl_act_${dp.trackId}" }) { _, progress ->
                val tr = trackById[progress.trackId]
                val isFailed = progress.status == DownloadStatus.FAILED
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.content.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = tr?.title ?: progress.trackId,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isFailed && tr != null) {
                            Text(
                                text = "再試行",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable(role = Role.Button) { onRetryDownload(tr) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        } else {
                            Text(
                                text = if (progress.totalBytes > 0L) {
                                    "${(progress.fraction * 100f).roundToInt()}%"
                                } else {
                                    "保存中…"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryContent,
                            )
                        }
                    }
                    if (isFailed) {
                        Text(
                            text = "ダウンロードに失敗しました",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF453A),
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { progress.fraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape),
                        )
                    }
                }
            }
        }

        item(key = "dl_filter") {
            LiquidMusicSegments(
                items = filterItems,
                selected = filter,
                onSelected = { filter = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
        }

        if (shownTracks.isEmpty()) {
            item(key = "dl_empty") {
                GlasmioContentUnavailableView(
                    configuration = GlasmioContentUnavailableConfiguration.empty(
                        text = "保存済みの曲はありません",
                        secondaryText = "端末内音声を SAF で取り込むか、曲メニューから「オフライン保存」を実行できます。",
                        systemName = "arrow.down.circle",
                    ),
                    modifier = Modifier.padding(top = 28.dp),
                )
            }
        } else {
            itemsIndexed(shownTracks, key = { idx, tr -> "dl_row_${tr.id}_$idx" }) { idx, track ->
                Column(modifier = Modifier.fillMaxWidth()) {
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
                        onClick = { onPlayQueue(shownTracks, idx) },
                        onPlayNext = { onPlayNext(track) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    val sizeLabel = LibraryUiHelpers.formatFileSizeBytes(track.fileSizeBytes)
                    if (track.isDownloaded || sizeLabel.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 70.dp, end = 16.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = listOfNotNull(
                                    when {
                                        track.isDownloaded -> "オフライン保存済み"
                                        track.source == AudioSource.UPLOAD -> "端末内ファイル"
                                        else -> "外部 URL"
                                    },
                                    sizeLabel.takeIf { it.isNotEmpty() },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.secondaryContent,
                            )
                            if (track.isDownloaded) {
                                Text(
                                    text = "DL を削除",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFFFF453A),
                                    modifier = Modifier
                                        .clickable(role = Role.Button) { onRemoveOfflineDownload(track) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
