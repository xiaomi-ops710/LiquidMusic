package com.amiami.liquidmusic.ui.discovery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.data.repository.HomeFeedRepository
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.data.repository.MusicCatalogRepository
import com.amiami.liquidmusic.data.repository.RadioRepository
import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.HomeShelf
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.ArtworkSizeTier
import com.amiami.liquidmusic.ui.components.MediaTile
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioProgressIndicator
import io.github.neoruaa.glasmio.scaffold.GlasmioPullToRefreshBox
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HOME_PICK_SCRIM_BRUSH = Brush.verticalGradient(
    0f to Color.Transparent,
    0.42f to Color.Black.copy(alpha = 0.34f),
    1f to Color.Black.copy(alpha = 0.72f),
)

private val HOME_ALBUM_SCRIM_BRUSH = Brush.verticalGradient(
    0f to Color.Transparent,
    0.40f to Color.Black.copy(alpha = 0.50f),
    1f to Color.Black.copy(alpha = 0.86f),
)

private val HOME_REPLAY_GRADIENT = listOf(Color(0xFFBF5AF2), Color(0xFFFF375F), Color(0xFF3A104C))
private val HOME_STATION_GRADIENT = listOf(Color(0xFFFF3B5C), Color(0xFFFF6D3B), Color(0xFF8C1D35))
private val HOME_RELAX_GRADIENT = listOf(Color(0xFF1A4B7C), Color(0xFF288B9A), Color(0xFF3CB7B5))
private val HOME_ENERGY_GRADIENT = listOf(Color(0xFF009B72), Color(0xFF1DB954), Color(0xFF0B3D2E))

/**
 * Phase 4 Home Screen backed by live `HomeFeedRepository`, `MusicCatalogRepository`,
 * `LibraryRepository`, and `RadioRepository`.
 *
 * Enforces MIGRATION_PLAN UI Fix #1 (Relax card artwork strictly confined to upper half with
 * bottom dark scrim and flexible `heightIn(min = 276.dp)` so text never overlaps graphics even
 * at 360dp + 1.3x font scale) and UI Fix #2 (zero horizontal parent clipping on LazyRows).
 */
@Composable
fun HomeScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: () -> Float,
    userName: String,
    homeFeedRepository: HomeFeedRepository,
    catalogRepository: MusicCatalogRepository,
    libraryRepository: LibraryRepository,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayStation: (term: String, displayLabel: String) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onNavigate: (LiquidMusicRoute) -> Unit,
    modifier: Modifier = Modifier,
    loadingTrackId: String? = null,
    loadingStationTerm: String? = null,
    dislikedIds: Set<String> = emptySet(),
    recentTracks: List<Track>? = null,
    topTracks: List<Track>? = null,
    playCounts: Map<String, Int>? = null,
) {
    val colors = LocalGlassColors.current
    val recentTracksState = if (recentTracks != null) {
        rememberUpdatedState(recentTracks)
    } else {
        libraryRepository.observeRecentTracks().collectAsState(emptyList())
    }
    val playCountsState = if (playCounts != null) {
        rememberUpdatedState(playCounts)
    } else {
        libraryRepository.observePlayCounts().collectAsState(emptyMap())
    }
    val topTracksState = if (topTracks != null) {
        rememberUpdatedState(remember(topTracks) { topTracks.take(14) })
    } else {
        libraryRepository.observeTopTracks(limit = 14).collectAsState(emptyList())
    }
    val resolvedRecentTracks = recentTracksState.value
    val resolvedPlayCounts = playCountsState.value
    val resolvedTopTracks = topTracksState.value

    var chartAlbums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var trendingTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var ytShelves by remember { mutableStateOf<List<HomeShelf>>(emptyList()) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshNonce) {
        val force = refreshNonce > 0
        if (force) {
            isRefreshing = true
        } else if (chartAlbums.isEmpty() && trendingTracks.isEmpty() && ytShelves.isEmpty()) {
            isInitialLoading = true
        }

        val chartsJob = async {
            runCatching { catalogRepository.getHomeChartAlbums(limit = 14) }.getOrNull()
        }
        val trendingJob = async {
            runCatching { catalogRepository.getAudiusTrending(limit = 14) }.getOrNull()
        }
        val specsJob = async {
            runCatching { homeFeedRepository.buildShelfSpecs() }.getOrDefault(emptyList())
        }

        // Launch staggered YouTube 7-shelf loading progressively without blocking charts/trending
        val ytJob = launch {
            val specs = specsJob.await()
            val accumulated = linkedMapOf<String, HomeShelf>()
            specs.forEachIndexed { index, spec ->
                if (index > 0) delay(220L)
                val shelf = runCatching { homeFeedRepository.loadShelf(spec, forceRefresh = force) }.getOrNull()
                if (shelf != null && shelf.tracks.isNotEmpty()) {
                    accumulated[shelf.id] = shelf
                    ytShelves = specs.mapNotNull { accumulated[it.id] }
                }
            }
        }

        chartsJob.await()?.let { if (it.isNotEmpty()) chartAlbums = it }
        trendingJob.await()?.let { if (it.isNotEmpty()) trendingTracks = it }
        isInitialLoading = false

        ytJob.join()
        isRefreshing = false
    }

    val heavyRotation = remember(resolvedTopTracks, resolvedPlayCounts) {
        resolvedTopTracks.filter { (resolvedPlayCounts[it.id] ?: 0) > 1 }.take(14)
    }
    val recentSlice = remember(resolvedRecentTracks) { resolvedRecentTracks.take(14) }
    val topArtistsSummary = remember(resolvedTopTracks) {
        resolvedTopTracks
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)
            .joinToString("、")
    }
    val visibleYtShelves = remember(ytShelves, dislikedIds) {
        if (dislikedIds.isEmpty()) ytShelves
        else ytShelves.mapNotNull { shelf ->
            val filtered = shelf.tracks.filter { it.id !in dislikedIds }
            if (filtered.isEmpty()) null else shelf.copy(tracks = filtered)
        }
    }
    val visibleTrending = remember(trendingTracks, dislikedIds) {
        if (dislikedIds.isEmpty()) trendingTracks else trendingTracks.filter { it.id !in dislikedIds }
    }
    val pickAlbums = remember(chartAlbums) { chartAlbums.take(4) }
    val chartShelfAlbums = remember(chartAlbums) { chartAlbums.drop(4) }
    val stationOwner = userName.ifBlank { "マイ" }

    GlasmioPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { refreshNonce++ },
        indicatorPadding = PaddingValues(top = contentPadding.calculateTopPadding()),
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberGlasmioFlingBehavior(),
            // Zero horizontal contentPadding so edge-to-edge LazyRows never clip at the left edge.
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            item(key = "home_title", contentType = "title") {
                DiscoveryLargeTitle(title = "ホーム", collapseProgress = collapseProgress)
            }

            item(key = "home_picks_header", contentType = "header") {
                DiscoverySectionHeader(title = "あなたへピックアップ")
            }

            // Edge-to-edge Top Picks tall Apple Music-style cards
            item(key = "home_picks_row", contentType = "picks_row") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (resolvedTopTracks.isNotEmpty()) {
                        item(key = "pick_replay", contentType = "pick_card") {
                            HomePickCard(
                                eyebrow = "リプレイ",
                                title = "あなたのベスト",
                                subtitle = topArtistsSummary.ifBlank { "よく再生した曲のまとめ" },
                                gradientColors = HOME_REPLAY_GRADIENT,
                                artKind = HomePickArtKind.REPLAY,
                                onClick = { onNavigate(LiquidMusicRoute.TopPlayed) },
                            )
                        }
                    }

                    item(key = "pick_station", contentType = "pick_card") {
                        HomePickCard(
                            eyebrow = "あなたのために",
                            title = if (stationOwner == "マイ") "マイステーション" else "${stationOwner}のステーション",
                            subtitle = "再生履歴からパーソナルな選曲をノンストップ再生",
                            gradientColors = HOME_STATION_GRADIENT,
                            artKind = HomePickArtKind.STATION,
                            isLoading = loadingStationTerm == RadioRepository.PERSONAL_MIX_TOKEN,
                            onClick = {
                                onPlayStation(
                                    RadioRepository.PERSONAL_MIX_TOKEN,
                                    if (stationOwner == "マイ") "マイステーション" else "${stationOwner}のステーション",
                                )
                            },
                        )
                    }

                    // UI Fix #1: Serene Chill/Relax card inspired by Apple Music screenshot,
                    // decorative rings strictly confined to upper half + dark bottom scrim.
                    item(key = "pick_relax", contentType = "pick_card") {
                        HomePickCard(
                            eyebrow = "今の気分に",
                            title = "リラックス",
                            subtitle = "心を落ち着かせるサウンドとチルなトラック",
                            gradientColors = HOME_RELAX_GRADIENT,
                            artKind = HomePickArtKind.RELAX,
                            isLoading = loadingStationTerm == "リラックス",
                            onClick = { onPlayStation("リラックス", "リラックス") },
                        )
                    }

                    item(key = "pick_energy", contentType = "pick_card") {
                        HomePickCard(
                            eyebrow = "ワークアウト",
                            title = "エネルギー",
                            subtitle = "ノンストップのパワーあふれるトラックと共に。",
                            gradientColors = HOME_ENERGY_GRADIENT,
                            artKind = HomePickArtKind.ENERGY,
                            isLoading = loadingStationTerm == "ワークアウト ダンス",
                            onClick = { onPlayStation("ワークアウト ダンス", "エネルギー") },
                        )
                    }

                    itemsIndexed(
                        pickAlbums,
                        key = { _, alb -> "pick_alb_${alb.id}" },
                        contentType = { _, _ -> "album_pick" },
                    ) { _, album ->
                        HomeAlbumPickCard(
                            album = album,
                            onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                        )
                    }
                }
            }

            // Recently Played
            item(key = "home_recent_header", contentType = "header") {
                DiscoverySectionHeader(
                    title = "最近再生した項目",
                    onClick = { onNavigate(LiquidMusicRoute.PlayHistory) },
                )
            }
            if (recentSlice.isEmpty()) {
                item(key = "home_recent_empty", contentType = "empty") {
                    Text(
                        text = "曲を再生すると、ここに最近の再生履歴が表示されます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            } else {
                item(key = "home_recent_row", contentType = "media_row") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            recentSlice,
                            key = { idx, tr -> "rec_${tr.id}_$idx" },
                            contentType = { _, _ -> "media_tile" },
                        ) { idx, track ->
                            MediaTile(
                                title = track.title,
                                subtitle = track.artist.ifBlank { "LiquidMusic" },
                                gradientSeed = track.id,
                                track = track,
                                width = 152.dp,
                                isLoading = track.id == loadingTrackId,
                                onClick = { onPlayQueue(recentSlice, idx) },
                                onLongClick = { bounds -> onOpenTrackMenu(track, bounds) },
                            )
                        }
                    }
                }
            }

            // Heavy Rotation (when tracks have > 1 play)
            if (heavyRotation.isNotEmpty()) {
                item(key = "home_heavy_header", contentType = "header") {
                    DiscoverySectionHeader(
                        title = "ヘビーローテーション",
                        onClick = { onNavigate(LiquidMusicRoute.TopPlayed) },
                    )
                }
                item(key = "home_heavy_row", contentType = "media_row") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            heavyRotation,
                            key = { idx, tr -> "hv_${tr.id}_$idx" },
                            contentType = { _, _ -> "media_tile" },
                        ) { idx, track ->
                            MediaTile(
                                title = track.title,
                                subtitle = track.artist.ifBlank { "LiquidMusic" },
                                gradientSeed = track.id,
                                track = track,
                                width = 152.dp,
                                isLoading = track.id == loadingTrackId,
                                onClick = { onPlayQueue(heavyRotation, idx) },
                                onLongClick = { bounds -> onOpenTrackMenu(track, bounds) },
                            )
                        }
                    }
                }
            }

            // Live YouTube 7-shelf feed (30-min Room cache + stale offline fallback)
            visibleYtShelves.forEach { shelf ->
                item(key = "yt_header_${shelf.id}", contentType = "header") {
                    DiscoverySectionHeader(title = shelf.title)
                }
                item(key = "yt_row_${shelf.id}", contentType = "media_row") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            shelf.tracks,
                            key = { idx, tr -> "yt_${shelf.id}_${tr.id}_$idx" },
                            contentType = { _, _ -> "media_tile" },
                        ) { idx, track ->
                            MediaTile(
                                title = track.title,
                                subtitle = track.artist.ifBlank { "YouTube" },
                                gradientSeed = track.id,
                                track = track,
                                width = 152.dp,
                                isLoading = track.id == loadingTrackId,
                                onClick = { onPlayQueue(shelf.tracks, idx) },
                                onLongClick = { bounds -> onOpenTrackMenu(track, bounds) },
                            )
                        }
                    }
                }
            }

            // Top Chart Albums (iTunes)
            if (chartShelfAlbums.isNotEmpty()) {
                item(key = "home_charts_header", contentType = "header") {
                    DiscoverySectionHeader(title = "ヒットチャート")
                }
                item(key = "home_charts_row", contentType = "media_row") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            chartShelfAlbums,
                            key = { _, alb -> "chart_${alb.id}" },
                            contentType = { _, _ -> "media_tile" },
                        ) { _, album ->
                            MediaTile(
                                title = album.title,
                                subtitle = album.artist,
                                gradientSeed = album.id,
                                artworkUrl = album.artworkUrl,
                                width = 152.dp,
                                onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                            )
                        }
                    }
                }
            }

            // Audius Trending
            if (visibleTrending.isNotEmpty()) {
                item(key = "home_trending_header", contentType = "header") {
                    DiscoverySectionHeader(title = "Audius トレンド")
                }
                item(key = "home_trending_row", contentType = "media_row") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            visibleTrending,
                            key = { idx, tr -> "tr_${tr.id}_$idx" },
                            contentType = { _, _ -> "media_tile" },
                        ) { idx, track ->
                            MediaTile(
                                title = track.title,
                                subtitle = track.artist,
                                gradientSeed = track.id,
                                track = track,
                                width = 152.dp,
                                isLoading = track.id == loadingTrackId,
                                onClick = { onPlayQueue(visibleTrending, idx) },
                                onLongClick = { bounds -> onOpenTrackMenu(track, bounds) },
                            )
                        }
                    }
                }
            }

            if (isInitialLoading && ytShelves.isEmpty() && chartAlbums.isEmpty() && trendingTracks.isEmpty()) {
                item(key = "home_loading", contentType = "loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlasmioProgressIndicator(color = colors.secondaryContent)
                    }
                }
            }
        }
    }
}

private enum class HomePickArtKind {
    REPLAY,
    STATION,
    RELAX,
    ENERGY,
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomePickCard(
    eyebrow: String,
    title: String,
    subtitle: String,
    gradientColors: List<Color>,
    artKind: HomePickArtKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
) {
    val shape = remember { RoundedCornerShape(18.dp) }
    val bgBrush = remember(gradientColors) { Brush.linearGradient(gradientColors) }
    val primaryPath = remember { Path() }
    val secondaryPath = remember { Path() }
    Box(
        modifier = modifier
            .width(236.dp)
            .heightIn(min = 276.dp)
            .clip(shape)
            .background(bgBrush)
            .combinedClickable(role = Role.Button, onClick = onClick),
    ) {
        // Upper-half artwork strictly bounded to top 140dp (~50%) so lower text never collides.
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter),
        ) {
            when (artKind) {
                HomePickArtKind.STATION -> {
                    primaryPath.reset()
                    primaryPath.moveTo(0f, size.height * 0.08f)
                    primaryPath.lineTo(size.width * 0.56f, size.height * 0.54f)
                    primaryPath.lineTo(0f, size.height * 0.96f)
                    primaryPath.close()
                    secondaryPath.reset()
                    secondaryPath.moveTo(size.width * 0.06f, size.height * 0.24f)
                    secondaryPath.lineTo(size.width * 0.38f, size.height * 0.54f)
                    secondaryPath.lineTo(size.width * 0.06f, size.height * 0.82f)
                    secondaryPath.close()
                    drawPath(primaryPath, Color(0xFFFFB11F).copy(alpha = 0.85f))
                    drawPath(secondaryPath, Color(0xFFFF7A1A).copy(alpha = 0.90f))
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = size.minDimension * 0.42f,
                        center = Offset(size.width * 0.82f, size.height * 0.48f),
                    )
                }

                HomePickArtKind.RELAX -> {
                    // Serene soft atmospheric glow + upper contour rings (strictly top 50%)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF7BE8D8).copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(size.width * 0.65f, size.height * 0.55f),
                            radius = size.width * 0.58f,
                        ),
                        radius = size.width * 0.58f,
                        center = Offset(size.width * 0.65f, size.height * 0.55f),
                    )
                    val stroke = Stroke(width = 1.6.dp.toPx())
                    drawOval(
                        color = Color.White.copy(alpha = 0.52f),
                        topLeft = Offset(size.width * 0.24f, size.height * 0.16f),
                        size = Size(size.width * 0.44f, size.height * 0.22f),
                        style = stroke,
                    )
                    drawOval(
                        color = Color.White.copy(alpha = 0.38f),
                        topLeft = Offset(size.width * 0.14f, size.height * 0.38f),
                        size = Size(size.width * 0.64f, size.height * 0.28f),
                        style = stroke,
                    )
                    drawOval(
                        color = Color.White.copy(alpha = 0.26f),
                        topLeft = Offset(size.width * 0.08f, size.height * 0.62f),
                        size = Size(size.width * 0.78f, size.height * 0.30f),
                        style = stroke,
                    )
                }

                HomePickArtKind.ENERGY -> {
                    primaryPath.reset()
                    primaryPath.moveTo(size.width * 0.58f, size.height * 0.12f)
                    primaryPath.lineTo(size.width * 0.28f, size.height * 0.56f)
                    primaryPath.lineTo(size.width * 0.50f, size.height * 0.56f)
                    primaryPath.lineTo(size.width * 0.38f, size.height * 0.92f)
                    primaryPath.lineTo(size.width * 0.72f, size.height * 0.46f)
                    primaryPath.lineTo(size.width * 0.50f, size.height * 0.46f)
                    primaryPath.close()
                    drawPath(
                        path = primaryPath,
                        color = Color.White.copy(alpha = 0.72f),
                        style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round),
                    )
                }

                HomePickArtKind.REPLAY -> {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = size.minDimension * 0.50f,
                        center = Offset(size.width * 0.25f, size.height * 0.45f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.12f),
                        radius = size.minDimension * 0.34f,
                        center = Offset(size.width * 0.72f, size.height * 0.36f),
                    )
                }
            }
        }

        // Bottom dark scrim ensuring high text contrast at all font sizes.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .align(Alignment.BottomCenter)
                .background(HOME_PICK_SCRIM_BRUSH),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidIcon(
                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Note1),
                    contentDescription = null,
                    size = 13.dp,
                    tint = Color.White.copy(alpha = 0.92f),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "Music",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                )
            }

            // Reserves strict vertical clearance below upper artwork band before lower copy begins.
            Spacer(modifier = Modifier.height(126.dp))

            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 28.sp,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isLoading) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.36f)),
                contentAlignment = Alignment.Center,
            ) {
                GlasmioProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeAlbumPickCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = remember { RoundedCornerShape(18.dp) }
    Box(
        modifier = modifier
            .width(236.dp)
            .height(276.dp)
            .clip(shape)
            .combinedClickable(role = Role.Button, onClick = onClick),
    ) {
        TrackArtwork(
            track = null,
            artworkUrlOverride = album.artworkUrl,
            seedOverride = album.id,
            cornerRadius = 0.dp,
            iconSize = 52.dp,
            sizeTier = ArtworkSizeTier.CARD,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .align(Alignment.BottomCenter)
                .background(HOME_ALBUM_SCRIM_BRUSH),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "アルバム",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
            )
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = album.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
