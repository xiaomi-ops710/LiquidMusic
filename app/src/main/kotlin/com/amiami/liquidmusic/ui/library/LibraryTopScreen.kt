package com.amiami.liquidmusic.ui.library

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.domain.model.PinItem
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.MediaTile
import com.amiami.liquidmusic.ui.discovery.DiscoverySectionHeader
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem

private data class LibraryNavEntry(
    val route: LiquidMusicRoute,
    val title: String,
    val icon: ImageVector,
    val detail: String? = null,
)

/**
 * Phase 5/6 Library top screen aligned with the Apple Music reference layout:
 * - Bold large "ライブラリ" title with a unified 2-action glass capsule on the right
 *   (New Playlist / Manage menu: Import Audio, Add URL, New Folder, Equalizer, Hidden Tracks)
 * - Clean full-width monochrome icon category rows with right chevron and text-aligned hairlines
 * - Pinned shortcuts and recently-added 2-column cover grid preserved underneath.
 */
@Composable
fun LibraryTopScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    libraryTracks: List<Track>,
    recentTracks: List<Track>,
    topTracks: List<Track>,
    favoriteIds: Set<String>,
    dislikedIds: Set<String>,
    playlists: List<Playlist>,
    pins: List<PinItem>,
    downloadedOrLocalCount: Int,
    activeDownloadCount: Int,
    loadingTrackId: String?,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onNavigate: (LiquidMusicRoute) -> Unit,
    onUnpin: (String) -> Unit,
    onRequestCreatePlaylist: () -> Unit,
    onRequestSafImport: () -> Unit,
    onRequestAddUrl: () -> Unit,
    onOpenHiddenTracks: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestCreateFolder: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
) {
    val colors = LocalGlassColors.current
    val accent = MaterialTheme.colorScheme.primary
    var manageMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    var manageMenuOpen by remember { mutableStateOf(false) }

    val artistCount = remember(libraryTracks) { LibraryUiHelpers.groupByArtist(libraryTracks).size }
    val albumCount = remember(libraryTracks) { LibraryUiHelpers.groupByAlbum(libraryTracks).size }
    val recentlyAdded = remember(libraryTracks) { libraryTracks.sortedByDescending { it.addedAt }.take(10) }

    val downloadsDetail = when {
        activeDownloadCount > 0 -> "$downloadedOrLocalCount · 処理中 $activeDownloadCount"
        downloadedOrLocalCount > 0 -> downloadedOrLocalCount.toString()
        else -> null
    }

    val entries = remember(
        playlists.size,
        favoriteIds.size,
        libraryTracks.size,
        recentTracks.size,
        topTracks.size,
        artistCount,
        albumCount,
        downloadsDetail,
    ) {
        listOf(
            LibraryNavEntry(
                LiquidMusicRoute.Playlists,
                "プレイリスト",
                LiquidMusicIcons.Plnote,
                playlists.size.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.Favorites,
                "お気に入りの曲",
                Heroicons.Outline.Star,
                favoriteIds.size.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.RecentAdded,
                "最近追加した項目",
                Heroicons.Outline.Clock,
                libraryTracks.size.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.PlayHistory,
                "最近再生した項目",
                Heroicons.Outline.ArrowPath,
                recentTracks.size.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.TopPlayed,
                "よく再生した項目",
                Heroicons.Solid.Fire,
                topTracks.size.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.Artists,
                "アーティスト",
                LiquidMusicIcons.Mic,
                artistCount.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.Albums,
                "アルバム",
                LiquidMusicIcons.Stack,
                albumCount.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.Songs,
                "曲",
                LiquidMusicIcons.Note1,
                libraryTracks.size.takeIf { it > 0 }?.toString(),
            ),
            LibraryNavEntry(
                LiquidMusicRoute.Downloads,
                "ダウンロード済み",
                Heroicons.Outline.ArrowDownCircle,
                downloadsDetail,
            ),
        )
    }

    LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // Header: large bold "ライブラリ" title + unified 2-action glass capsule on the right
        item(key = "lib_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .graphicsLayer {
                        val p = collapseProgress().coerceIn(0f, 1f)
                        alpha = 1f - p
                        val scale = 1f - 0.04f * p
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .padding(top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "ライブラリ",
                    style = IosTypography.largeTitle.copy(fontWeight = FontWeight.Bold),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Unified 2-action translucent capsule (safe inside contentBackdrop; no recursive glass)
                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(
                            colors.content.copy(alpha = if (colors.isDark) 0.12f else 0.07f),
                        )
                        .border(
                            width = 0.75.dp,
                            color = colors.content.copy(alpha = if (colors.isDark) 0.18f else 0.12f),
                            shape = CircleShape,
                        )
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 42.dp, height = 36.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "新規プレイリストを作成") {
                                onRequestCreatePlaylist()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Pladd),
                            contentDescription = "新規プレイリスト",
                            size = 20.dp,
                            tint = colors.content,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 42.dp, height = 36.dp)
                            .onGloballyPositioned { manageMenuAnchor = it.boundsInWindow() }
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "ライブラリ管理") {
                                manageMenuOpen = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidIcon(
                            symbol = GlassSymbol.Vector(LiquidMusicIcons.Checklist),
                            contentDescription = "ライブラリ管理",
                            size = 19.dp,
                            tint = colors.content,
                        )
                    }
                }
            }
        }

        // All 9 Library category rows (unified monochrome icons, trailing chevron, text-aligned divider)
        item(key = "lib_nav_group") {
            Column(modifier = Modifier.fillMaxWidth()) {
                entries.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onNavigate(entry.route) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.size(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(entry.icon),
                                    contentDescription = null,
                                    size = 22.dp,
                                    tint = colors.content,
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!entry.detail.isNullOrBlank()) {
                                Text(
                                    text = entry.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryContent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(Heroicons.Outline.ChevronRight),
                                contentDescription = null,
                                size = 14.dp,
                                tint = colors.secondaryContent.copy(alpha = 0.55f),
                            )
                        }
                        // Hairline divider starting at text start (16 + 28 + 14 = 58.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 58.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(colors.separator),
                        )
                    }
                }
            }
        }

        // Pinned shortcuts strip (when any pins exist)
        if (pins.isNotEmpty()) {
            item(key = "lib_pins_header") {
                DiscoverySectionHeader(title = "ピン留め")
            }
            item(key = "lib_pins_row") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(pins, key = { "lpin_${it.route}" }) { pin ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.content.copy(alpha = if (colors.isDark) 0.14f else 0.08f))
                                .clickable(role = Role.Button) {
                                    onNavigate(LiquidMusicRoute.fromRouteKey(pin.route))
                                }
                                .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Pin),
                                contentDescription = null,
                                size = 14.dp,
                                tint = accent,
                            )
                            Text(
                                text = pin.name,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = "ピンを外す") {
                                        onUnpin(pin.route)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.XMark),
                                    contentDescription = "ピンを外す",
                                    size = 12.dp,
                                    tint = colors.secondaryContent,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recently added 2-column cover grid
        if (recentlyAdded.isNotEmpty()) {
            item(key = "lib_recent_added_header") {
                DiscoverySectionHeader(
                    title = "最近追加した項目",
                    onClick = { onNavigate(LiquidMusicRoute.RecentAdded) },
                )
            }
            val pairs = recentlyAdded.chunked(2)
            itemsIndexed(pairs, key = { idx, _ -> "lra_row_$idx" }) { rowIdx, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEachIndexed { colIdx, track ->
                        val flatIdx = rowIdx * 2 + colIdx
                        MediaTile(
                            title = track.title,
                            subtitle = track.artist.ifBlank { "LiquidMusic" },
                            gradientSeed = track.id,
                            track = track,
                            width = 160.dp,
                            isLoading = track.id == loadingTrackId,
                            onClick = { onPlayQueue(recentlyAdded, flatIdx) },
                            onLongClick = { bounds -> onOpenTrackMenu(track, bounds) },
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

    if (manageMenuOpen) {
        val menuItems = remember(dislikedIds.size) {
            buildList {
                add(
                    GlasmioCascadingMenuItem(
                        title = "音声ファイルを取込",
                        systemName = "arrow.up.doc",
                        onClick = onRequestSafImport,
                    ),
                )
                add(
                    GlasmioCascadingMenuItem(
                        title = "外部 URL を追加",
                        systemName = "link",
                        onClick = onRequestAddUrl,
                    ),
                )
                add(
                    GlasmioCascadingMenuItem(
                        title = "新規フォルダを作成",
                        systemName = "folder.badge.plus",
                        onClick = onRequestCreateFolder,
                    ),
                )
                add(
                    GlasmioCascadingMenuItem(
                        title = "イコライザー・音質設定",
                        systemName = "slider.horizontal.3",
                        separatorBefore = true,
                        onClick = onOpenEqualizer,
                    ),
                )
                if (dislikedIds.isNotEmpty()) {
                    add(
                        GlasmioCascadingMenuItem(
                            title = "非表示の曲 (${dislikedIds.size})",
                            systemName = "eye.slash",
                            onClick = onOpenHiddenTracks,
                        ),
                    )
                }
            }
        }
        GlasmioCascadingMenu(
            anchorBounds = manageMenuAnchor,
            items = menuItems,
            title = "ライブラリ管理",
            expandedDescription = "展開済み",
            collapsedDescription = "折りたたまれました",
            onDismiss = { manageMenuOpen = false },
            backdrop = LocalBlurBackdrop.current,
            useAccentIcons = false,
        )
    }
}
