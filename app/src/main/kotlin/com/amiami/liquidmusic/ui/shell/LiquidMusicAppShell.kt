package com.amiami.liquidmusic.ui.shell

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavEntry
import com.amiami.liquidmusic.BuildConfig
import com.amiami.liquidmusic.LiquidMusicContainer
import com.amiami.liquidmusic.data.repository.RadioRepository
import com.amiami.liquidmusic.data.update.GitHubReleaseInfo
import com.amiami.liquidmusic.data.update.UpdateCheckResult
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.ExternalUrlTrackFactory
import com.amiami.liquidmusic.domain.model.NavigationMode
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.system.AppShortcutsManager
import com.amiami.liquidmusic.system.ShortcutLaunchRequest
import com.amiami.liquidmusic.ui.components.AddExternalUrlDialog
import com.amiami.liquidmusic.ui.components.ArtworkImageLoader
import com.amiami.liquidmusic.ui.components.HiddenTracksSheet
import com.amiami.liquidmusic.ui.components.LiquidConfirmDialog
import com.amiami.liquidmusic.ui.components.LiquidInputDialog
import com.amiami.liquidmusic.ui.components.LiquidToastHost
import com.amiami.liquidmusic.ui.components.LocalArtworkImageLoader
import com.amiami.liquidmusic.ui.components.TrackContextMenuHost
import com.amiami.liquidmusic.ui.components.TrackInfoSheet
import com.amiami.liquidmusic.ui.components.TrackMenuRequest
import com.amiami.liquidmusic.ui.discovery.DiscoveryCatalog
import com.amiami.liquidmusic.ui.discovery.HomeScreen
import com.amiami.liquidmusic.ui.discovery.NewScreen
import com.amiami.liquidmusic.ui.discovery.RadioScreen
import com.amiami.liquidmusic.ui.discovery.SearchLandingScreen
import com.amiami.liquidmusic.ui.discovery.SearchResultsScreen
import com.amiami.liquidmusic.ui.discovery.SearchTriggerPolicy
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.library.FolderDetailScreen
import com.amiami.liquidmusic.ui.library.LibraryAlbumsScreen
import com.amiami.liquidmusic.ui.library.LibraryArtistsScreen
import com.amiami.liquidmusic.ui.library.LibraryDownloadsScreen
import com.amiami.liquidmusic.ui.library.LibraryTopScreen
import com.amiami.liquidmusic.ui.library.LibraryTrackListScreen
import com.amiami.liquidmusic.ui.library.MediaDetailScreen
import com.amiami.liquidmusic.ui.library.PlaylistContextMenuHost
import com.amiami.liquidmusic.ui.library.PlaylistDetailScreen
import com.amiami.liquidmusic.ui.library.PlaylistMenuRequest
import com.amiami.liquidmusic.ui.library.PlaylistsScreen
import com.amiami.liquidmusic.ui.navigation.DockKey
import com.amiami.liquidmusic.ui.navigation.LiquidMusicNavState
import com.amiami.liquidmusic.ui.navigation.LiquidMusicNavStateSaver
import com.amiami.liquidmusic.ui.navigation.LiquidMusicRoute
import com.amiami.liquidmusic.ui.navigation.TopTab
import com.amiami.liquidmusic.ui.nowplaying.EqualizerOverlay
import com.amiami.liquidmusic.ui.nowplaying.LyricOffsetOverlay
import com.amiami.liquidmusic.ui.nowplaying.NowPlayingOverlay
import com.amiami.liquidmusic.ui.nowplaying.NowPlayingStageMode
import com.amiami.liquidmusic.ui.settings.LibraryStatsSnapshot
import com.amiami.liquidmusic.ui.settings.SettingsOverlay
import com.amiami.liquidmusic.ui.settings.SettingsPage
import com.amiami.liquidmusic.ui.theme.ShellBackdropPolicy
import com.amiami.liquidmusic.ui.theme.ShellBackdropTarget
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import dev.liquiddroid.compose.GlassRecipe
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidTabHost
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassDimensions
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.rememberCrossWindowBackdrop
import io.github.neoruaa.glasmio.glass.rememberDetachedSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.rememberSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioAdaptiveNavigationScaffold
import io.github.neoruaa.glasmio.scaffold.GlasmioFloatingSearch
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderMotion
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderScrollState
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSpec
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationBackMenu
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationLayout
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationOperation
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationPhase
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScaffold
import io.github.neoruaa.glasmio.scaffold.GlasmioPageBody
import io.github.neoruaa.glasmio.scaffold.GlasmioPageTitle
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationBarBottomMargin
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationBarStyle
import io.github.neoruaa.glasmio.scaffold.glasmioNavigationScrollHint
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.scaffold.navigation.iosPopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosPredictivePopTransitionSpec
import io.github.neoruaa.glasmio.scaffold.navigation.iosTransitionSpec
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioAdaptiveNavigationState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioNavigationScrollState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioSearchTransition
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBarStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val TAB_ROOT_KEY = "__tab_root__"

@Immutable
private data class ShellPlaybackSummary(
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val lastErrorMessage: String? = null,
)

private class ScrollBundle(
    val listState: LazyListState,
    val collapseState: State<Float>,
    val edgeState: State<Float>,
) {
    val headerScrollState = GlasmioHeaderScrollState(
        collapseProgress = { collapseState.value },
        scrollEdgeProgress = { edgeState.value },
    )
}

@Composable
private fun rememberScrollBundle(): ScrollBundle {
    val list = rememberLazyListState()
    val collapse = rememberGlasmioHeaderCollapseState(list)
    val edge = rememberGlasmioHeaderScrollEdgeState(list)
    return remember(list, collapse, edge) { ScrollBundle(list, collapse, edge) }
}

/**
 * Phase 3 common application shell:
 * - Adaptive navigation (`LiquidDock` / `GlasmioNavigationBarWithTrailingItem` on phones < 600dp;
 *   `GlasmioTabBar` + `LiquidMusicSidebar` on tablets >= 600dp).
 * - Independent circular Search button morphing into `GlasmioFloatingSearch`.
 * - Floating Liquid Glass MiniPlayer (morphs into center gap on phone scroll-minimization).
 * - Smooth full-screen `NowPlayingOverlay` transition wired directly to Phase 2 controllers.
 * - Android 13+ `POST_NOTIFICATIONS` runtime permission request on first playback start.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiquidMusicAppShell(
    container: LiquidMusicContainer,
    settings: AppSettings,
    shortcutRequest: ShortcutLaunchRequest? = null,
    onConsumeShortcutRequest: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val isRtl = direction == LayoutDirection.Rtl
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Lightweight distinct playback slice prevents 250ms positionMs ticks from recomposing the whole shell
    val playbackSummary by remember(container.playbackController) {
        container.playbackController.state.map { s ->
            ShellPlaybackSummary(
                currentTrackId = s.currentTrack?.id,
                isPlaying = s.isPlaying,
                isBuffering = s.isBuffering,
                lastErrorMessage = s.lastErrorMessage,
            )
        }.distinctUntilChanged()
    }.collectAsState(initial = ShellPlaybackSummary())
    val libraryTracks by container.libraryRepository.observeLibraryTracks().collectAsState(emptyList())
    val recentTracks by container.libraryRepository.observeRecentTracks().collectAsState(emptyList())
    val topTracks by container.libraryRepository.observeTopTracks(50).collectAsState(emptyList())
    val playCounts by container.libraryRepository.observePlayCounts().collectAsState(emptyMap())
    val favoriteIds by container.libraryRepository.observeFavoriteIds().collectAsState(emptySet())
    val favoriteTracks by container.libraryRepository.observeFavoriteTracks().collectAsState(emptyList())
    val dislikedIds by container.libraryRepository.observeDislikedTrackIds().collectAsState(emptySet())
    val offlineRecords by container.libraryRepository.observeOfflineDownloads().collectAsState(emptyList())
    val activeDownloads by container.offlineDownloadManager.activeDownloads.collectAsState()
    val playlists by container.libraryRepository.observePlaylists().collectAsState(emptyList())
    val pins by container.libraryRepository.observePins().collectAsState(emptyList())
    val searchHistory by container.libraryRepository.observeSearchHistory().collectAsState(emptyList())
    val lyricOffsets by remember(container.libraryRepository) {
        container.libraryRepository.observeLyricOffsets()
    }.collectAsState(initial = emptyMap())

    val libraryStats = remember(
        libraryTracks.size,
        playlists.size,
        favoriteIds.size,
        recentTracks.size,
        offlineRecords.size,
        dislikedIds.size,
        playCounts,
    ) {
        LibraryStatsSnapshot(
            trackCount = libraryTracks.size,
            playlistCount = playlists.size,
            favoriteCount = favoriteIds.size,
            recentCount = recentTracks.size,
            offlineCount = offlineRecords.size,
            hiddenCount = dislikedIds.size,
            totalPlayCount = playCounts.values.sum(),
        )
    }

    val artworkLoader = remember(container.httpClient, context) {
        ArtworkImageLoader(container.httpClient, context)
    }

    LaunchedEffect(Unit) {
        container.outputSwitcherController.startObserving()
        container.playbackController.ensureServiceConnected()
    }

    // Android 13+ POST_NOTIFICATIONS runtime permission handling
    val snackbarHostState = remember { SnackbarHostState() }
    var hasPromptedNotifications by rememberSaveable { mutableStateOf(false) }
    var notificationGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationGranted = granted
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar("通知権限がオフのため、メディア通知が表示されない場合があります")
            }
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        notificationGranted = granted
        if (NotificationPermissionPolicy.shouldRequest(Build.VERSION.SDK_INT, granted, hasPromptedNotifications)) {
            hasPromptedNotifications = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Surface playback errors cleanly via glass Snackbar (reset dedupe key once cleared)
    var lastShownError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(playbackSummary.lastErrorMessage) {
        val msg = playbackSummary.lastErrorMessage
        if (msg.isNullOrBlank()) {
            lastShownError = null
        } else if (msg != lastShownError) {
            lastShownError = msg
            snackbarHostState.showSnackbar("再生できませんでした: $msg")
        }
    }

    // Navigation & overlays state
    var navState by rememberSaveable(stateSaver = LiquidMusicNavStateSaver) {
        val initialTab = TopTab.entries.firstOrNull { it.routeKey == settings.startupTab } ?: TopTab.HOME
        mutableStateOf(LiquidMusicNavState(activeTab = initialTab))
    }
    var appliedStartupTab by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings.startupTab) {
        if (!appliedStartupTab && shortcutRequest == null) {
            appliedStartupTab = true
            val preferred = TopTab.entries.firstOrNull { it.routeKey == settings.startupTab }
            if (preferred != null && navState.currentStack.size == 1 && !navState.isSearching && navState.activeTab != preferred) {
                navState = navState.selectTab(preferred)
            }
        }
    }
    var searchQuery by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    var submittedSearchQuery by rememberSaveable { mutableStateOf("") }
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var nowPlayingStageMode by rememberSaveable { mutableStateOf(NowPlayingStageMode.ARTWORK) }
    var equalizerOpen by rememberSaveable { mutableStateOf(false) }
    var lyricOffsetOpen by rememberSaveable { mutableStateOf(false) }
    var currentTrackHasLyrics by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsInitialPage by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
    var settingsOnRootPage by remember { mutableStateOf(true) }
    var startupUpdateRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var hasAutoCheckedUpdate by rememberSaveable { mutableStateOf(false) }
    var libraryManageMenuOpen by remember { mutableStateOf(false) }
    var libraryManageMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    var jamendoDialogOpen by rememberSaveable { mutableStateOf(false) }
    var addUrlDialogOpen by rememberSaveable { mutableStateOf(false) }
    var hiddenSheetOpen by rememberSaveable { mutableStateOf(false) }
    var clearHistoryConfirmOpen by rememberSaveable { mutableStateOf(false) }
    var createPlaylistDialogOpen by rememberSaveable { mutableStateOf(false) }
    var createPlaylistParentFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var createFolderDialogOpen by rememberSaveable { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<Playlist?>(null) }
    var deletePlaylistTarget by remember { mutableStateOf<Playlist?>(null) }
    var playlistMenuRequest by remember { mutableStateOf<PlaylistMenuRequest?>(null) }
    var importProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var loadingStationTerm by remember { mutableStateOf<String?>(null) }
    var loadingStationLabel by remember { mutableStateOf<String?>(null) }
    var selectedSearchSource by rememberSaveable { mutableStateOf(settings.defaultSearchSource) }
    var lastOnlineSource by rememberSaveable {
        mutableStateOf(DiscoveryCatalog.resolveOnlineSource(settings.defaultSearchSource))
    }
    var stationJob by remember { mutableStateOf<Job?>(null) }
    var menuRequest by remember { mutableStateOf<TrackMenuRequest?>(null) }
    var infoSheetTrack by remember { mutableStateOf<Track?>(null) }
    var newPlaylistSeedTrack by remember { mutableStateOf<Track?>(null) }
    var searchSubmitNonce by remember { mutableIntStateOf(0) }
    var searchBackdropNonce by remember { mutableIntStateOf(0) }

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            importProgress = 0 to uris.size
            try {
                val imported = container.localAudioImporter.importUris(
                    uris = uris,
                    unknownArtistLabel = "不明なアーティスト",
                    unknownAlbumLabel = "不明なアルバム",
                    onProgress = { done, total -> importProgress = done to total },
                )
                snackbarHostState.showSnackbar(
                    if (imported.isNotEmpty()) "${imported.size} 曲を取り込みました"
                    else "音声ファイルを取り込めませんでした",
                )
            } finally {
                importProgress = null
            }
        }
    }

    val loadingTrackId = if (playbackSummary.isBuffering) playbackSummary.currentTrackId else null
    val imeVisible = WindowInsets.isImeVisible

    val layout = ShellLayoutPolicy.resolveNavigationLayout(configuration.screenWidthDp, configuration.screenHeightDp)
    val isTablet = layout == GlasmioNavigationLayout.TopTabs
    val barStyle = glasmioNavigationBarStyle()
    val isHorizontalPhoneBar = !isTablet && barStyle == GlasmioNavigationBarStyle.Horizontal
    val sideMargin = ShellLayoutPolicy.phoneDockSideMarginDp(configuration.screenWidthDp, isHorizontalPhoneBar).dp

    val adaptiveState = rememberGlasmioAdaptiveNavigationState(
        initiallyExpanded = isTablet &&
            settings.navigationMode == NavigationMode.SIDEBAR &&
            configuration.screenWidthDp >= 840,
    )

    // Scroll bundles preserved per tab & per route
    val tabScrolls = TopTab.entries.associateWith { tab ->
        key(tab) { rememberScrollBundle() }
    }
    val searchLandingScroll = rememberScrollBundle()
    val detailScroll = rememberScrollBundle()
    val saveableHolder = rememberSaveableStateHolder()

    val currentScrollBundle = when {
        navState.isSearching && navState.currentStack.size == 1 -> searchLandingScroll
        navState.currentStack.size > 1 -> detailScroll
        else -> tabScrolls.getValue(navState.activeTab)
    }

    val navScrollState = rememberGlasmioNavigationScrollState(
        scrollState = currentScrollBundle.listState,
        enabled = !isTablet && !navState.isSearching && !nowPlayingOpen,
    )

    LaunchedEffect(navState.currentRoute.routeKey) {
        navScrollState.expand()
    }

    val detailStackKeys = remember(navState.currentStack) {
        if (navState.currentStack.size <= 1) {
            listOf(TAB_ROOT_KEY)
        } else {
            listOf(TAB_ROOT_KEY) + navState.currentStack.drop(1).map { it.routeKey }
        }
    }

    val selectedTabUpdated = rememberUpdatedState(navState.activeTab)
    val detailMotion = remember {
        GlasmioNavHeaderMotion(detailStackKeys.last()) { _, _, pop ->
            if (pop) GlasmioNavigationOperation.Pop else GlasmioNavigationOperation.Push
        }
    }
    val headerMotion = rememberShellHeaderMotion(detailMotion, navState.activeTab)

    // App-wide strictly acyclic Backdrop DAG (zero rememberCombinedBackdrop / zero self-sampling):
    //   sidebarBackdrop            <- GlasmioAdaptiveNavigationScaffold outer host (tablet only)
    //   contentBackdrop            <- GlasmioNavigationScaffold body (never shared with adaptive host)
    //   barBackdrop                <- 0.5x shared snapshot of contentBackdrop (dock, mini, top-right chrome, EQ when closed)
    //   dialogBackdrop             <- detached raster of barBackdrop (main-shell modals/menus)
    //   searchResultsBackdrop      <- SearchResultsScreen subtree only
    //   sharedSearchResultsBackdrop <- 0.5x shared snapshot of searchResultsBackdrop (search MiniPlayer)
    //   searchResultsModalBackdrop <- cross-window raster of searchResultsBackdrop
    //   searchLandingModalBackdrop <- cross-window raster of contentBackdrop
    //   nowPlayingBackdrop         <- NowPlayingOverlay background subtree only
    //   nowPlayingModalBackdrop    <- shared snapshot of nowPlayingBackdrop (menus/sheets over NowPlaying)
    //   settingsBackdrop           <- SettingsOverlay active page (phone) or right detail pane (tablet)
    //   settingsModalBackdrop      <- cross-window raster of settingsBackdrop (EQ/toasts/menus over Settings)
    val sidebarBackdrop = rememberLayerBackdrop()
    val contentBackdrop = rememberLayerBackdrop()
    val barBackdrop = rememberSharedGlassBackdrop(contentBackdrop, contentBackdrop)
    val dialogBackdrop = rememberDetachedSharedGlassBackdrop(barBackdrop) { true }
    // Dedicated live backdrop for search-mode MiniPlayer & menus (never composite stale barBackdrop underneath)
    val searchResultsBackdrop = rememberLayerBackdrop()
    val sharedSearchResultsBackdrop = rememberSharedGlassBackdrop(searchResultsBackdrop, searchResultsBackdrop)
    val searchResultsModalBackdrop = rememberCrossWindowBackdrop(searchResultsBackdrop)
    val searchLandingModalBackdrop = rememberCrossWindowBackdrop(contentBackdrop)
    // Dedicated backdrop recorded on NowPlayingOverlay so menus/sheets opened over it show the player background
    val nowPlayingBackdrop = rememberLayerBackdrop()
    val nowPlayingModalBackdrop = rememberSharedGlassBackdrop(nowPlayingBackdrop, nowPlayingBackdrop)
    // Dedicated backdrop recorded on SettingsOverlay so EQ/toasts opened from Settings blur Settings itself
    val settingsBackdrop = rememberLayerBackdrop()
    val settingsModalBackdrop = rememberCrossWindowBackdrop(settingsBackdrop)

    LaunchedEffect(navState.isSearching, selectedSearchSource, searchQuery.text, submittedSearchQuery) {
        if (navState.isSearching) {
            searchBackdropNonce++
        }
    }

    val bottomSystemInsets = WindowInsets.navigationBars.union(
        WindowInsets.displayCutout.only(WindowInsetsSides.Bottom),
    )
    val horizontalSystemInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal)
    val dockBottomMargin = glasmioNavigationBarBottomMargin(bottomSystemInsets)
    val bottomInsetDp = bottomSystemInsets.asPaddingValues().calculateBottomPadding()

    var measuredBottomChromeDp by remember { mutableFloatStateOf(0f) }
    val chromeMetrics = remember(
        isTablet,
        isHorizontalPhoneBar,
        navState.isSearching,
        bottomInsetDp,
        dockBottomMargin,
        measuredBottomChromeDp,
    ) {
        ChromeLayoutMetrics(
            isTablet = isTablet,
            isHorizontalPhoneBar = isHorizontalPhoneBar,
            isSearchActive = navState.isSearching,
            bottomSystemInsetDp = bottomInsetDp.value,
            dockBottomMarginDp = dockBottomMargin.value,
            measuredBottomChromeHeightDp = measuredBottomChromeDp,
        )
    }
    val bottomChromePadding = chromeMetrics.listBottomPaddingDp.dp

    val searchTransition = rememberGlasmioSearchTransition(navState.isSearching)
    var searchButtonBounds by remember(layout) { mutableStateOf<Rect?>(null) }

    // Actions wired directly to LiquidMusicContainer
    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        requestNotificationPermissionIfNeeded()
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        container.playbackController.playQueue(tracks, startIndex = safeIdx, autoPlay = true)
        val maxHistory = settings.maxPlayHistoryCount
        scope.launch { container.libraryRepository.recordPlay(tracks[safeIdx], maxHistory = maxHistory) }
    }

    fun playRadioStation(term: String, displayLabel: String) {
        requestNotificationPermissionIfNeeded()
        stationJob?.cancel()
        stationJob = scope.launch {
            loadingStationTerm = term
            loadingStationLabel = displayLabel
            try {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = runCatching { container.radioRepository.buildStation(term) }.getOrNull()
                if (result != null && result.tracks.isNotEmpty()) {
                    container.playbackController.setShuffle(true)
                    container.playbackController.playQueue(result.tracks, startIndex = 0, autoPlay = true)
                    container.libraryRepository.recordPlay(result.tracks.first(), maxHistory = settings.maxPlayHistoryCount)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("「$displayLabel」を再生中")
                } else {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar("ステーションの曲を取得できませんでした")
                }
            } finally {
                loadingStationTerm = null
                loadingStationLabel = null
            }
        }
    }

    // Keep dynamic App Shortcuts synchronized with pins and user preference
    LaunchedEffect(settings.dynamicShortcutsEnabled, pins) {
        AppShortcutsManager.syncDynamicShortcuts(
            context = context,
            enabled = settings.dynamicShortcutsEnabled,
            pins = pins,
            logger = container.diagnosticsLogger,
        )
    }

    // Handle incoming App Shortcut launch / deep-link intents
    LaunchedEffect(shortcutRequest) {
        val req = shortcutRequest ?: return@LaunchedEffect
        onConsumeShortcutRequest()
        settingsOpen = false
        nowPlayingOpen = false
        if (req.playPersonalMix) {
            playRadioStation(RadioRepository.PERSONAL_MIX_TOKEN, "マイステーション")
        } else if (!req.routeKey.isNullOrBlank()) {
            val targetRoute = LiquidMusicRoute.fromRouteKey(req.routeKey)
            navState = if (targetRoute == LiquidMusicRoute.Search) {
                navState.openSearch()
            } else {
                navState.navigate(targetRoute, fromSidebar = true)
            }
        }
    }

    // Automatic GitHub Releases update check on launch (respecting frequency & skipped version)
    LaunchedEffect(settings.autoUpdateCheckEnabled, settings.updateCheckFrequency) {
        if (hasAutoCheckedUpdate) return@LaunchedEffect
        if (!container.releaseUpdater.shouldAutoCheck(
                autoUpdateEnabled = settings.autoUpdateCheckEnabled,
                frequency = settings.updateCheckFrequency,
                lastCheckEpochMs = settings.lastUpdateCheckEpochMs,
            )
        ) {
            return@LaunchedEffect
        }
        hasAutoCheckedUpdate = true
        delay(2_500L)
        val result = container.releaseUpdater.checkForUpdate(
            currentVersion = BuildConfig.VERSION_NAME,
            skippedVersion = settings.skippedUpdateVersion,
            ignoreSkipped = false,
        )
        container.settingsDataStore.updateCacheAndUpdates(
            lastUpdateCheckEpochMs = System.currentTimeMillis(),
        )
        if (result is UpdateCheckResult.UpdateAvailable) {
            startupUpdateRelease = result.release
        }
    }

    fun startOfflineDownload(track: Track) {
        if (settings.wifiOnlyDownload && !container.networkPolicyChecker.isOnUnmeteredWifi()) {
            scope.launch {
                snackbarHostState.showSnackbar("「Wi-Fi のみオフライン DL」が有効です（Wi-Fi 接続時にお試しください）")
            }
            return
        }
        scope.launch {
            snackbarHostState.showSnackbar("「${track.title}」をオフライン保存中…")
            val result = container.offlineDownloadManager.downloadTrack(
                track = track,
                cacheArtwork = settings.cacheArtworkOffline,
            )
            if (result.isSuccess) {
                snackbarHostState.showSnackbar("「${track.title}」をオフライン保存しました")
            } else {
                snackbarHostState.showSnackbar("オフライン保存に失敗しました")
            }
        }
    }

    fun removeOfflineDownload(track: Track) {
        scope.launch {
            container.offlineDownloadManager.removeDownload(track.id)
            snackbarHostState.showSnackbar("「${track.title}」のダウンロードを削除しました")
        }
    }

    fun toggleDisliked(track: Track) {
        scope.launch {
            if (track.id in dislikedIds) {
                container.libraryRepository.unmarkDisliked(track.id)
                snackbarHostState.showSnackbar("非表示を解除しました")
            } else {
                container.libraryRepository.markDisliked(track.id)
                snackbarHostState.showSnackbar("おすすめを減らす / 非表示にしました")
            }
        }
    }

    fun togglePlaylistPin(playlist: Playlist) {
        val routeKey = if (playlist.isFolder) "folder:${playlist.id}" else "pl:${playlist.id}"
        scope.launch {
            val pinned = container.libraryRepository.togglePin(routeKey, playlist.name)
            snackbarHostState.showSnackbar(if (pinned) "ピン留めしました" else "ピンを外しました")
        }
    }

    fun selectSearchSource(source: SearchSource) {
        selectedSearchSource = source
        searchBackdropNonce++
        if (source != SearchSource.LIBRARY) {
            lastOnlineSource = source
            scope.launch { container.settingsDataStore.updateDefaultSearchSource(source) }
        }
    }

    fun submitSearchQuery(rawQuery: String) {
        val cleaned = rawQuery.replace("\r", "").replace("\n", "")
        if (cleaned != searchQuery.text) {
            searchQuery = TextFieldValue(cleaned, selection = TextRange(cleaned.length))
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val trimmed = cleaned.trim()
        submittedSearchQuery = trimmed
        if (trimmed.isNotEmpty()) {
            searchSubmitNonce++
            val maxSearch = settings.maxSearchHistoryCount
            scope.launch { container.libraryRepository.recordSearchQuery(trimmed, maxEntries = maxSearch) }
        }
    }

    fun togglePlayPause() {
        val snap = container.playbackController.state.value
        if (snap.currentTrack == null) {
            if (libraryTracks.isNotEmpty()) {
                playQueue(libraryTracks, 0)
            } else {
                playRadioStation(RadioRepository.PERSONAL_MIX_TOKEN, "マイステーション")
            }
            return
        }
        if (!snap.isPlaying) {
            requestNotificationPermissionIfNeeded()
        }
        container.playbackController.togglePlayPause()
    }

    fun addPlayNext(track: Track) {
        requestNotificationPermissionIfNeeded()
        container.playbackController.addPlayNext(listOf(track))
        scope.launch { snackbarHostState.showSnackbar("「${track.title}」を次に再生に追加しました") }
    }

    fun addPlayLast(track: Track) {
        requestNotificationPermissionIfNeeded()
        container.playbackController.addPlayLast(listOf(track))
        scope.launch { snackbarHostState.showSnackbar("「${track.title}」を最後に再生に追加しました") }
    }

    fun toggleFavorite(track: Track) {
        scope.launch {
            val nowFav = container.libraryRepository.toggleFavorite(track)
            snackbarHostState.showSnackbar(
                if (nowFav) "お気に入りに追加しました" else "お気に入りを解除しました",
            )
        }
    }

    fun selectDockKey(key: DockKey) {
        when (key) {
            DockKey.Search -> {
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                navState = navState.openSearch()
            }
            is DockKey.Tab -> {
                val tab = key.tab
                if (!navState.isSearching && navState.activeTab == tab && navState.currentStack.size == 1) {
                    navScrollState.expand()
                    val list = tabScrolls.getValue(tab).listState
                    if (list.canScrollBackward) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        scope.launch { list.animateScrollToItem(0) }
                    }
                } else {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    navState = navState.selectTab(tab)
                }
            }
        }
    }

    BackHandler(
        enabled = !nowPlayingOpen && !settingsOpen && !navState.isSearching && navState.currentStack.size == 1 && navState.canPop,
    ) {
        navState = navState.popBack()
    }

    val reduceMotion = settings.reduceMotion
    val shellGlassColors = LocalGlassColors.current
    // Pause occluded background equalizer animations while overlays cover the shell so
    // contentBackdrop is not invalidated at 60fps behind NowPlaying or Settings.
    val shellVisualPlaying = playbackSummary.isPlaying && !nowPlayingOpen && !settingsOpen

    val adaptiveShellContent: @Composable () -> Unit = {
                GlasmioFloatingSearch(
                    active = navState.isSearching,
                    query = searchQuery,
                    onQueryChange = { next ->
                        when {
                            next.text.isEmpty() -> {
                                searchQuery = next
                                submittedSearchQuery = ""
                            }
                            (next.text.contains('\n') || next.text.contains('\r')) && next.composition == null -> {
                                val cleaned = next.text.replace("\r", "").replace("\n", "")
                                searchQuery = next.copy(text = cleaned, selection = TextRange(cleaned.length))
                                submitSearchQuery(cleaned)
                            }
                            else -> {
                                // Strictly draft-only while typing: never trigger automatic searches
                                searchQuery = next
                            }
                        }
                    },
                    onSearch = { submitted -> submitSearchQuery(submitted) },
                    onDismiss = {
                        if (navState.isSearching) {
                            haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            submittedSearchQuery = ""
                            navState = navState.closeSearch()
                        }
                    },
                    placeholder = "アーティスト、曲、アルバム",
                    cancelLabel = "キャンセル",
                    modifier = Modifier.onPreviewKeyEvent { event ->
                        if (navState.isSearching &&
                            event.type == KeyEventType.KeyUp &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                            SearchTriggerPolicy.shouldTriggerHardwareEnter(searchQuery.composition != null)
                        ) {
                            submitSearchQuery(searchQuery.text)
                            true
                        } else {
                            false
                        }
                    },
                    backdrop = contentBackdrop,
                    sourceBoundsInWindow = searchButtonBounds,
                    transition = searchTransition,
                    resultsBottomSpacing = if (isTablet) 104.dp else 148.dp,
                    results = { resultsPadding ->
                        val resultsBg = MaterialTheme.colorScheme.background
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    @Suppress("UNUSED_VARIABLE")
                                    val rev = searchBackdropNonce
                                    drawContent()
                                }
                                .layerBackdrop(searchResultsBackdrop)
                                .trackBackdropPosition(searchResultsBackdrop)
                                .background(resultsBg),
                        ) {
                            SearchResultsScreen(
                                draftQuery = searchQuery.text,
                                submittedQuery = submittedSearchQuery,
                                searchHistory = searchHistory,
                                contentPadding = resultsPadding,
                                selectedSource = selectedSearchSource,
                                lastOnlineSource = lastOnlineSource,
                                jamendoClientId = settings.jamendoClientId,
                                catalogRepository = container.musicCatalogRepository,
                                currentTrackId = playbackSummary.currentTrackId,
                                loadingTrackId = loadingTrackId,
                                isPlaying = shellVisualPlaying,
                                favoriteIds = favoriteIds,
                                reduceMotion = reduceMotion,
                                submitNonce = searchSubmitNonce,
                                onVisualStateChanged = { searchBackdropNonce++ },
                                onSelectSource = ::selectSearchSource,
                                onCommitSearch = ::submitSearchQuery,
                                onRequestJamendoClientId = { jamendoDialogOpen = true },
                                onPlayQueue = { tracks, idx ->
                                    val q = searchQuery.text.trim()
                                    if (q.length >= 2) {
                                        scope.launch { container.libraryRepository.recordSearchQuery(q) }
                                    }
                                    playQueue(tracks, idx)
                                },
                                onPlayNext = ::addPlayNext,
                                onToggleFavorite = ::toggleFavorite,
                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                onNavigate = { route ->
                                    val q = searchQuery.text.trim()
                                    if (q.length >= 2) {
                                        scope.launch { container.libraryRepository.recordSearchQuery(q) }
                                    }
                                    navState = navState.closeSearch().navigate(route)
                                },
                            )
                        }
                    },
                ) {
                    GlasmioNavigationBackMenu(
                        backStack = navState.currentStack,
                        pageTitle = { it.titleJa },
                        backdrop = contentBackdrop,
                        onBackStackChange = { prefix -> navState = navState.popToPrefix(prefix) },
                    ) { backAction ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            GlasmioNavigationScaffold(
                                motion = headerMotion,
                                contentBackdrop = contentBackdrop,
                                header = { token ->
                                    val keyStr = token as String
                                    val isRoot = keyStr == TAB_ROOT_KEY
                                    val route = if (isRoot) {
                                        if (navState.isSearching) LiquidMusicRoute.Search else selectedTabUpdated.value.rootRoute()
                                    } else {
                                        LiquidMusicRoute.fromRouteKey(keyStr)
                                    }
                                    val scroll = if (isRoot) {
                                        if (navState.isSearching) searchLandingScroll else tabScrolls.getValue(selectedTabUpdated.value)
                                    } else {
                                        detailScroll
                                    }
                                    val leading = if (!isRoot) {
                                        listOf(GlasmioHeaderGroup("back", listOf(backAction(route))))
                                    } else {
                                        emptyList()
                                    }
                                    GlasmioHeaderSpec(
                                        title = route.titleJa,
                                        scrollState = scroll.headerScrollState,
                                        leading = leading,
                                        // Trailing settings button is hosted as an unobstructed >=48dp overlay sibling
                                        trailing = emptyList(),
                                    )
                                },
                                topBarPreferredWidth = if (isTablet) {
                                    460.dp
                                } else {
                                    null
                                },
                                topBar = if (!isTablet) {
                                    null
                                } else { availableWidth ->
                                    LiquidMusicTabletTopTabBar(
                                        items = TopTab.entries,
                                        selectedTab = navState.activeTab,
                                        isSearchSelected = navState.isSearching,
                                        sidebarToggleLabel = if (adaptiveState.sidebarExpanded) "サイドバーを隠す" else "サイドバーを表示",
                                        onSelectTab = { tab -> selectDockKey(DockKey.Tab(tab)) },
                                        onSelectSearch = { selectDockKey(DockKey.Search) },
                                        onSidebarToggle = {
                                            adaptiveState.toggleSidebar()
                                            scope.launch {
                                                container.settingsDataStore.updateNavigationMode(
                                                    if (adaptiveState.sidebarExpanded) NavigationMode.SIDEBAR else NavigationMode.TABS,
                                                )
                                            }
                                        },
                                        onSearchBoundsChanged = { bounds ->
                                            if (!navState.isSearching) searchButtonBounds = bounds
                                        },
                                        modifier = Modifier
                                            .widthIn(max = minOf(520.dp, (availableWidth - 64.dp).coerceAtLeast(240.dp)))
                                            .onGloballyPositioned { adaptiveState.tabBarBounds.value = it.boundsInWindow() },
                                    )
                                },
                            ) { scaffoldPadding ->
                                val drawDetail = rememberUpdatedState<@Composable (String) -> Unit> { keyStr ->
                                    val route = LiquidMusicRoute.fromRouteKey(keyStr)
                                    val bodyPadding = PaddingValues(
                                        top = scaffoldPadding.calculateTopPadding(),
                                        bottom = bottomChromePadding,
                                    )
                                    val isPinned = pins.any { it.route == route.routeKey }
                                    GlasmioPageBody(
                                        contentPadding = bodyPadding,
                                        scrollBarState = detailScroll.listState,
                                        topBarBlurProgress = { detailScroll.edgeState.value },
                                    ) { body ->
                                        val scrollMod = Modifier.nestedScroll(navScrollState.nestedScrollConnection)
                                        val toggleCurrentPin: () -> Unit = {
                                            scope.launch {
                                                val added = container.libraryRepository.togglePin(route.routeKey, route.titleJa)
                                                snackbarHostState.showSnackbar(
                                                    if (added) "ピン留めしました" else "ピンを外しました",
                                                )
                                            }
                                        }
                                        when (route) {
                                            LiquidMusicRoute.RecentAdded -> LibraryTrackListScreen(
                                                route = route,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                tracks = remember(libraryTracks) { libraryTracks.sortedByDescending { it.addedAt } },
                                                isPinned = isPinned,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onTogglePin = toggleCurrentPin,
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onRequestSafImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                                onRequestAddUrl = { addUrlDialogOpen = true },
                                                onRequestClearHistory = { clearHistoryConfirmOpen = true },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.PlayHistory -> LibraryTrackListScreen(
                                                route = route,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                tracks = recentTracks,
                                                isPinned = isPinned,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onTogglePin = toggleCurrentPin,
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onRequestSafImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                                onRequestAddUrl = { addUrlDialogOpen = true },
                                                onRequestClearHistory = { clearHistoryConfirmOpen = true },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.TopPlayed -> LibraryTrackListScreen(
                                                route = route,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                tracks = topTracks,
                                                isPinned = isPinned,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onTogglePin = toggleCurrentPin,
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onRequestSafImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                                onRequestAddUrl = { addUrlDialogOpen = true },
                                                onRequestClearHistory = { clearHistoryConfirmOpen = true },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.Songs -> LibraryTrackListScreen(
                                                route = route,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                tracks = remember(libraryTracks) { libraryTracks.sortedBy { it.title.lowercase() } },
                                                isPinned = isPinned,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onTogglePin = toggleCurrentPin,
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onRequestSafImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                                onRequestAddUrl = { addUrlDialogOpen = true },
                                                onRequestClearHistory = { clearHistoryConfirmOpen = true },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.Favorites -> LibraryTrackListScreen(
                                                route = route,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                tracks = favoriteTracks,
                                                isPinned = isPinned,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onTogglePin = toggleCurrentPin,
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onRequestSafImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                                onRequestAddUrl = { addUrlDialogOpen = true },
                                                onRequestClearHistory = { clearHistoryConfirmOpen = true },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.Artists -> LibraryArtistsScreen(
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                libraryTracks = libraryTracks,
                                                onNavigate = { target -> navState = navState.navigate(target) },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.Albums -> LibraryAlbumsScreen(
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                libraryTracks = libraryTracks,
                                                onNavigate = { target -> navState = navState.navigate(target) },
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.Downloads -> LibraryDownloadsScreen(
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                libraryTracks = libraryTracks,
                                                offlineRecords = offlineRecords,
                                                activeDownloads = activeDownloads,
                                                importProgress = importProgress,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                reduceMotion = reduceMotion,
                                                onRequestSafImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                                onRequestAddUrl = { addUrlDialogOpen = true },
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onRemoveOfflineDownload = ::removeOfflineDownload,
                                                onRetryDownload = ::startOfflineDownload,
                                                modifier = scrollMod,
                                            )
                                            LiquidMusicRoute.Playlists -> PlaylistsScreen(
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                playlists = playlists,
                                                libraryTracks = libraryTracks,
                                                favoriteCount = favoriteIds.size,
                                                onNavigate = { target -> navState = navState.navigate(target) },
                                                onRequestCreatePlaylist = {
                                                    createPlaylistParentFolderId = null
                                                    createPlaylistDialogOpen = true
                                                },
                                                onRequestCreateFolder = { createFolderDialogOpen = true },
                                                onOpenPlaylistMenu = { req -> playlistMenuRequest = req },
                                                modifier = scrollMod,
                                            )
                                            is LiquidMusicRoute.FolderDetail -> FolderDetailScreen(
                                                folderId = route.folderId,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                collapseProgress = { detailScroll.collapseState.value },
                                                playlists = playlists,
                                                libraryTracks = libraryTracks,
                                                isPinned = isPinned,
                                                onNavigate = { target -> navState = navState.navigate(target) },
                                                onRequestCreatePlaylistInFolder = { fid ->
                                                    createPlaylistParentFolderId = fid
                                                    createPlaylistDialogOpen = true
                                                },
                                                onOpenPlaylistMenu = { req -> playlistMenuRequest = req },
                                                onTogglePin = ::togglePlaylistPin,
                                                modifier = scrollMod,
                                            )
                                            is LiquidMusicRoute.PlaylistDetail -> PlaylistDetailScreen(
                                                playlistId = route.playlistId,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                playlists = playlists,
                                                libraryTracks = libraryTracks,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds, plId ->
                                                    menuRequest = TrackMenuRequest(tr, bounds, playlistId = plId)
                                                },
                                                onOpenPlaylistMenu = { req -> playlistMenuRequest = req },
                                                onReorderTracks = { plId, orderedIds ->
                                                    scope.launch {
                                                        container.libraryRepository.reorderPlaylistTracks(plId, orderedIds)
                                                    }
                                                },
                                                onRemoveTrack = { plId, trId ->
                                                    scope.launch {
                                                        container.libraryRepository.removeTrackFromPlaylist(plId, trId)
                                                        snackbarHostState.showSnackbar("プレイリストから削除しました")
                                                    }
                                                },
                                                modifier = scrollMod,
                                            )
                                            else -> MediaDetailScreen(
                                                route = route,
                                                listState = detailScroll.listState,
                                                contentPadding = body,
                                                isPinned = isPinned,
                                                libraryTracks = libraryTracks,
                                                playlists = playlists,
                                                catalogRepository = container.musicCatalogRepository,
                                                currentTrackId = playbackSummary.currentTrackId,
                                                loadingTrackId = loadingTrackId,
                                                isPlaying = shellVisualPlaying,
                                                favoriteIds = favoriteIds,
                                                dislikedIds = dislikedIds,
                                                activeDownloads = activeDownloads,
                                                reduceMotion = reduceMotion,
                                                onTogglePin = toggleCurrentPin,
                                                onAddTracksToLibrary = { tracks ->
                                                    scope.launch {
                                                        container.libraryRepository.addTracksToLibrary(tracks)
                                                        snackbarHostState.showSnackbar("${tracks.size} 曲をライブラリに追加しました")
                                                    }
                                                },
                                                onAddTracksToPlaylist = { plId, tracks ->
                                                    scope.launch {
                                                        container.libraryRepository.addTracksToPlaylist(plId, tracks)
                                                        snackbarHostState.showSnackbar("${tracks.size} 曲をプレイリストに追加しました")
                                                    }
                                                },
                                                onPlayQueue = ::playQueue,
                                                onPlayNext = ::addPlayNext,
                                                onPlayNextBatch = { tracks ->
                                                    requestNotificationPermissionIfNeeded()
                                                    container.playbackController.addPlayNext(tracks)
                                                    scope.launch { snackbarHostState.showSnackbar("${tracks.size} 曲を次に再生に追加しました") }
                                                },
                                                onPlayLastBatch = { tracks ->
                                                    requestNotificationPermissionIfNeeded()
                                                    container.playbackController.addPlayLast(tracks)
                                                    scope.launch { snackbarHostState.showSnackbar("${tracks.size} 曲を最後に再生に追加しました") }
                                                },
                                                onToggleFavorite = ::toggleFavorite,
                                                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                onNavigate = { target -> navState = navState.navigate(target) },
                                                modifier = scrollMod,
                                            )
                                        }
                                        GlasmioPageTitle(keyStr)
                                    }
                                }

                                GlasmioNavDisplay(
                                    backStack = detailStackKeys,
                                    motion = detailMotion,
                                    onBack = { navState = navState.popBack() },
                                    retainedTabKeys = setOf(TAB_ROOT_KEY),
                                    modifier = Modifier.fillMaxSize(),
                                    transitionSpec = {
                                        iosTransitionSpec<String>(direction, density.density).invoke(this)
                                    },
                                    popTransitionSpec = {
                                        iosPopTransitionSpec<String>(direction, density.density).invoke(this)
                                    },
                                    predictivePopTransitionSpec = { edge ->
                                        iosPredictivePopTransitionSpec<String>(direction, density.density).invoke(this, edge)
                                    },
                                ) { keyStr ->
                                    NavEntry(key = keyStr, contentKey = keyStr) {
                                        if (keyStr == TAB_ROOT_KEY) {
                                            if (navState.isSearching) {
                                                val searchBodyPadding = PaddingValues(
                                                    top = scaffoldPadding.calculateTopPadding(),
                                                    bottom = bottomChromePadding,
                                                )
                                                GlasmioPageBody(
                                                    contentPadding = searchBodyPadding,
                                                    scrollBarState = searchLandingScroll.listState,
                                                    topBarBlurProgress = { searchLandingScroll.edgeState.value },
                                                ) { body ->
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .drawWithContent {
                                                                @Suppress("UNUSED_VARIABLE")
                                                                val rev = searchBackdropNonce
                                                                drawContent()
                                                            }
                                                            .background(LocalGlassColors.current.groupedBackground),
                                                    ) {
                                                        SearchLandingScreen(
                                                            listState = searchLandingScroll.listState,
                                                            contentPadding = body,
                                                            selectedSource = selectedSearchSource,
                                                            lastOnlineSource = lastOnlineSource,
                                                            searchHistory = searchHistory,
                                                            libraryTracks = libraryTracks,
                                                            currentTrackId = playbackSummary.currentTrackId,
                                                            isPlaying = shellVisualPlaying,
                                                            favoriteIds = favoriteIds,
                                                            reduceMotion = reduceMotion,
                                                            onSelectSource = ::selectSearchSource,
                                                            onSelectQuery = { selectedQuery ->
                                                                searchQuery = TextFieldValue(
                                                                    selectedQuery,
                                                                    selection = TextRange(selectedQuery.length),
                                                                )
                                                                submitSearchQuery(selectedQuery)
                                                            },
                                                            onRemoveHistory = { q ->
                                                                scope.launch { container.libraryRepository.removeSearchQuery(q) }
                                                            },
                                                            onClearHistory = {
                                                                scope.launch { container.libraryRepository.clearSearchHistory() }
                                                            },
                                                            onPlayQueue = ::playQueue,
                                                            onPlayNext = ::addPlayNext,
                                                            onToggleFavorite = ::toggleFavorite,
                                                            onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                            loadingTrackId = loadingTrackId,
                                                        )
                                                    }
                                                    GlasmioPageTitle(TAB_ROOT_KEY)
                                                }
                                            } else {
                                                LiquidTabHost(
                                                    selected = navState.activeTab,
                                                ) { tab, _ ->
                                                    saveableHolder.SaveableStateProvider("tab_${tab.name}") {
                                                        val scroll = tabScrolls.getValue(tab)
                                                        val bodyPadding = PaddingValues(
                                                            top = scaffoldPadding.calculateTopPadding(),
                                                            bottom = bottomChromePadding,
                                                        )
                                                        GlasmioPageBody(
                                                            contentPadding = bodyPadding,
                                                            scrollBarState = scroll.listState,
                                                            topBarBlurProgress = { scroll.edgeState.value },
                                                        ) { body ->
                                                            when (tab) {
                                                                TopTab.HOME -> HomeScreen(
                                                                    listState = scroll.listState,
                                                                    contentPadding = body,
                                                                    collapseProgress = { scroll.collapseState.value },
                                                                    userName = settings.userName,
                                                                    homeFeedRepository = container.homeFeedRepository,
                                                                    catalogRepository = container.musicCatalogRepository,
                                                                    libraryRepository = container.libraryRepository,
                                                                    onPlayQueue = ::playQueue,
                                                                    onPlayStation = ::playRadioStation,
                                                                    onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                                    onNavigate = { route -> navState = navState.navigate(route) },
                                                                    loadingTrackId = loadingTrackId,
                                                                    loadingStationTerm = loadingStationTerm,
                                                                    dislikedIds = dislikedIds,
                                                                    recentTracks = recentTracks,
                                                                    topTracks = topTracks,
                                                                    playCounts = playCounts,
                                                                    modifier = Modifier.nestedScroll(navScrollState.nestedScrollConnection),
                                                                )
                                                                TopTab.NEW -> NewScreen(
                                                                    listState = scroll.listState,
                                                                    contentPadding = body,
                                                                    collapseProgress = { scroll.collapseState.value },
                                                                    catalogRepository = container.musicCatalogRepository,
                                                                    currentTrackId = playbackSummary.currentTrackId,
                                                                    isPlaying = shellVisualPlaying,
                                                                    favoriteIds = favoriteIds,
                                                                    reduceMotion = reduceMotion,
                                                                    onPlayQueue = ::playQueue,
                                                                    onPlayNext = ::addPlayNext,
                                                                    onToggleFavorite = ::toggleFavorite,
                                                                    onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                                    onNavigate = { route -> navState = navState.navigate(route) },
                                                                    loadingTrackId = loadingTrackId,
                                                                    modifier = Modifier.nestedScroll(navScrollState.nestedScrollConnection),
                                                                )
                                                                TopTab.RADIO -> RadioScreen(
                                                                    listState = scroll.listState,
                                                                    contentPadding = body,
                                                                    collapseProgress = { scroll.collapseState.value },
                                                                    onPlayStation = ::playRadioStation,
                                                                    loadingStationTerm = loadingStationTerm,
                                                                    modifier = Modifier.nestedScroll(navScrollState.nestedScrollConnection),
                                                                )
                                                                TopTab.LIBRARY -> {
                                                                    val dlOrLocalCount = remember(libraryTracks) {
                                                                        libraryTracks.count {
                                                                            it.isDownloaded || it.source == com.amiami.liquidmusic.domain.model.AudioSource.UPLOAD ||
                                                                                it.source == com.amiami.liquidmusic.domain.model.AudioSource.URL
                                                                        }
                                                                    }
                                                                    val activeDlCount = remember(activeDownloads) {
                                                                        activeDownloads.values.count { it.status == DownloadStatus.DOWNLOADING }
                                                                    }
                                                                    LibraryTopScreen(
                                                                        listState = scroll.listState,
                                                                        contentPadding = body,
                                                                        collapseProgress = { scroll.collapseState.value },
                                                                        libraryTracks = libraryTracks,
                                                                        recentTracks = recentTracks,
                                                                        topTracks = topTracks,
                                                                        favoriteIds = favoriteIds,
                                                                        playlists = playlists,
                                                                        pins = pins,
                                                                        downloadedOrLocalCount = dlOrLocalCount,
                                                                        activeDownloadCount = activeDlCount,
                                                                        loadingTrackId = loadingTrackId,
                                                                        onPlayQueue = ::playQueue,
                                                                        onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                                                                        onNavigate = { route -> navState = navState.navigate(route) },
                                                                        onUnpin = { routeKey ->
                                                                            scope.launch { container.libraryRepository.removePin(routeKey) }
                                                                        },
                                                                        modifier = Modifier.nestedScroll(navScrollState.nestedScrollConnection),
                                                                    )
                                                                }
                                                            }

                                                            // Subtle gradient fade under floating bottom bars on phone
                                                            if (!isTablet) {
                                                                val bg = MaterialTheme.colorScheme.background
                                                                val bottomFadeBrush = remember(bg) {
                                                                    Brush.verticalGradient(
                                                                        0f to bg.copy(alpha = 0f),
                                                                        0.60f to bg.copy(alpha = 0.22f),
                                                                        1f to bg.copy(alpha = 0.45f),
                                                                    )
                                                                }
                                                                Box(
                                                                    modifier = Modifier
                                                                        .align(Alignment.BottomCenter)
                                                                        .fillMaxWidth()
                                                                        .height(bottomChromePadding)
                                                                        .background(bottomFadeBrush),
                                                                )
                                                            }
                                                            GlasmioPageTitle(TAB_ROOT_KEY)
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            drawDetail.value(keyStr)
                                        }
                                    }
                                }
                            }

                            // Floating Liquid Glass bottom chrome (sibling OUTSIDE contentBackdrop!)
                            val searchMorphProgress by remember(searchTransition) {
                                derivedStateOf { searchTransition.progressState.value.coerceIn(0f, 1f) }
                            }
                            if (!isTablet && !nowPlayingOpen && !settingsOpen && (!navState.isSearching || searchMorphProgress < 1f)) {
                                GlasmioBackdropProvider(barBackdrop) {
                                    val needsSearchMorphLayer = navState.isSearching || searchMorphProgress > 0.001f
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .windowInsetsPadding(bottomSystemInsets)
                                            .windowInsetsPadding(horizontalSystemInsets)
                                            .padding(bottom = dockBottomMargin)
                                            .onSizeChanged { size ->
                                                if (navScrollState.compactProgress.value <= 0.01f && !navState.isSearching) {
                                                    val dpVal = with(density) { size.height.toDp().value }
                                                    if (dpVal > 0f) {
                                                        measuredBottomChromeDp = dpVal + bottomInsetDp.value + dockBottomMargin.value
                                                    }
                                                }
                                            }
                                            .then(
                                                if (needsSearchMorphLayer) {
                                                    Modifier.graphicsLayer {
                                                        val p = searchMorphProgress
                                                        alpha = 1f - p
                                                        val s = 1f - 0.06f * p
                                                        scaleX = s
                                                        scaleY = s
                                                        transformOrigin = TransformOrigin(if (isRtl) 0f else 1f, 1f)
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    ) {
                                        // 1. Phone bottom tab bar with detached circular Search button
                                        //    (LiquidPane shells + non-blackening frosted sliding pill)
                                        LiquidMusicPhoneBottomDock(
                                            items = TopTab.entries,
                                            selectedTab = navState.activeTab,
                                            isHorizontalStyle = isHorizontalPhoneBar,
                                            compactProgress = navScrollState.compactProgress,
                                            dockHeight = barStyle.surfaceHeight,
                                            onSelectTab = { tab -> selectDockKey(DockKey.Tab(tab)) },
                                            onSelectSearch = { selectDockKey(DockKey.Search) },
                                            onExpand = {
                                                navScrollState.expand()
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            },
                                            onSearchBoundsChanged = { bounds ->
                                                if (!navState.isSearching) {
                                                    searchButtonBounds = bounds
                                                }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .widthIn(max = 620.dp)
                                                .fillMaxWidth()
                                                .padding(horizontal = sideMargin)
                                                .glasmioNavigationScrollHint(navScrollState.scrollHintProgress),
                                        )

                                        // 2. Morphing Liquid Glass MiniPlayer (above dock when expanded;
                                        //    slides between left active-tab circle & right Search circle when compact)
                                        PhoneMorphingMiniPlayer(
                                            playbackStateFlow = container.playbackController.state,
                                            compactProgress = navScrollState.compactProgress,
                                            dockHeight = barStyle.surfaceHeight,
                                            sideMargin = sideMargin,
                                            pendingLabel = loadingStationLabel,
                                            onOpenNowPlaying = { nowPlayingOpen = true },
                                            onTogglePlayPause = ::togglePlayPause,
                                            onSkipNext = { container.playbackController.skipNext() },
                                            onSkipPrevious = { container.playbackController.skipPrevious() },
                                            modifier = Modifier.align(Alignment.BottomCenter),
                                        )
                                    }
                                }
                            } else if (isTablet && !navState.isSearching && !nowPlayingOpen && !settingsOpen) {
                                GlasmioBackdropProvider(barBackdrop) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .windowInsetsPadding(bottomSystemInsets)
                                            .padding(horizontal = 24.dp, vertical = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TabletFloatingMiniPlayer(
                                            playbackStateFlow = container.playbackController.state,
                                            pendingLabel = loadingStationLabel,
                                            onOpenNowPlaying = { nowPlayingOpen = true },
                                            onTogglePlayPause = ::togglePlayPause,
                                            onSkipNext = { container.playbackController.skipNext() },
                                            onSkipPrevious = { container.playbackController.skipPrevious() },
                                            onToggleShuffle = {
                                                val cur = container.playbackController.state.value.shuffleEnabled
                                                container.playbackController.setShuffle(!cur)
                                            },
                                            onCycleRepeat = {
                                                container.playbackController.cycleRepeatMode()
                                            },
                                        )
                                    }
                                }
                            }

                        }
                    }
                }
    }

    CompositionLocalProvider(
        LocalBottomChromePadding provides bottomChromePadding,
        LocalArtworkImageLoader provides artworkLoader,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Skip GlasmioAdaptiveNavigationScaffold on phones to avoid unused full-screen
            // LayerBackdrop + CrossWindowBackdrop + sidebar coordinator allocation per frame.
            if (isTablet) {
                GlasmioAdaptiveNavigationScaffold(
                    state = adaptiveState,
                    layout = layout,
                    contentBackdrop = sidebarBackdrop,
                    sidebar = {
                        LiquidMusicSidebar(
                            currentRoute = navState.currentRoute,
                            userName = settings.userName,
                            profileAvatarColorHex = settings.profileAvatarColorHex,
                            collapsedSections = settings.collapsedSections,
                            pins = pins,
                            playlists = playlists,
                            onNavigate = { route ->
                                navState = navState.navigate(route, fromSidebar = true)
                                if (configuration.screenWidthDp < 840) {
                                    adaptiveState.sidebarExpanded = false
                                }
                            },
                            onToggleSection = { sectionId, collapsed ->
                                scope.launch {
                                    container.settingsDataStore.setSectionCollapsed(sectionId, collapsed)
                                }
                            },
                            onRemovePin = { routeKey ->
                                scope.launch { container.libraryRepository.removePin(routeKey) }
                            },
                            onSwitchToTabs = {
                                adaptiveState.sidebarExpanded = false
                                scope.launch {
                                    container.settingsDataStore.updateNavigationMode(NavigationMode.TABS)
                                }
                            },
                            onOpenProfile = {
                                settingsInitialPage = SettingsPage.PROFILE
                                settingsOpen = true
                            },
                            onOpenSettings = {
                                settingsInitialPage = SettingsPage.ROOT
                                settingsOpen = true
                            },
                        )
                    },
                ) {
                    adaptiveShellContent()
                }
            } else {
                adaptiveShellContent()
            }

            // Search-mode MiniPlayer anchored directly above GlasmioFloatingSearch when keyboard is hidden
            val searchMiniVisible = navState.isSearching && !nowPlayingOpen && !settingsOpen && !equalizerOpen && !imeVisible
            val searchToolbarHeight = LocalGlassDimensions.current.iconButtonSize
            val activeSearchMiniBackdrop = if (searchQuery.text.isNotEmpty()) {
                sharedSearchResultsBackdrop
            } else {
                barBackdrop
            }
            AnimatedVisibility(
                visible = searchMiniVisible,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(15f),
            ) {
                GlasmioBackdropProvider(activeSearchMiniBackdrop) {
                    if (isTablet) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(bottomSystemInsets)
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TabletFloatingMiniPlayer(
                                playbackStateFlow = container.playbackController.state,
                                pendingLabel = loadingStationLabel,
                                onOpenNowPlaying = { nowPlayingOpen = true },
                                onTogglePlayPause = ::togglePlayPause,
                                onSkipNext = { container.playbackController.skipNext() },
                                onSkipPrevious = { container.playbackController.skipPrevious() },
                                onToggleShuffle = {
                                    val cur = container.playbackController.state.value.shuffleEnabled
                                    container.playbackController.setShuffle(!cur)
                                },
                                onCycleRepeat = {
                                    container.playbackController.cycleRepeatMode()
                                },
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(bottomSystemInsets)
                                .windowInsetsPadding(horizontalSystemInsets)
                                .padding(
                                    start = sideMargin,
                                    end = sideMargin,
                                    bottom = dockBottomMargin + searchToolbarHeight + 10.dp,
                                ),
                        ) {
                            SearchFloatingMiniPlayer(
                                playbackStateFlow = container.playbackController.state,
                                pendingLabel = loadingStationLabel,
                                onOpenNowPlaying = { nowPlayingOpen = true },
                                onTogglePlayPause = ::togglePlayPause,
                                onSkipNext = { container.playbackController.skipNext() },
                                onSkipPrevious = { container.playbackController.skipPrevious() },
                            )
                        }
                    }
                }
            }

            // Root-level unobstructed top-right Liquid Glass action row (aligned on identical centerline)
            if (!navState.isSearching && !nowPlayingOpen && !settingsOpen && !equalizerOpen) {
                val showLibraryPill = navState.activeTab == TopTab.LIBRARY && navState.currentStack.size == 1
                GlasmioBackdropProvider(barBackdrop) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .zIndex(20f)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End),
                            )
                            .padding(top = 10.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (showLibraryPill) {
                            Box(
                                modifier = Modifier.height(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LiquidPane(
                                    recipe = GlassRecipe.RegularSmall,
                                    shape = CircleShape,
                                    modifier = Modifier.height(44.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    role = Role.Button,
                                                    onClickLabel = "新規プレイリストを作成",
                                                ) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                    createPlaylistParentFolderId = null
                                                    createPlaylistDialogOpen = true
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LiquidIcon(
                                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Pladd),
                                                contentDescription = "新規プレイリスト",
                                                size = 20.dp,
                                                tint = LocalGlassColors.current.content,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .onGloballyPositioned { libraryManageMenuAnchor = it.boundsInWindow() }
                                                .clip(CircleShape)
                                                .clickable(
                                                    role = Role.Button,
                                                    onClickLabel = "ライブラリ管理",
                                                ) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                    libraryManageMenuOpen = true
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LiquidIcon(
                                                symbol = GlassSymbol.Vector(LiquidMusicIcons.Checklist),
                                                contentDescription = "ライブラリ管理",
                                                size = 19.dp,
                                                tint = LocalGlassColors.current.content,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val showProfileChip = navState.activeTab == TopTab.HOME && navState.currentStack.size == 1 && !navState.isSearching
                        if (showProfileChip) {
                            val avatarColor = parseAccentColor(settings.profileAvatarColorHex)
                            val initial = settings.userName.trim().firstOrNull()?.uppercaseChar()?.toString()
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = "アカウントとプロファイル",
                                    ) {
                                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                        settingsInitialPage = SettingsPage.PROFILE
                                        settingsOpen = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(avatarColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (initial != null) {
                                        androidx.compose.material3.Text(
                                            text = initial,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                            ),
                                            color = androidx.compose.ui.graphics.Color.White,
                                        )
                                    } else {
                                        LiquidIcon(
                                            symbol = GlassSymbol.Vector(Heroicons.Solid.User),
                                            contentDescription = "プロファイル",
                                            size = 18.dp,
                                            tint = androidx.compose.ui.graphics.Color.White,
                                        )
                                    }
                                }
                            }
                        }

                        LiquidPane(
                            recipe = GlassRecipe.RegularSmall,
                            shape = CircleShape,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                container.diagnosticsLogger.info("Settings button tapped")
                                settingsInitialPage = SettingsPage.ROOT
                                settingsOpen = true
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(Heroicons.Solid.Cog6Tooth),
                                contentDescription = "設定",
                                size = 20.dp,
                                tint = LocalGlassColors.current.content,
                            )
                        }
                    }
                }
            }

            // Full-screen Now Playing overlay (records its own backdrop for menus/sheets above it)
            NowPlayingOverlay(
                visible = nowPlayingOpen,
                stageMode = nowPlayingStageMode,
                onStageModeChange = { mode -> nowPlayingStageMode = mode },
                surfaceBackdrop = nowPlayingBackdrop,
                playbackStateFlow = container.playbackController.state,
                audioEffectStateFlow = container.audioEffectController.state,
                outputDeviceFlow = container.outputSwitcherController.currentDevice,
                lyricsRepository = container.lyricsRepository,
                lyricOffsetsFlow = remember(container.libraryRepository) {
                    container.libraryRepository.observeLyricOffsets()
                },
                readLivePositionMs = { container.playbackController.getLivePositionMs() },
                favoriteIds = favoriteIds,
                reduceMotion = reduceMotion,
                settings = settings,
                onDismiss = {
                    menuRequest = null
                    lyricOffsetOpen = false
                    nowPlayingOpen = false
                },
                onTogglePlayPause = ::togglePlayPause,
                onSkipNext = { container.playbackController.skipNext() },
                onSkipPrevious = { container.playbackController.skipPrevious() },
                onSeekTo = { ms -> container.playbackController.seekTo(ms) },
                onToggleShuffle = {
                    val cur = container.playbackController.state.value.shuffleEnabled
                    container.playbackController.setShuffle(!cur)
                },
                onCycleRepeat = { container.playbackController.cycleRepeatMode() },
                onToggleAutoplay = {
                    val cur = container.playbackController.state.value.autoplayEnabled
                    container.playbackController.setAutoplayEnabled(!cur)
                },
                onToggleCrossfade = {
                    val cur = container.playbackController.state.value.crossfadeEnabled
                    container.playbackController.setCrossfadeEnabled(!cur)
                },
                onToggleFavorite = ::toggleFavorite,
                onOpenTrackMenu = { tr, bounds -> menuRequest = TrackMenuRequest(tr, bounds) },
                onGoToArtist = { artist ->
                    navState = navState.navigate(LiquidMusicRoute.ArtistDetail(artist))
                },
                onShowOutputSwitcher = { container.outputSwitcherController.showOutputSwitcher(context) },
                onOpenEqualizerSheet = { equalizerOpen = true },
                onLyricsAvailabilityChanged = { trackId, hasLyrics ->
                    if (trackId == playbackSummary.currentTrackId) {
                        currentTrackHasLyrics = hasLyrics
                    }
                },
                onPlayQueueItem = { index ->
                    playQueue(container.playbackController.state.value.queue, index)
                },
                onMoveQueueItem = { fromIndex, toIndex ->
                    container.playbackController.moveQueueItem(fromIndex, toIndex)
                },
                onRemoveQueueItem = { index ->
                    container.playbackController.removeQueueItem(index)
                },
                onClearUpcoming = { container.playbackController.clearUpcoming() },
                onStartDemoPlayback = {
                    playRadioStation(RadioRepository.PERSONAL_MIX_TOKEN, "マイステーション")
                },
            )

            // Compact live lyrics timing offset overlay (launched from TrackContextMenu)
            val activeTrackIdForOffset = playbackSummary.currentTrackId
            val currentLyricOffsetSec = activeTrackIdForOffset?.let { lyricOffsets[it] } ?: 0.0
            LyricOffsetOverlay(
                visible = lyricOffsetOpen && nowPlayingOpen && activeTrackIdForOffset != null,
                backdrop = nowPlayingBackdrop,
                offsetSec = currentLyricOffsetSec,
                reduceMotion = reduceMotion,
                onAdjustOffset = { delta ->
                    activeTrackIdForOffset?.let { tid ->
                        scope.launch { container.libraryRepository.adjustLyricOffset(tid, delta) }
                    }
                },
                onResetOffset = {
                    activeTrackIdForOffset?.let { tid ->
                        scope.launch { container.libraryRepository.resetLyricOffset(tid) }
                    }
                },
                onDismiss = { lyricOffsetOpen = false },
            )

            // In-window Liquid Glass Equalizer, Auto-Headroom, BassBoost, Loudness & Virtualizer sheet
            val equalizerBackdropTarget = ShellBackdropPolicy.resolveEqualizerBackdropTarget(
                nowPlayingOpen = nowPlayingOpen,
                settingsOpen = settingsOpen,
            )
            val equalizerBackdrop = when (equalizerBackdropTarget) {
                ShellBackdropTarget.SETTINGS -> settingsBackdrop
                ShellBackdropTarget.NOW_PLAYING -> nowPlayingBackdrop
                else -> barBackdrop
            }
            EqualizerOverlay(
                visible = equalizerOpen,
                backdrop = equalizerBackdrop,
                audioEffectStateFlow = container.audioEffectController.state,
                reduceMotion = reduceMotion,
                onDismiss = { equalizerOpen = false },
                onSetAutoHeadroomEnabled = { enabled ->
                    container.audioEffectController.setAutoHeadroomEnabled(enabled)
                },
                onSetEqualizerEnabled = { enabled ->
                    container.audioEffectController.setEqualizerEnabled(enabled)
                },
                onSelectPreset = { preset ->
                    container.audioEffectController.setEqualizerPreset(preset)
                },
                onSetBandLevel = { idx, levelMb ->
                    container.audioEffectController.setBandLevel(idx, levelMb, persist = false)
                },
                onResetEqualizer = {
                    container.audioEffectController.resetEqualizer()
                },
                onSetBassBoostEnabled = { enabled ->
                    container.audioEffectController.setBassBoostEnabled(enabled)
                },
                onSetBassBoostStrength = { strength ->
                    container.audioEffectController.setBassBoostStrength(strength, persist = false)
                },
                onSetLoudnessEnabled = { enabled ->
                    container.audioEffectController.setLoudnessEnhancerEnabled(enabled)
                },
                onSetLoudnessGain = { gainMb ->
                    container.audioEffectController.setLoudnessTargetGain(gainMb, persist = false)
                },
                onSetVirtualizerEnabled = { enabled ->
                    container.audioEffectController.setVirtualizerEnabled(enabled)
                },
                onSetVirtualizerStrength = { strength ->
                    container.audioEffectController.setVirtualizerStrength(strength, persist = false)
                },
                onCommitEffects = {
                    container.audioEffectController.persistCurrentEffects()
                },
            )

            // Phase 7 full iOS 26-style Settings overlay (2-pane on tablets, drill-down on phones)
            // Records its active surface into settingsBackdrop so EQ/toasts blur Settings itself.
            SettingsOverlay(
                visible = settingsOpen,
                initialPage = settingsInitialPage,
                surfaceBackdrop = settingsBackdrop,
                container = container,
                settings = settings,
                pins = pins,
                stats = libraryStats,
                notificationGranted = notificationGranted,
                reduceMotion = reduceMotion,
                onDismiss = { settingsOpen = false },
                onShowMessage = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        hasPromptedNotifications = true
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onOpenEqualizer = { equalizerOpen = true },
                onRequestLocalImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                onRequestAddUrl = { addUrlDialogOpen = true },
                onOpenHiddenTracks = { hiddenSheetOpen = true },
                onCurrentPageChanged = { page -> settingsOnRootPage = page == SettingsPage.ROOT },
            )

            // Modals, cascading context menu, and toasts sample the active surface
            val activeModalTarget = ShellBackdropPolicy.resolveModalBackdropTarget(
                nowPlayingOpen = nowPlayingOpen,
                settingsOpen = settingsOpen,
                isSearching = navState.isSearching,
                hasSearchQuery = searchQuery.text.isNotEmpty(),
            )
            val activeModalBackdrop = when (activeModalTarget) {
                ShellBackdropTarget.SETTINGS -> settingsModalBackdrop
                ShellBackdropTarget.NOW_PLAYING -> nowPlayingModalBackdrop
                ShellBackdropTarget.SEARCH_RESULTS -> searchResultsModalBackdrop
                ShellBackdropTarget.MAIN_CONTENT -> searchLandingModalBackdrop
                ShellBackdropTarget.MAIN_BAR -> dialogBackdrop
            }
            val toastTarget = ShellBackdropPolicy.resolveToastBackdropTarget(
                nowPlayingOpen = nowPlayingOpen,
                settingsOpen = settingsOpen,
                isSearching = navState.isSearching,
                hasSearchQuery = searchQuery.text.isNotEmpty(),
            )
            val toastBackdrop = when (toastTarget) {
                ShellBackdropTarget.SETTINGS -> settingsBackdrop
                ShellBackdropTarget.NOW_PLAYING -> nowPlayingBackdrop
                ShellBackdropTarget.SEARCH_RESULTS -> searchResultsBackdrop
                ShellBackdropTarget.MAIN_CONTENT -> contentBackdrop
                ShellBackdropTarget.MAIN_BAR -> barBackdrop
            }
            val toastBottomPadding = when {
                settingsOpen -> if (settingsOnRootPage) bottomInsetDp + 84.dp else bottomInsetDp + 24.dp
                nowPlayingOpen -> bottomInsetDp + 28.dp
                navState.isSearching -> dockBottomMargin + bottomInsetDp + searchToolbarHeight + (if (searchMiniVisible) 78.dp else 18.dp)
                else -> (bottomChromePadding - 12.dp).coerceAtLeast(16.dp)
            }
            val toastColors = if (nowPlayingOpen && !settingsOpen) {
                defaultGlassColors(isDark = true, accent = shellGlassColors.accent)
            } else {
                shellGlassColors
            }
            GlasmioBackdropProvider(toastBackdrop) {
                CompositionLocalProvider(LocalGlassColors provides toastColors) {
                    LiquidToastHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(30f)
                            .padding(bottom = toastBottomPadding),
                    )
                }
            }

            val modalColors = toastColors
            CompositionLocalProvider(
                LocalBlurBackdrop provides activeModalBackdrop,
                LocalGlassColors provides modalColors,
            ) {
                val activeMenu = menuRequest
                if (activeMenu != null) {
                    val isInLibrary = libraryTracks.any { it.id == activeMenu.track.id }
                    val isDownloaded = libraryTracks.any { it.id == activeMenu.track.id && it.isDownloaded }
                    val isDownloading = activeDownloads[activeMenu.track.id]?.status == DownloadStatus.DOWNLOADING
                    TrackContextMenuHost(
                        request = activeMenu,
                        isFavorite = activeMenu.track.id in favoriteIds,
                        isInLibrary = isInLibrary,
                        isDownloaded = isDownloaded,
                        isDownloading = isDownloading,
                        isDisliked = activeMenu.track.id in dislikedIds,
                        playlists = playlists,
                        onDismiss = { menuRequest = null },
                        onToggleFavorite = ::toggleFavorite,
                        onPlayNext = ::addPlayNext,
                        onPlayLast = ::addPlayLast,
                        onAddToPlaylist = { playlistId, track ->
                            scope.launch {
                                container.libraryRepository.addTrackToPlaylist(playlistId, track)
                                snackbarHostState.showSnackbar("プレイリストに追加しました")
                            }
                        },
                        onRemoveFromPlaylist = { playlistId, track ->
                            scope.launch {
                                container.libraryRepository.removeTrackFromPlaylist(playlistId, track.id)
                                snackbarHostState.showSnackbar("プレイリストから削除しました")
                            }
                        },
                        onRequestNewPlaylist = { track -> newPlaylistSeedTrack = track },
                        onGoToArtist = { track ->
                            nowPlayingOpen = false
                            navState = navState.navigate(LiquidMusicRoute.ArtistDetail(track.artist))
                        },
                        onGoToAlbum = { track ->
                            nowPlayingOpen = false
                            val target = if (!track.collectionId.isNullOrBlank()) {
                                LiquidMusicRoute.ItunesAlbumDetail(track.collectionId.removePrefix("ialbum:"))
                            } else {
                                LiquidMusicRoute.LocalAlbumDetail("${track.artist}|${track.album}")
                            }
                            navState = navState.navigate(target)
                        },
                        onShowInfo = { track -> infoSheetTrack = track },
                        onDownloadOffline = ::startOfflineDownload,
                        onRemoveDownload = ::removeOfflineDownload,
                        onToggleDisliked = ::toggleDisliked,
                        onAddToLibrary = { track ->
                            scope.launch {
                                container.libraryRepository.addToLibrary(track)
                                snackbarHostState.showSnackbar("ライブラリに追加しました")
                            }
                        },
                        onRemoveFromLibrary = { track ->
                            scope.launch {
                                container.libraryRepository.removeFromLibrary(track.id)
                                snackbarHostState.showSnackbar("ライブラリから削除しました")
                            }
                        },
                        showLyricsAction = activeMenu.track.id == playbackSummary.currentTrackId &&
                            (nowPlayingOpen || currentTrackHasLyrics),
                        isLyricsVisible = nowPlayingOpen && nowPlayingStageMode == NowPlayingStageMode.LYRICS,
                        onShowLyrics = {
                            if (nowPlayingOpen && nowPlayingStageMode == NowPlayingStageMode.LYRICS) {
                                nowPlayingStageMode = NowPlayingStageMode.ARTWORK
                            } else {
                                nowPlayingOpen = true
                                nowPlayingStageMode = NowPlayingStageMode.LYRICS
                            }
                        },
                        showLyricTimingAction = activeMenu.track.id == playbackSummary.currentTrackId &&
                            (nowPlayingOpen || currentTrackHasLyrics),
                        lyricOffsetSec = currentLyricOffsetSec,
                        onOpenLyricTiming = {
                            nowPlayingOpen = true
                            nowPlayingStageMode = NowPlayingStageMode.LYRICS
                            lyricOffsetOpen = true
                        },
                    )
                }

                if (libraryManageMenuOpen) {
                    val libMenuItems = remember(dislikedIds.size) {
                        buildList {
                            add(
                                GlasmioCascadingMenuItem(
                                    title = "音声ファイルを取込",
                                    systemName = "arrow.up.doc",
                                    onClick = { safImportLauncher.launch(arrayOf("audio/*")) },
                                ),
                            )
                            add(
                                GlasmioCascadingMenuItem(
                                    title = "外部 URL を追加",
                                    systemName = "link",
                                    onClick = { addUrlDialogOpen = true },
                                ),
                            )
                            add(
                                GlasmioCascadingMenuItem(
                                    title = "新規フォルダを作成",
                                    systemName = "folder.badge.plus",
                                    onClick = { createFolderDialogOpen = true },
                                ),
                            )
                            add(
                                GlasmioCascadingMenuItem(
                                    title = "イコライザー・音質設定",
                                    systemName = "slider.horizontal.3",
                                    separatorBefore = true,
                                    onClick = { equalizerOpen = true },
                                ),
                            )
                            if (dislikedIds.isNotEmpty()) {
                                add(
                                    GlasmioCascadingMenuItem(
                                        title = "非表示の曲 (${dislikedIds.size})",
                                        systemName = "eye.slash",
                                        onClick = { hiddenSheetOpen = true },
                                    ),
                                )
                            }
                        }
                    }
                    GlasmioCascadingMenu(
                        anchorBounds = libraryManageMenuAnchor,
                        items = libMenuItems,
                        title = "ライブラリ管理",
                        expandedDescription = "展開済み",
                        collapsedDescription = "折りたたまれました",
                        onDismiss = { libraryManageMenuOpen = false },
                        backdrop = activeModalBackdrop,
                        useAccentIcons = false,
                    )
                }

                PlaylistContextMenuHost(
                    request = playlistMenuRequest,
                    allPlaylists = playlists,
                    pins = pins,
                    onDismiss = { playlistMenuRequest = null },
                    onTogglePin = ::togglePlaylistPin,
                    onRequestRename = { pl -> renamePlaylistTarget = pl },
                    onMoveToFolder = { plId, folderId ->
                        scope.launch {
                            container.libraryRepository.movePlaylistToFolder(plId, folderId)
                            snackbarHostState.showSnackbar(
                                if (folderId == null) "フォルダから出しました" else "フォルダへ移動しました",
                            )
                        }
                    },
                    onRequestDelete = { pl -> deletePlaylistTarget = pl },
                )

                TrackInfoSheet(
                    track = infoSheetTrack,
                    onDismiss = { infoSheetTrack = null },
                )

                HiddenTracksSheet(
                    visible = hiddenSheetOpen,
                    tracks = remember(dislikedIds, libraryTracks, recentTracks) {
                        val allById = (libraryTracks + recentTracks).associateBy { it.id }
                        dislikedIds.mapNotNull { allById[it] }
                    },
                    onRestore = { track ->
                        scope.launch {
                            container.libraryRepository.unmarkDisliked(track.id)
                            snackbarHostState.showSnackbar("非表示を解除しました")
                        }
                    },
                    onDismiss = { hiddenSheetOpen = false },
                )

                LiquidInputDialog(
                    visible = newPlaylistSeedTrack != null,
                    title = "新規プレイリスト",
                    placeholder = "プレイリスト名",
                    onDismiss = { newPlaylistSeedTrack = null },
                    onConfirm = { name ->
                        val seed = newPlaylistSeedTrack
                        newPlaylistSeedTrack = null
                        if (seed != null && name.isNotBlank()) {
                            scope.launch {
                                container.libraryRepository.createPlaylist(
                                    name = name,
                                    initialTracks = listOf(seed),
                                )
                                snackbarHostState.showSnackbar("「$name」を作成しました")
                            }
                        }
                    },
                )

                LiquidInputDialog(
                    visible = createPlaylistDialogOpen,
                    title = "新規プレイリスト",
                    placeholder = "プレイリスト名",
                    onDismiss = { createPlaylistDialogOpen = false },
                    onConfirm = { name ->
                        val parentId = createPlaylistParentFolderId
                        createPlaylistDialogOpen = false
                        createPlaylistParentFolderId = null
                        if (name.isNotBlank()) {
                            scope.launch {
                                container.libraryRepository.createPlaylist(
                                    name = name,
                                    parentFolderId = parentId,
                                )
                                snackbarHostState.showSnackbar("「$name」を作成しました")
                            }
                        }
                    },
                )

                LiquidInputDialog(
                    visible = createFolderDialogOpen,
                    title = "新規フォルダ",
                    placeholder = "フォルダ名",
                    onDismiss = { createFolderDialogOpen = false },
                    onConfirm = { name ->
                        createFolderDialogOpen = false
                        if (name.isNotBlank()) {
                            scope.launch {
                                container.libraryRepository.createFolder(name = name)
                                snackbarHostState.showSnackbar("フォルダ「$name」を作成しました")
                            }
                        }
                    },
                )

                val renameTarget = renamePlaylistTarget
                LiquidInputDialog(
                    visible = renameTarget != null,
                    title = "名前を変更",
                    placeholder = "新しい名前",
                    initialValue = renameTarget?.name.orEmpty(),
                    onDismiss = { renamePlaylistTarget = null },
                    onConfirm = { name ->
                        val target = renamePlaylistTarget
                        renamePlaylistTarget = null
                        if (target != null && name.isNotBlank()) {
                            scope.launch {
                                container.libraryRepository.renamePlaylistOrFolder(target.id, name)
                                snackbarHostState.showSnackbar("名前を変更しました")
                            }
                        }
                    },
                )

                val deleteTarget = deletePlaylistTarget
                LiquidConfirmDialog(
                    visible = deleteTarget != null,
                    title = if (deleteTarget?.isFolder == true) "フォルダを削除しますか？" else "プレイリストを削除しますか？",
                    message = if (deleteTarget?.isFolder == true) {
                        "「${deleteTarget.name}」を削除します。中のプレイリストは削除されずトップへ移動します。"
                    } else {
                        "「${deleteTarget?.name.orEmpty()}」を削除します。ライブラリ内の曲は保持されます。"
                    },
                    confirmLabel = "削除",
                    destructive = true,
                    onDismiss = { deletePlaylistTarget = null },
                    onConfirm = {
                        val target = deletePlaylistTarget
                        deletePlaylistTarget = null
                        if (target != null) {
                            scope.launch {
                                container.libraryRepository.deletePlaylistOrFolder(target.id)
                                if (navState.currentRoute is LiquidMusicRoute.PlaylistDetail ||
                                    navState.currentRoute is LiquidMusicRoute.FolderDetail
                                ) {
                                    navState = navState.popBack()
                                }
                                snackbarHostState.showSnackbar("「${target.name}」を削除しました")
                            }
                        }
                    },
                )

                LiquidConfirmDialog(
                    visible = clearHistoryConfirmOpen,
                    title = "再生履歴を消去しますか？",
                    message = "最近再生した項目の一覧が消去されます。",
                    confirmLabel = "消去",
                    destructive = true,
                    onDismiss = { clearHistoryConfirmOpen = false },
                    onConfirm = {
                        clearHistoryConfirmOpen = false
                        scope.launch {
                            container.libraryRepository.clearPlayHistory()
                            snackbarHostState.showSnackbar("再生履歴を消去しました")
                        }
                    },
                )

                AddExternalUrlDialog(
                    visible = addUrlDialogOpen,
                    onDismiss = { addUrlDialogOpen = false },
                    onConfirm = { url, title ->
                        addUrlDialogOpen = false
                        val track = ExternalUrlTrackFactory.create(
                            rawUrl = url,
                            customTitle = title.takeIf { it.isNotBlank() },
                            albumLabel = "外部URL",
                        )
                        if (track != null) {
                            scope.launch {
                                container.libraryRepository.addToLibrary(track)
                                snackbarHostState.showSnackbar("「${track.title}」を追加しました")
                            }
                        } else {
                            scope.launch { snackbarHostState.showSnackbar("有効な http(s) URL を入力してください") }
                        }
                    },
                )

                LiquidInputDialog(
                    visible = jamendoDialogOpen,
                    title = "Jamendo client_id",
                    placeholder = "client_id を入力",
                    initialValue = settings.jamendoClientId,
                    message = "developer.jamendo.com で取得した無料の client_id を入力してください。",
                    onDismiss = { jamendoDialogOpen = false },
                    onConfirm = { clientId ->
                        jamendoDialogOpen = false
                        scope.launch {
                            container.settingsDataStore.updateJamendoClientId(clientId)
                            snackbarHostState.showSnackbar("Jamendo client_id を保存しました")
                        }
                    },
                )

                val discoveredUpdate = startupUpdateRelease
                LiquidConfirmDialog(
                    visible = discoveredUpdate != null,
                    title = "新しいアップデート (${discoveredUpdate?.tagName.orEmpty()})",
                    message = discoveredUpdate?.body?.take(260)?.ifBlank {
                        "GitHub Releases に新しいバージョンが公開されています。「アップデートと情報」画面から詳細確認・ダウンロードできます。"
                    } ?: "",
                    confirmLabel = "詳細を確認",
                    onDismiss = { startupUpdateRelease = null },
                    onConfirm = {
                        startupUpdateRelease = null
                        settingsInitialPage = SettingsPage.UPDATES_ABOUT
                        settingsOpen = true
                    },
                )
            }
        }
    }
}

@Composable
private fun rememberShellHeaderMotion(
    detail: GlasmioNavHeaderMotion,
    selectedTab: TopTab,
): GlasmioHeaderMotion {
    val tabMotion = remember { GlasmioNavHeaderMotion(TAB_ROOT_KEY) }
    LaunchedEffect(selectedTab) {
        tabMotion.begin(TAB_ROOT_KEY, TAB_ROOT_KEY, GlasmioNavigationOperation.Tab, GlasmioNavigationPhase.Settling)
        delay(180)
        tabMotion.finish(TAB_ROOT_KEY)
    }
    return remember(detail, tabMotion) {
        object : GlasmioHeaderMotion {
            override val frame = derivedStateOf {
                val d = detail.frame.value
                val t = tabMotion.frame.value
                if (d.fromEntryKey == TAB_ROOT_KEY && d.toEntryKey == TAB_ROOT_KEY) {
                    t.copy(transitionId = d.transitionId + t.transitionId)
                } else {
                    d
                }
            }
        }
    }
}
