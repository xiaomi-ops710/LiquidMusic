package com.amiami.liquidmusic.ui.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiami.liquidmusic.data.repository.MusicCatalogRepository
import com.amiami.liquidmusic.data.repository.SearchResultBundle
import com.amiami.liquidmusic.domain.model.Album
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.ui.components.MediaTile
import com.amiami.liquidmusic.ui.components.TrackArtwork
import com.amiami.liquidmusic.ui.components.TrackRow
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import com.amiami.liquidmusic.ui.components.LiquidMusicSegments
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableAction
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioFlingBehavior
import io.github.neoruaa.glasmio.ui.GlasmioScrollableTabRow

internal object SearchTriggerPolicy {
    fun shouldExecuteSearch(
        submittedQuery: String,
        selectedSource: SearchSource,
        jamendoClientId: String,
    ): Boolean {
        if (submittedQuery.isBlank()) return false
        if (selectedSource == SearchSource.JAMENDO && jamendoClientId.isBlank()) return false
        return true
    }

    fun shouldTriggerHardwareEnter(hasActiveImeComposition: Boolean): Boolean =
        !hasActiveImeComposition
}

/**
 * Shared Apple Music-style Online / Library scope toggle + 6 online source tabs.
 */
@Composable
private fun SearchScopeControls(
    selectedSource: SearchSource,
    lastOnlineSource: SearchSource,
    onSelectSource: (SearchSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOnline = selectedSource != SearchSource.LIBRARY
    val scopeItems = remember {
        listOf(
            true to "オンライン",
            false to "ライブラリ",
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LiquidMusicSegments(
            items = scopeItems,
            selected = isOnline,
            onSelected = { online ->
                onSelectSource(if (online) lastOnlineSource else SearchSource.LIBRARY)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        if (isOnline) {
            GlasmioScrollableTabRow(
                items = DiscoveryCatalog.onlineSearchSources,
                selected = selectedSource,
                onSelected = onSelectSource,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Search landing page shown when `GlasmioFloatingSearch` is active with an empty query:
 * - Online / Library segment + 6 source chips
 * - Recent searches (max 8, individual delete + clear all) matching Apple Music screenshot
 * - 18 genre browse categories (or local library tracks when Library scope is active)
 */
@Composable
fun SearchLandingScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    selectedSource: SearchSource,
    lastOnlineSource: SearchSource,
    searchHistory: List<String>,
    libraryTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    reduceMotion: Boolean,
    onSelectSource: (SearchSource) -> Unit,
    onSelectQuery: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    modifier: Modifier = Modifier,
    loadingTrackId: String? = null,
) {
    val colors = LocalGlassColors.current
    val genreRows = DiscoveryCatalog.genres.chunked(2)

    key(selectedSource == SearchSource.LIBRARY) {
        LazyColumn(
        state = listState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "search_landing_scope") {
            SearchScopeControls(
                selectedSource = selectedSource,
                lastOnlineSource = lastOnlineSource,
                onSelectSource = onSelectSource,
            )
        }

        if (selectedSource == SearchSource.LIBRARY) {
            if (libraryTracks.isEmpty()) {
                item(key = "search_lib_empty") {
                    GlasmioContentUnavailableView(
                        configuration = GlasmioContentUnavailableConfiguration.empty(
                            text = "ライブラリに曲がありません",
                            secondaryText = "オンラインで検索してお気に入り登録やライブラリ追加を行うとここに表示されます。",
                            systemName = "music.note",
                        ),
                        modifier = Modifier.padding(top = 28.dp),
                    )
                }
            } else {
                item(key = "search_lib_header") {
                    DiscoverySectionHeader(title = "ライブラリの曲 (${libraryTracks.size})")
                }
                itemsIndexed(libraryTracks, key = { idx, tr -> "slib_${tr.id}_$idx" }) { idx, track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying,
                        isFavorite = track.id in favoriteIds,
                        reduceMotion = reduceMotion,
                        showTopSeparator = idx > 0,
                        onClick = { onPlayQueue(libraryTracks, idx) },
                        isLoading = track.id == loadingTrackId,
                        onPlayNext = { onPlayNext(track) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        } else {
            if (searchHistory.isNotEmpty()) {
                item(key = "search_history_header") {
                    DiscoverySectionHeader(
                        title = "最近検索された項目",
                        trailingActionLabel = "消去",
                        onTrailingAction = onClearHistory,
                    )
                }
                itemsIndexed(searchHistory, key = { _, q -> "shist_$q" }) { idx, historyQuery ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp, end = 16.dp)
                                    .height(0.5.dp)
                                    .background(colors.separator),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { onSelectQuery(historyQuery) }
                                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Search),
                                contentDescription = null,
                                size = 18.dp,
                                tint = colors.secondaryContent,
                            )
                            Text(
                                text = historyQuery,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClickLabel = "履歴を削除") {
                                        onRemoveHistory(historyQuery)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidIcon(
                                    symbol = GlassSymbol.Vector(LiquidMusicIcons.Xmark),
                                    contentDescription = "履歴を削除",
                                    size = 14.dp,
                                    tint = colors.secondaryContent,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "search_categories_header") {
                DiscoverySectionHeader(title = "カテゴリを見る")
            }

            itemsIndexed(genreRows, key = { idx, _ -> "scat_row_$idx" }) { _, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { genre ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(92.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(genre.cardGradient()))
                                .clickable(role = Role.Button) { onSelectQuery(genre.query) }
                                .padding(14.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Note),
                                contentDescription = null,
                                size = 24.dp,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                            Text(
                                text = genre.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.BottomStart),
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * Confirm-triggered search results overlay rendered inside `GlasmioFloatingSearch` `results` slot.
 * Typing never triggers network searches; execution runs only on explicit confirm (IME Search /
 * Enter without active composition / suggestion tap / retry / source switch with confirmed query).
 */
@Composable
fun SearchResultsScreen(
    draftQuery: String,
    submittedQuery: String,
    searchHistory: List<String>,
    contentPadding: PaddingValues,
    selectedSource: SearchSource,
    lastOnlineSource: SearchSource,
    jamendoClientId: String,
    catalogRepository: MusicCatalogRepository,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    reduceMotion: Boolean,
    onSelectSource: (SearchSource) -> Unit,
    onCommitSearch: (String) -> Unit,
    onRequestJamendoClientId: () -> Unit,
    onPlayQueue: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenTrackMenu: (Track, Rect) -> Unit,
    onNavigate: (LiquidMusicRoute) -> Unit,
    modifier: Modifier = Modifier,
    loadingTrackId: String? = null,
    submitNonce: Int = 0,
    onVisualStateChanged: () -> Unit = {},
) {
    val colors = LocalGlassColors.current
    var resultBundle by remember { mutableStateOf<SearchResultBundle?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var lastSuccessKey by remember { mutableStateOf<Pair<SearchSource, String>?>(null) }
    val resultsListState = remember(selectedSource) { LazyListState() }

    val trimmedDraft = draftQuery.trim()
    val trimmedSubmitted = submittedQuery.trim()
    val hasUnconfirmedDraft = trimmedDraft.isNotEmpty() && trimmedDraft != trimmedSubmitted
    val needsJamendoKey = selectedSource == SearchSource.JAMENDO && jamendoClientId.isBlank()

    // Notify enclosing glass backdrop whenever visible source/loading/result/draft state transitions
    LaunchedEffect(selectedSource, isLoading, errorMessage, resultBundle, hasUnconfirmedDraft, trimmedDraft) {
        onVisualStateChanged()
    }

    // Strictly driven by confirmed query + source/submit/retry; NEVER reacts to draft typing.
    LaunchedEffect(trimmedSubmitted, selectedSource, jamendoClientId, retryNonce, submitNonce) {
        val requestKey = selectedSource to trimmedSubmitted
        errorMessage = null

        if (!SearchTriggerPolicy.shouldExecuteSearch(trimmedSubmitted, selectedSource, jamendoClientId)) {
            resultBundle = null
            lastSuccessKey = null
            isLoading = false
            return@LaunchedEffect
        }
        if (lastSuccessKey != requestKey) {
            resultBundle = null
        }
        isLoading = true
        val fetched = runCatching { catalogRepository.search(selectedSource, trimmedSubmitted) }
        fetched.onSuccess { bundle ->
            resultBundle = bundle
            lastSuccessKey = requestKey
        }.onFailure { err ->
            resultBundle = null
            lastSuccessKey = null
            errorMessage = err.localizedMessage ?: "検索に失敗しました"
        }
        isLoading = false
    }

    val matchingHistory = remember(searchHistory, trimmedDraft) {
        if (trimmedDraft.isEmpty()) emptyList()
        else searchHistory.filter {
            it.contains(trimmedDraft, ignoreCase = true) && !it.equals(trimmedDraft, ignoreCase = true)
        }.take(5)
    }

    LazyColumn(
        state = resultsListState,
        flingBehavior = rememberGlasmioFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "search_results_scope") {
            SearchScopeControls(
                selectedSource = selectedSource,
                lastOnlineSource = lastOnlineSource,
                onSelectSource = onSelectSource,
            )
        }

        if (hasUnconfirmedDraft) {
            item(key = "search_commit_draft") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clickable(role = Role.Button) { onCommitSearch(trimmedDraft) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(LiquidMusicIcons.Search),
                        contentDescription = null,
                        size = 18.dp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "「$trimmedDraft」を検索",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "確定",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.secondaryContent,
                    )
                }
            }
            if (matchingHistory.isNotEmpty()) {
                itemsIndexed(matchingHistory, key = { _, q -> "ssug_$q" }) { _, suggestion ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp, end = 16.dp)
                                .height(0.5.dp)
                                .background(colors.separator),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .clickable(role = Role.Button) { onCommitSearch(suggestion) }
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Clock),
                                contentDescription = null,
                                size = 17.dp,
                                tint = colors.secondaryContent,
                            )
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            if (resultBundle == null && !isLoading && errorMessage == null) {
                item(key = "search_confirm_hint") {
                    Text(
                        text = "キーボードの検索キーを押して検索",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        } else {
            when {
                needsJamendoKey -> {
                    item(key = "jamendo_key_required") {
                        GlasmioContentUnavailableView(
                            configuration = GlasmioContentUnavailableConfiguration(
                                text = "Jamendo client_id が未設定です",
                                secondaryText = "Jamendo（CC 音源フル再生）には無料の client_id が必要です。developer.jamendo.com で取得できます。",
                                systemName = "magnifyingglass",
                                button = GlasmioContentUnavailableAction("client_id を設定") {
                                    onRequestJamendoClientId()
                                },
                            ),
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }

                isLoading -> {
                    item(key = "search_loading") {
                        GlasmioContentUnavailableView(
                            configuration = GlasmioContentUnavailableConfiguration.loading("「$trimmedSubmitted」を検索中…"),
                            modifier = Modifier.padding(top = 36.dp),
                        )
                    }
                }

                errorMessage != null -> {
                    item(key = "search_error") {
                        GlasmioContentUnavailableView(
                            configuration = GlasmioContentUnavailableConfiguration(
                                text = "検索に失敗しました",
                                secondaryText = errorMessage,
                                systemName = "magnifyingglass",
                                button = GlasmioContentUnavailableAction("再試行") { retryNonce++ },
                            ),
                            modifier = Modifier.padding(top = 28.dp),
                        )
                    }
                }

                resultBundle != null -> {
                    val bundle = resultBundle!!
                    val hasAny = bundle.tracks.isNotEmpty() || bundle.albums.isNotEmpty() || bundle.archiveItems.isNotEmpty()
                    if (!hasAny) {
                        item(key = "search_no_results") {
                            GlasmioContentUnavailableView(
                                configuration = GlasmioContentUnavailableConfiguration.search(
                                    text = "「$trimmedSubmitted」の結果はありません",
                                    secondaryText = "別のキーワードや音楽ソースをお試しください。",
                                ),
                                modifier = Modifier.padding(top = 28.dp),
                            )
                        }
                    } else {
                        // iTunes albums carousel + Apple Music-style album rows
                        if (bundle.albums.isNotEmpty()) {
                            item(key = "search_albums_header") {
                                DiscoverySectionHeader(title = "アルバム")
                            }
                            item(key = "search_albums_row") {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(bundle.albums, key = { idx, alb -> "salb_${alb.id}_$idx" }) { _, album ->
                                        MediaTile(
                                            title = album.title,
                                            subtitle = album.artist,
                                            gradientSeed = album.id,
                                            artworkUrl = album.artworkUrl,
                                            width = 144.dp,
                                            onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                                        )
                                    }
                                }
                            }
                        }

                        // Internet Archive 2-column cover grid
                        if (bundle.archiveItems.isNotEmpty()) {
                            val rows = bundle.archiveItems.chunked(2)
                            item(key = "search_ia_header") {
                                DiscoverySectionHeader(title = "Internet Archive (${bundle.archiveItems.size})")
                            }
                            itemsIndexed(rows, key = { idx, _ -> "sia_row_$idx" }) { _, pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    pair.forEach { item ->
                                        MediaTile(
                                            title = item.title,
                                            subtitle = item.creator,
                                            gradientSeed = item.identifier,
                                            artworkUrl = item.artworkUrl,
                                            width = 160.dp,
                                            onClick = { onNavigate(LiquidMusicRoute.InternetArchiveDetail(item.identifier)) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Box(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // Songs list (matching Apple Music search screenshot)
                        if (bundle.tracks.isNotEmpty()) {
                            item(key = "search_tracks_header") {
                                DiscoverySectionHeader(
                                    title = if (bundle.source == SearchSource.ITUNES) "曲 (30秒プレビュー)" else "曲",
                                )
                            }
                            itemsIndexed(bundle.tracks, key = { idx, tr -> "str_${tr.id}_$idx" }) { idx, track ->
                                TrackRow(
                                    track = track,
                                    isCurrent = track.id == currentTrackId,
                                    isPlaying = isPlaying,
                                    isFavorite = track.id in favoriteIds,
                                    reduceMotion = reduceMotion,
                                    showTopSeparator = idx > 0,
                                    onClick = { onPlayQueue(bundle.tracks, idx) },
                                    isLoading = track.id == loadingTrackId,
                                    onPlayNext = { onPlayNext(track) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onOpenMenu = { bounds -> onOpenTrackMenu(track, bounds) },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }

                        // Quick album list rows at bottom when iTunes returns albums (like Apple Music screenshot)
                        if (bundle.albums.isNotEmpty() && bundle.tracks.isNotEmpty()) {
                            itemsIndexed(bundle.albums.take(4), key = { idx, alb -> "salbrow_${alb.id}_$idx" }) { _, album ->
                                SearchAlbumRow(
                                    album = album,
                                    onClick = { onNavigate(LiquidMusicRoute.ItunesAlbumDetail(album.resolvedCollectionId)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAlbumRow(
    album: Album,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 74.dp, end = 16.dp)
                .height(0.5.dp)
                .background(colors.separator),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrackArtwork(
                track = null,
                artworkUrlOverride = album.artworkUrl,
                seedOverride = album.id,
                modifier = Modifier.size(46.dp),
                cornerRadius = 8.dp,
                iconSize = 20.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "アルバム · ${album.artist}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = colors.secondaryContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LiquidIcon(
                symbol = GlassSymbol.Vector(LiquidMusicIcons.Chevr),
                contentDescription = null,
                size = 14.dp,
                tint = colors.secondaryContent,
            )
        }
    }
}
