package com.amiami.liquidmusic.ui.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.amiami.liquidmusic.data.repository.MusicCatalogRepository
import com.amiami.liquidmusic.data.repository.NewReleasesBundle
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.MediaTile
import com.amiami.liquidmusic.ui.components.TrackRow
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableAction
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPullToRefreshBox
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior

/**
 * Phase 4 New Releases Screen backed by live `MusicCatalogRepository.getNewReleases()`.
 *
 * Enforces MIGRATION_PLAN UI Fix #2: zero horizontal parent `contentPadding` on `LazyColumn` so
 * all `LazyRow` shelves span edge-to-edge without left-edge clipping on 360dp devices.
 */
@Composable
fun NewScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    catalogRepository: MusicCatalogRepository,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    reduceMotion: Boolean,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onNavigate: (LiquidMusicRoute) -> Unit,
    modifier: Modifier = Modifier,
    loadingTrackId: String? = null,
) {
    var bundle by remember { mutableStateOf<NewReleasesBundle?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshNonce) {
        val force = refreshNonce > 0
        if (force) {
            isRefreshing = true
        } else if (bundle == null) {
            isLoading = true
        }
        errorMessage = null

        val result = runCatching { catalogRepository.getNewReleases() }
        result.onSuccess { data ->
            bundle = data
        }.onFailure { err ->
            if (bundle == null) {
                errorMessage = err.localizedMessage ?: "読み込みに失敗しました"
            }
        }
        isLoading = false
        isRefreshing = false
    }

    GlasmioPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { refreshNonce++ },
        indicatorPadding = PaddingValues(top = contentPadding.calculateTopPadding()),
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberGlasmioFlingBehavior(),
            // Keep horizontal contentPadding = 0 so left edges of LazyRows are NEVER clipped.
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            item(key = "new_title") {
                DiscoveryLargeTitle(title = "新着", collapseProgress = collapseProgress)
            }

            val data = bundle
            when {
                isLoading && data == null -> {
                    item(key = "new_loading") {
                        GlasmioContentUnavailableView(
                            configuration = GlasmioContentUnavailableConfiguration.loading("新作を読み込み中…"),
                            modifier = Modifier.padding(top = 48.dp),
                        )
                    }
                }

                errorMessage != null && data == null -> {
                    item(key = "new_error") {
                        GlasmioContentUnavailableView(
                            configuration = GlasmioContentUnavailableConfiguration(
                                text = "読み込みに失敗しました",
                                secondaryText = errorMessage,
                                systemName = "square.grid.2x2",
                                button = GlasmioContentUnavailableAction("再読み込み") { refreshNonce++ },
                            ),
                            modifier = Modifier.padding(top = 36.dp),
                        )
                    }
                }

                data != null -> {
                    if (data.newAlbums.isNotEmpty()) {
                        item(key = "new_albums_header") {
                            DiscoverySectionHeader(title = "新作アルバム")
                        }
                        item(key = "new_albums_row") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(data.newAlbums, key = { idx, alb -> "nalb_${alb.id}_$idx" }) { _, album ->
                                    MediaTile(
                                        title = album.title,
                                        subtitle = album.artist,
                                        gradientSeed = album.id,
                                        artworkUrl = album.artworkUrl,
                                        width = 156.dp,
                                        onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                                    )
                                }
                            }
                        }
                    }

                    if (data.featuredAlbums.isNotEmpty()) {
                        item(key = "new_featured_header") {
                            DiscoverySectionHeader(title = "ピックアップ")
                        }
                        item(key = "new_featured_row") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(data.featuredAlbums, key = { idx, alb -> "falb_${alb.id}_$idx" }) { _, album ->
                                    MediaTile(
                                        title = album.title,
                                        subtitle = album.artist,
                                        gradientSeed = "feat_${album.id}",
                                        artworkUrl = album.artworkUrl,
                                        width = 168.dp,
                                        onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                                    )
                                }
                            }
                        }
                    }

                    if (data.trendingTracks.isNotEmpty()) {
                        item(key = "new_trending_header") {
                            DiscoverySectionHeader(title = "Audius トレンド")
                        }
                        item(key = "new_trending_row") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(data.trendingTracks.take(12), key = { idx, tr -> "ntr_${tr.id}_$idx" }) { idx, track ->
                                    MediaTile(
                                        title = track.title,
                                        subtitle = track.artist,
                                        gradientSeed = track.id,
                                        track = track,
                                        width = 152.dp,
                                        isLoading = track.id == loadingTrackId,
                                        onClick = { onPlayQueue(data.trendingTracks, idx) },
                                        onLongClick = { bounds -> onOpenTrackMenu(track, bounds) },
                                    )
                                }
                            }
                        }

                        item(key = "new_trending_list_header") {
                            DiscoverySectionHeader(title = "話題のトラック")
                        }
                        itemsIndexed(data.trendingTracks, key = { idx, tr -> "ntrow_${tr.id}_$idx" }) { idx, track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                isFavorite = track.id in favoriteIds,
                                reduceMotion = reduceMotion,
                                showTopSeparator = idx > 0,
                                isLoading = track.id == loadingTrackId,
                                onClick = { onPlayQueue(data.trendingTracks, idx) },
                                onPlayNext = { onPlayNext(track) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }

                    if (data.newAlbums.isEmpty() && data.featuredAlbums.isEmpty() && data.trendingTracks.isEmpty()) {
                        item(key = "new_empty") {
                            GlasmioContentUnavailableView(
                                configuration = GlasmioContentUnavailableConfiguration(
                                    text = "新着コンテンツが見つかりません",
                                    secondaryText = "通信状況を確認して再度お試しください。",
                                    systemName = "square.grid.2x2",
                                    button = GlasmioContentUnavailableAction("再読み込み") { refreshNonce++ },
                                ),
                                modifier = Modifier.padding(top = 36.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
