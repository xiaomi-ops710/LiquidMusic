package com.amiami.liquidmusic.ui.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.data.download.DownloadProgress
import com.amiami.liquidmusic.data.repository.MusicCatalogRepository
import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.Artist
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.MediaTile
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.components.TrackRow
import com.amiami.liquidmusic.ui.discovery.DiscoverySectionHeader
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.liquid.ButtonStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableAction
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem

private data class MediaDetailPayload(
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val representativeTrack: Track? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList(),
    val numbered: Boolean = false,
    val isArtist: Boolean = false,
)

/**
 * Unified Phase 5 detail screen for all 5 media detail routes:
 * `ItunesAlbumDetail`, `InternetArchiveDetail`, `ArtistDetail`, `LocalAlbumDetail`, `LocalArtistDetail`.
 */
@Composable
fun MediaDetailScreen(
    route: LiquidMusicRoute,
    listState: LazyListState,
    contentPadding: PaddingValues,
    isPinned: Boolean,
    libraryTracks: List<Track>,
    playlists: List<Playlist>,
    catalogRepository: MusicCatalogRepository,
    currentTrackId: String?,
    loadingTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    dislikedIds: Set<String>,
    activeDownloads: Map<String, DownloadProgress>,
    reduceMotion: Boolean,
    onTogglePin: () -> Unit,
    onAddTracksToLibrary: (List<Track>) -> Unit,
    onAddTracksToPlaylist: (playlistId: String, tracks: List<Track>) -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onPlayNextBatch: (List<Track>) -> Unit,
    onPlayLastBatch: (List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onNavigate: (LiquidMusicRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current

    var remotePayload by remember(route.routeKey) { mutableStateOf<MediaDetailPayload?>(null) }
    var isLoading by remember(route.routeKey) { mutableStateOf(false) }
    var errorMessage by remember(route.routeKey) { mutableStateOf<String?>(null) }
    var retryNonce by remember(route.routeKey) { mutableIntStateOf(0) }
    var headerMenuAnchor by remember { mutableStateOf<Rect?>(null) }

    val isRemoteRoute = route is LiquidMusicRoute.ItunesAlbumDetail ||
        route is LiquidMusicRoute.InternetArchiveDetail ||
        route is LiquidMusicRoute.ArtistDetail

    LaunchedEffect(route.routeKey, retryNonce) {
        if (!isRemoteRoute) {
            remotePayload = null
            isLoading = false
            errorMessage = null
            return@LaunchedEffect
        }
        isLoading = true
        errorMessage = null
        val loaded = runCatching {
            when (route) {
                is LiquidMusicRoute.ItunesAlbumDetail -> {
                    val detail = catalogRepository.getItunesAlbumDetail(route.collectionId)
                        ?: error("アルバムが見つかりませんでした")
                    MediaDetailPayload(
                        title = detail.album.title,
                        subtitle = listOfNotNull(
                            detail.album.artist.takeIf { it.isNotBlank() },
                            detail.album.genre?.takeIf { it.isNotBlank() },
                            detail.album.releaseYear?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        artworkUrl = detail.album.artworkUrl,
                        representativeTrack = detail.tracks.firstOrNull(),
                        tracks = detail.tracks,
                        numbered = true,
                    )
                }

                is LiquidMusicRoute.InternetArchiveDetail -> {
                    val detail = catalogRepository.getArchiveItemDetail(route.identifier)
                    MediaDetailPayload(
                        title = detail.album.title,
                        subtitle = detail.album.artist.ifBlank { "Internet Archive" },
                        artworkUrl = detail.album.artworkUrl,
                        representativeTrack = detail.tracks.firstOrNull(),
                        tracks = detail.tracks,
                        numbered = true,
                    )
                }

                is LiquidMusicRoute.ArtistDetail -> {
                    val detail = catalogRepository.getArtistDetail(route.artistName)
                    MediaDetailPayload(
                        title = detail.artist.name,
                        subtitle = listOfNotNull(
                            detail.artist.primaryGenre?.takeIf { it.isNotBlank() },
                            "${detail.tracks.size} 曲",
                        ).joinToString(" · "),
                        artworkUrl = detail.artist.artworkUrl,
                        representativeTrack = detail.tracks.firstOrNull(),
                        tracks = detail.tracks,
                        albums = detail.albums,
                        similarArtists = detail.similarArtists,
                        isArtist = true,
                    )
                }
            }
        }
        loaded.onSuccess { remotePayload = it }
            .onFailure { errorMessage = it.localizedMessage ?: "読み込みに失敗しました" }
        isLoading = false
    }

    val payload = remember(route, remotePayload, libraryTracks) {
        if (isRemoteRoute) {
            remotePayload
        } else {
            when (route) {
                is LiquidMusicRoute.LocalAlbumDetail -> {
                    val items = libraryTracks.filter { "${it.artist.trim()}|${it.album.trim()}" == route.artistAlbumKey }
                    val rep = items.firstOrNull { !it.localArtPath.isNullOrBlank() || !it.artworkUrl.isNullOrBlank() }
                        ?: items.firstOrNull()
                    MediaDetailPayload(
                        title = rep?.album?.ifBlank { "不明なアルバム" } ?: route.titleJa,
                        subtitle = listOfNotNull(rep?.artist?.takeIf { it.isNotBlank() }, "${items.size} 曲").joinToString(" · "),
                        representativeTrack = rep,
                        tracks = items,
                        numbered = true,
                    )
                }
                is LiquidMusicRoute.LocalArtistDetail -> {
                    val items = libraryTracks.filter {
                        it.artist.trim().ifBlank { "不明なアーティスト" }.equals(route.artistName, ignoreCase = true)
                    }
                    val rep = items.firstOrNull { !it.localArtPath.isNullOrBlank() || !it.artworkUrl.isNullOrBlank() }
                        ?: items.firstOrNull()
                    MediaDetailPayload(
                        title = route.artistName,
                        subtitle = "${items.size} 曲",
                        representativeTrack = rep,
                        tracks = items,
                        isArtist = true,
                    )
                }
                else -> MediaDetailPayload(title = route.titleJa)
            }
        }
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
        when {
            isLoading && payload == null -> {
                item(key = "md_loading") {
                    GlasmioContentUnavailableView(
                        configuration = GlasmioContentUnavailableConfiguration.loading("読み込み中…"),
                        modifier = Modifier.padding(top = 64.dp),
                    )
                }
            }

            errorMessage != null && payload == null -> {
                item(key = "md_error") {
                    GlasmioContentUnavailableView(
                        configuration = GlasmioContentUnavailableConfiguration(
                            text = "読み込みに失敗しました",
                            secondaryText = errorMessage,
                            systemName = "rectangle.stack",
                            button = GlasmioContentUnavailableAction("再試行") { retryNonce++ },
                        ),
                        modifier = Modifier.padding(top = 48.dp),
                    )
                }
            }

            payload != null -> {
                item(key = "md_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TrackArtwork(
                            track = payload.representativeTrack,
                            artworkUrlOverride = payload.artworkUrl,
                            seedOverride = payload.title,
                            cornerRadius = if (payload.isArtist) 999.dp else 18.dp,
                            iconSize = 68.dp,
                            sizeTier = ArtworkSizeTier.FULL,
                            modifier = Modifier.size(204.dp),
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = payload.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.content,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (payload.subtitle.isNotBlank()) {
                                Text(
                                    text = payload.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryContent,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LibraryActionButton(
                                label = "再生",
                                icon = Heroicons.Solid.Play,
                                style = ButtonStyle.Prominent,
                                onClick = { if (payload.tracks.isNotEmpty()) onPlayQueue(payload.tracks, 0) },
                                enabled = payload.tracks.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            )
                            LibraryActionButton(
                                label = "シャッフル",
                                icon = LiquidMusicIcons.Shuffle,
                                style = ButtonStyle.Regular,
                                onClick = { if (payload.tracks.isNotEmpty()) onPlayQueue(payload.tracks.shuffled(), 0) },
                                enabled = payload.tracks.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            )
                            var openAnchor by remember { mutableStateOf<Rect?>(null) }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(colors.content.copy(alpha = 0.08f))
                                    .onGloballyPositioned { headerMenuAnchor = it.boundsInWindow() }
                                    .clickable(role = Role.Button, onClickLabel = "詳細メニュー") {
                                        openAnchor = headerMenuAnchor
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(Heroicons.Outline.EllipsisHorizontal),
                                    contentDescription = "詳細メニュー",
                                    size = 20.dp,
                                    tint = colors.content,
                                )
                                if (openAnchor != null) {
                                    val menuItems = remember(isPinned, payload, playlists) {
                                        buildList {
                                            add(
                                                GlasmioCascadingMenuItem(
                                                    title = if (isPinned) "ピンを外す" else "ピン留め",
                                                    systemName = "pin",
                                                    onClick = onTogglePin,
                                                ),
                                            )
                                            if (payload.tracks.isNotEmpty()) {
                                                add(
                                                    GlasmioCascadingMenuItem(
                                                        title = "ライブラリに一括追加",
                                                        systemName = "plus",
                                                        onClick = { onAddTracksToLibrary(payload.tracks) },
                                                    ),
                                                )
                                                add(
                                                    GlasmioCascadingMenuItem(
                                                        title = "すべて次に再生",
                                                        systemName = "play.next",
                                                        separatorBefore = true,
                                                        onClick = { onPlayNextBatch(payload.tracks) },
                                                    ),
                                                )
                                                add(
                                                    GlasmioCascadingMenuItem(
                                                        title = "すべて最後に再生",
                                                        systemName = "play.last",
                                                        onClick = { onPlayLastBatch(payload.tracks) },
                                                    ),
                                                )
                                                val plList = playlists.filter { !it.isFolder }
                                                if (plList.isNotEmpty()) {
                                                    add(
                                                        GlasmioCascadingMenuItem(
                                                            title = "プレイリストに一括追加",
                                                            systemName = "text.badge.plus",
                                                            children = plList.map { pl ->
                                                                GlasmioCascadingMenuItem(
                                                                    title = pl.name,
                                                                    systemName = "music.note.list",
                                                                    onClick = { onAddTracksToPlaylist(pl.id, payload.tracks) },
                                                                )
                                                            },
                                                        ),
                                                    )
                                                }
                                                add(
                                                    GlasmioCascadingMenuItem(
                                                        title = "共有",
                                                        systemName = "square.and.arrow.up",
                                                        separatorBefore = true,
                                                        onClick = {
                                                            val shareBody = buildString {
                                                                appendLine(payload.title)
                                                                payload.tracks.take(10).forEach { tr ->
                                                                    appendLine("${tr.title} - ${tr.artist}")
                                                                }
                                                            }
                                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_SUBJECT, payload.title)
                                                                putExtra(Intent.EXTRA_TEXT, shareBody)
                                                            }
                                                            runCatching {
                                                                context.startActivity(Intent.createChooser(intent, "共有"))
                                                            }
                                                        },
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                    GlasmioCascadingMenu(
                                        anchorBounds = openAnchor!!,
                                        items = menuItems,
                                        title = payload.title,
                                        expandedDescription = "展開済み",
                                        collapsedDescription = "折りたたまれました",
                                        onDismiss = { openAnchor = null },
                                        backdrop = LocalBlurBackdrop.current,
                                    )
                                }
                            }
                        }
                    }
                }

                if (payload.tracks.isEmpty()) {
                    item(key = "md_empty") {
                        GlasmioContentUnavailableView(
                            configuration = GlasmioContentUnavailableConfiguration.empty(
                                text = "再生できる曲が見つかりません",
                                secondaryText = "別のアルバムやアーティストをお試しください。",
                                systemName = "music.note",
                            ),
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                } else {
                    itemsIndexed(payload.tracks, key = { idx, tr -> "md_tr_${tr.id}_$idx" }) { idx, track ->
                        TrackRow(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            isDisliked = track.id in dislikedIds,
                            isLoading = track.id == loadingTrackId,
                            downloadProgress = activeDownloads[track.id],
                            reduceMotion = reduceMotion,
                            trackNumber = if (payload.numbered) idx + 1 else null,
                            showTopSeparator = idx > 0,
                            onClick = { onPlayQueue(payload.tracks, idx) },
                            onPlayNext = { onPlayNext(track) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

                if (payload.albums.isNotEmpty()) {
                    item(key = "md_albums_header") {
                        DiscoverySectionHeader(title = "アルバム")
                    }
                    item(key = "md_albums_row") {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(payload.albums, key = { idx, alb -> "mdalb_${alb.id}_$idx" }) { _, album ->
                                MediaTile(
                                    title = album.title,
                                    subtitle = album.releaseYear ?: album.artist,
                                    gradientSeed = album.id,
                                    artworkUrl = album.artworkUrl,
                                    width = 148.dp,
                                    onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                                )
                            }
                        }
                    }
                }

                if (payload.similarArtists.isNotEmpty()) {
                    item(key = "md_sim_header") {
                        DiscoverySectionHeader(title = "似ているアーティスト")
                    }
                    item(key = "md_sim_row") {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(payload.similarArtists, key = { idx, ar -> "mdsim_${ar.name}_$idx" }) { _, artist ->
                                Column(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) {
                                            onNavigate(LiquidMusicRoute.ArtistDetail(artist.name))
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TrackArtwork(
                                        track = null,
                                        artworkUrlOverride = artist.artworkUrl,
                                        seedOverride = artist.name,
                                        cornerRadius = 999.dp,
                                        iconSize = 32.dp,
                                        sizeTier = ArtworkSizeTier.THUMBNAIL,
                                        modifier = Modifier.size(88.dp),
                                    )
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = colors.content,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
