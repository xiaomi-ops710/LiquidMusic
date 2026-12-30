package com.amiami.liquidmusic.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.amiami.liquidmusic.BuildConfig
import com.amiami.liquidmusic.LiquidMusicContainer
import com.amiami.liquidmusic.data.local.datastore.YouTubeInstancesCache
import com.amiami.liquidmusic.data.update.GitHubReleaseInfo
import com.amiami.liquidmusic.data.update.GitHubReleaseUpdater
import com.amiami.liquidmusic.data.update.UpdateCheckResult
import com.amiami.liquidmusic.data.update.UpdateDownloadProgress
import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.PinItem
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import com.amiami.liquidmusic.system.AppShortcutsManager
import com.amiami.liquidmusic.ui.components.LiquidConfirmDialog
import com.amiami.liquidmusic.ui.components.LiquidInputDialog
import com.amiami.liquidmusic.ui.icons.Heroicons
import com.amiami.liquidmusic.ui.icons.LiquidMusicIcons
import com.amiami.liquidmusic.ui.theme.parseAccentColor
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIcon
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalControlLensBackdrop
import io.github.neoruaa.glasmio.glass.LocalControlLensHostBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.rememberCrossWindowBackdrop
import io.github.neoruaa.glasmio.glass.rememberSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import com.amiami.liquidmusic.ui.components.rememberOpaqueControlLensBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Phase 7 full-featured iOS 26-style Settings overlay:
 * - Phone (< 760dp): single-pane drill-down with circular Liquid Glass `<` back button and
 *   floating bottom Liquid Glass search bar that jumps directly to any matching subpage & row.
 * - Tablet (>= 760dp): 2-pane master-detail split preserving the floating search bar on the left.
 * - Every single row is persisted to `SettingsDataStore` and wired into live app behavior.
 */
@Composable
fun SettingsOverlay(
    visible: Boolean,
    initialPage: SettingsPage,
    surfaceBackdrop: LayerBackdrop,
    container: LiquidMusicContainer,
    settings: AppSettings,
    pins: List<PinItem>,
    stats: LibraryStatsSnapshot,
    notificationGranted: Boolean,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onRequestLocalImport: () -> Unit,
    onRequestAddUrl: () -> Unit,
    onOpenHiddenTracks: () -> Unit,
    onCurrentPageChanged: (SettingsPage) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var mounted by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(if (visible) 1f else 0f) }

    var pageStack by rememberSaveable { mutableStateOf(listOf(SettingsPage.ROOT)) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var highlightedItemId by remember { mutableStateOf<String?>(null) }

    // Sub-dialogs inside Settings
    var editNameOpen by rememberSaveable { mutableStateOf(false) }
    var editYtKeyOpen by rememberSaveable { mutableStateOf(false) }
    var editJamendoKeyOpen by rememberSaveable { mutableStateOf(false) }
    var confirmResetOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClearPlayHistOpen by rememberSaveable { mutableStateOf(false) }
    var confirmClearSearchHistOpen by rememberSaveable { mutableStateOf(false) }
    var confirmResetCountsOpen by rememberSaveable { mutableStateOf(false) }

    // Live cache & server & updater states
    var cacheUsedBytes by remember { mutableLongStateOf(0L) }
    var instancesCache by remember { mutableStateOf<YouTubeInstancesCache?>(null) }
    var refreshingInstances by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var downloadingApk by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<UpdateDownloadProgress?>(null) }

    val audioEffectState by container.audioEffectController.state.collectAsState()
    val activeSleepTimer by remember(container.playbackController) {
        container.playbackController.state.map { it.sleepTimerMode }.distinctUntilChanged()
    }.collectAsState(initial = SleepTimerMode.Off)
    val outputDevice by container.outputSwitcherController.currentDevice.collectAsState()
    val diagnosticEntries by container.diagnosticsLogger.entries.collectAsState()

    // SAF JSON Backup Export & Import launchers
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = container.backupManager.exportBackupJson(includeAndroidExtensions = true)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("出力先ファイルを開けませんでした")
                }
            }
            if (result.isSuccess) {
                onShowMessage("バックアップ JSON を書き出しました")
            } else {
                onShowMessage("バックアップ書き出しに失敗しました")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("ファイルを開けませんでした")
                    container.backupManager.importBackupJson(text).getOrThrow()
                }
            }
            result.onSuccess { summary ->
                onShowMessage(
                    "復元完了: 曲+${summary.newSongsImported} / プレイリスト${summary.playlistsImported} / お気に入り${summary.favoritesImported}",
                )
            }.onFailure {
                onShowMessage("バックアップの読み込みに失敗しました（JSON 形式を確認してください）")
            }
        }
    }

    LaunchedEffect(visible, initialPage) {
        if (visible) {
            mounted = true
            searchQuery = ""
            highlightedItemId = null
            pageStack = if (initialPage == SettingsPage.ROOT) {
                listOf(SettingsPage.ROOT)
            } else {
                listOf(SettingsPage.ROOT, initialPage)
            }
            withContext(Dispatchers.IO) {
                cacheUsedBytes = runCatching { container.audioCacheManager.cacheSizeBytes() }.getOrDefault(0L)
                instancesCache = runCatching { container.settingsDataStore.getYouTubeInstancesCache() }.getOrNull()
            }
            if (reduceMotion) progress.snapTo(1f)
            else progress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 380f))
        } else if (mounted) {
            if (reduceMotion) progress.snapTo(0f)
            else progress.animateTo(0f, spring(dampingRatio = 0.94f, stiffness = 440f))
            mounted = false
        }
    }

    if (!mounted) return

    val currentPage = pageStack.lastOrNull() ?: SettingsPage.ROOT
    LaunchedEffect(currentPage) {
        onCurrentPageChanged(currentPage)
    }

    fun navigateTo(page: SettingsPage, highlightId: String? = null) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        highlightedItemId = highlightId
        if (page == SettingsPage.ROOT) {
            pageStack = listOf(SettingsPage.ROOT)
        } else if (pageStack.lastOrNull() != page) {
            pageStack = if (page.parent != null && page.parent != SettingsPage.ROOT && page.parent !in pageStack) {
                listOf(SettingsPage.ROOT, page.parent, page)
            } else {
                pageStack + page
            }
        }
    }

    fun popOrClose() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (searchQuery.isNotBlank() && currentPage == SettingsPage.ROOT) {
            searchQuery = ""
            return
        }
        if (pageStack.size > 1) {
            pageStack = pageStack.dropLast(1)
            highlightedItemId = null
        } else {
            onDismiss()
        }
    }

    fun triggerUpdateCheck(ignoreSkipped: Boolean) {
        if (checkingUpdate) return
        scope.launch {
            checkingUpdate = true
            try {
                val res = container.releaseUpdater.checkForUpdate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    skippedVersion = settings.skippedUpdateVersion,
                    ignoreSkipped = ignoreSkipped,
                )
                updateResult = res
                container.settingsDataStore.updateCacheAndUpdates(
                    lastUpdateCheckEpochMs = System.currentTimeMillis(),
                )
            } finally {
                checkingUpdate = false
            }
        }
    }

    fun downloadAndInstallRelease(release: GitHubReleaseInfo) {
        if (downloadingApk) return
        if (!GitHubReleaseUpdater.canRequestPackageInstalls(context)) {
            onShowMessage("このアプリからの APK インストールを許可してください")
            runCatching {
                context.startActivity(GitHubReleaseUpdater.createUnknownSourcesSettingsIntent(context))
            }
            return
        }
        scope.launch {
            downloadingApk = true
            downloadProgress = UpdateDownloadProgress(0L, release.apkAsset?.sizeBytes ?: -1L, 0f)
            try {
                val updatesDir = File(context.cacheDir, "updates")
                val res = container.releaseUpdater.downloadApkAndVerify(
                    release = release,
                    updatesDir = updatesDir,
                    onProgress = { prog -> downloadProgress = prog },
                )
                res.onSuccess { apkFile ->
                    onShowMessage("APK ダウンロード完了 — インストーラーを起動します")
                    runCatching {
                        context.startActivity(GitHubReleaseUpdater.createInstallApkIntent(context, apkFile))
                    }.onFailure {
                        onShowMessage("インストーラーの起動に失敗しました")
                    }
                }.onFailure { err ->
                    onShowMessage(err.message ?: "APK のダウンロードに失敗しました")
                }
            } finally {
                downloadingApk = false
                downloadProgress = null
            }
        }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onShowMessage("ブラウザを開けませんでした")
        }
    }

    fun shareApp() {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "LiquidMusic — https://github.com/${GitHubReleaseUpdater.REPO_SLUG}")
            }
            context.startActivity(Intent.createChooser(intent, "LiquidMusic を共有").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    BackHandler(enabled = visible) { popOrClose() }

    val pageBg = ios26PageBackground()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Generous top clearance (statusBar + 78dp) prevents header/title overlap on every subpage
    val subPagePadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = statusTop + 78.dp,
        bottom = navBottom + 28.dp,
    )
    // Root list adds generous bottom clearance so the footer never collides with the floating search pill
    val rootListPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = statusTop + 78.dp,
        bottom = navBottom + 128.dp,
    )

    // Strictly acyclic Settings backdrop DAG (prevents RenderThread LayerBackdrop stack overflow):
    //   1. surfaceBackdrop (owned by shell) <- records phone active page OR tablet right detail pane
    //   2. sharedSurfaceBackdrop            <- 0.5x downsampled shared blur cache for floating chrome
    //   3. settingsLeftBackdrop (local)     <- records tablet left master pane
    //   4. sharedLeftBackdrop               <- 0.5x downsampled shared blur cache for tablet left chrome
    //   5. cardControlLensBackdrop          <- opaque full-clip-bounds solid-color backdrop (zero RenderNode,
    //                                          fixes Light-mode LiquidSwitch border distortion at root cause)
    //   6. `.background(pageBg)` MUST come AFTER `.layerBackdrop(...).trackBackdropPosition(...)` so
    //      opaque page pixels are recorded into the GraphicsLayer.
    //   7. Floating top bar / search pill sit OUTSIDE `.layerBackdrop(...)` and sample (2) or (4) only.
    //   8. LiquidGlassLivePreviewCard records its own leaf static backdrop strictly inside its card.
    //   9. Settings dialogs sit OUTSIDE all `.layerBackdrop(...)` boxes and sample cross-window raster.
    val settingsLeftBackdrop = rememberLayerBackdrop()
    val sharedSurfaceBackdrop = rememberSharedGlassBackdrop(surfaceBackdrop, surfaceBackdrop)
    val sharedLeftBackdrop = rememberSharedGlassBackdrop(settingsLeftBackdrop, settingsLeftBackdrop)
    val cardControlLensBackdrop = rememberOpaqueControlLensBackdrop(ios26CardBackground())
    val neutralEmptyBackdrop = remember { emptyBackdrop() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(28f)
            .graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                translationY = (1f - progress.value) * (size.height * 0.08f)
            }
            .background(pageBg),
    ) {
        val isTwoPane = maxWidth >= 760.dp
        val settingsDialogBackdrop = rememberCrossWindowBackdrop(surfaceBackdrop)

        if (isTwoPane) {
            val activeDetailPage = if (currentPage == SettingsPage.ROOT) SettingsPage.APPEARANCE else currentPage
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdrop(settingsLeftBackdrop, reuseContent = true)
                            .trackBackdropPosition(settingsLeftBackdrop)
                            .background(pageBg),
                    ) {
                        CompositionLocalProvider(
                            LocalGlassBackdrop provides cardControlLensBackdrop,
                            LocalControlLensHostBackdrop provides cardControlLensBackdrop,
                            LocalControlLensBackdrop provides cardControlLensBackdrop,
                            LocalBlurBackdrop provides cardControlLensBackdrop,
                        ) {
                            SettingsRootList(
                                settings = settings,
                                audioEffectState = audioEffectState,
                                stats = stats,
                                searchQuery = searchQuery,
                                contentPadding = rootListPadding,
                                selectedPage = activeDetailPage,
                                onNavigate = { page, hid ->
                                    searchQuery = ""
                                    navigateTo(page, hid)
                                },
                            )
                        }
                    }
                    GlasmioBackdropProvider(sharedLeftBackdrop) {
                        Ios26SettingsTopBar(
                            title = "設定",
                            backContentDescription = "閉じる",
                            onBack = onDismiss,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                        Ios26FloatingSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSubmit = {
                                val first = SettingsSearchIndex.search(searchQuery).firstOrNull()
                                if (first != null) {
                                    searchQuery = ""
                                    navigateTo(first.targetPage, first.id)
                                } else {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            },
                            onClear = { searchQuery = "" },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .fillMaxHeight()
                        .background(ios26SeparatorColor()),
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdrop(surfaceBackdrop, reuseContent = true)
                            .trackBackdropPosition(surfaceBackdrop)
                            .background(pageBg),
                    ) {
                        CompositionLocalProvider(
                            LocalGlassBackdrop provides cardControlLensBackdrop,
                            LocalControlLensHostBackdrop provides cardControlLensBackdrop,
                            LocalControlLensBackdrop provides cardControlLensBackdrop,
                            LocalBlurBackdrop provides cardControlLensBackdrop,
                        ) {
                            SettingsDetailDispatcher(
                                page = activeDetailPage,
                                settings = settings,
                                stats = stats,
                                audioEffectState = audioEffectState,
                                outputDevice = outputDevice,
                                activeSleepTimer = activeSleepTimer,
                                cacheUsedBytes = cacheUsedBytes,
                                instancesCache = instancesCache,
                                refreshingInstances = refreshingInstances,
                                diagnosticEntries = diagnosticEntries,
                                notificationGranted = notificationGranted,
                                checkingUpdate = checkingUpdate,
                                updateResult = updateResult,
                                downloadProgress = downloadProgress,
                                downloadingApk = downloadingApk,
                                controlLensBackdrop = cardControlLensBackdrop,
                                contentPadding = subPagePadding,
                                highlightedItemId = highlightedItemId,
                                container = container,
                                scope = scope,
                                context = context,
                                pins = pins,
                                onNavigate = { p -> navigateTo(p) },
                                onShowMessage = onShowMessage,
                                onEditName = { editNameOpen = true },
                                onEditYtKey = { editYtKeyOpen = true },
                                onEditJamendoKey = { editJamendoKeyOpen = true },
                                onRequestResetSettings = { confirmResetOpen = true },
                                onRequestClearPlayHistory = { confirmClearPlayHistOpen = true },
                                onRequestClearSearchHistory = { confirmClearSearchHistOpen = true },
                                onRequestResetPlayCounts = { confirmResetCountsOpen = true },
                                onRequestNotificationPermission = onRequestNotificationPermission,
                                onOpenEqualizer = onOpenEqualizer,
                                onRequestLocalImport = onRequestLocalImport,
                                onRequestAddUrl = onRequestAddUrl,
                                onOpenHiddenTracks = onOpenHiddenTracks,
                                onShareApp = ::shareApp,
                                onClearCache = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            container.audioCacheManager.clearCache()
                                            cacheUsedBytes = container.audioCacheManager.cacheSizeBytes()
                                        }
                                        onShowMessage("音声キャッシュをクリアしました")
                                    }
                                },
                                onRefreshPiped = {
                                    if (!refreshingInstances) {
                                        scope.launch {
                                            refreshingInstances = true
                                            try {
                                                val updated = withContext(Dispatchers.IO) {
                                                    container.pipedInvidiousClient.refreshInstances()
                                                }
                                                instancesCache = updated
                                                onShowMessage("公開サーバー一覧を更新しました (Piped ${updated.piped.size} / Invidious ${updated.invidious.size})")
                                            } finally {
                                                refreshingInstances = false
                                            }
                                        }
                                    }
                                },
                                onExportBackup = { exportBackupLauncher.launch("music-backup.json") },
                                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                onCheckUpdateNow = { triggerUpdateCheck(ignoreSkipped = true) },
                                onDownloadAndInstall = ::downloadAndInstallRelease,
                                onOpenExternalUrl = ::openExternalUrl,
                            )
                        }
                    }
                    GlasmioBackdropProvider(sharedSurfaceBackdrop) {
                        Ios26SettingsTopBar(
                            title = activeDetailPage.titleJa,
                            showBackButton = activeDetailPage.parent != null && activeDetailPage.parent != SettingsPage.ROOT,
                            onBack = ::popOrClose,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            }
        } else {
            // Single-pane phone navigation with iOS 26 horizontal slide transitions.
            // Content is recorded into surfaceBackdrop with opaque background & neutral locals so
            // embedded controls can NEVER self-sample surfaceBackdrop or capture transparent pixels.
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(surfaceBackdrop, reuseContent = true)
                        .trackBackdropPosition(surfaceBackdrop)
                        .background(pageBg),
                ) {
                    CompositionLocalProvider(
                        LocalGlassBackdrop provides cardControlLensBackdrop,
                        LocalControlLensHostBackdrop provides cardControlLensBackdrop,
                        LocalControlLensBackdrop provides cardControlLensBackdrop,
                        LocalBlurBackdrop provides cardControlLensBackdrop,
                    ) {
                        AnimatedContent(
                            targetState = currentPage,
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    val pushing = targetState != SettingsPage.ROOT &&
                                        (initialState == SettingsPage.ROOT || targetState.parent == initialState)
                                    if (pushing) {
                                        (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(tween(240)) { -it / 5 } + fadeOut(tween(180)))
                                    } else {
                                        (slideInHorizontally(tween(240)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(tween(240)) { it / 2 } + fadeOut(tween(180)))
                                    }
                                }
                            },
                            label = "SettingsPageTransition",
                        ) { targetPage ->
                            if (targetPage == SettingsPage.ROOT) {
                                SettingsRootList(
                                    settings = settings,
                                    audioEffectState = audioEffectState,
                                    stats = stats,
                                    searchQuery = searchQuery,
                                    contentPadding = rootListPadding,
                                    selectedPage = null,
                                    onNavigate = { page, hid ->
                                        searchQuery = ""
                                        navigateTo(page, hid)
                                    },
                                )
                            } else {
                                SettingsDetailDispatcher(
                                    page = targetPage,
                                    settings = settings,
                                    stats = stats,
                                    audioEffectState = audioEffectState,
                                    outputDevice = outputDevice,
                                    activeSleepTimer = activeSleepTimer,
                                    cacheUsedBytes = cacheUsedBytes,
                                    instancesCache = instancesCache,
                                    refreshingInstances = refreshingInstances,
                                    diagnosticEntries = diagnosticEntries,
                                    notificationGranted = notificationGranted,
                                    checkingUpdate = checkingUpdate,
                                    updateResult = updateResult,
                                    downloadProgress = downloadProgress,
                                    downloadingApk = downloadingApk,
                                    controlLensBackdrop = cardControlLensBackdrop,
                                    contentPadding = subPagePadding,
                                    highlightedItemId = highlightedItemId,
                                    container = container,
                                    scope = scope,
                                    context = context,
                                    pins = pins,
                                    onNavigate = { p -> navigateTo(p) },
                                    onShowMessage = onShowMessage,
                                    onEditName = { editNameOpen = true },
                                    onEditYtKey = { editYtKeyOpen = true },
                                    onEditJamendoKey = { editJamendoKeyOpen = true },
                                    onRequestResetSettings = { confirmResetOpen = true },
                                    onRequestClearPlayHistory = { confirmClearPlayHistOpen = true },
                                    onRequestClearSearchHistory = { confirmClearSearchHistOpen = true },
                                    onRequestResetPlayCounts = { confirmResetCountsOpen = true },
                                    onRequestNotificationPermission = onRequestNotificationPermission,
                                    onOpenEqualizer = onOpenEqualizer,
                                    onRequestLocalImport = onRequestLocalImport,
                                    onRequestAddUrl = onRequestAddUrl,
                                    onOpenHiddenTracks = onOpenHiddenTracks,
                                    onShareApp = ::shareApp,
                                    onClearCache = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                container.audioCacheManager.clearCache()
                                                cacheUsedBytes = container.audioCacheManager.cacheSizeBytes()
                                            }
                                            onShowMessage("音声キャッシュをクリアしました")
                                        }
                                    },
                                    onRefreshPiped = {
                                        if (!refreshingInstances) {
                                            scope.launch {
                                                refreshingInstances = true
                                                try {
                                                    val updated = withContext(Dispatchers.IO) {
                                                        container.pipedInvidiousClient.refreshInstances()
                                                    }
                                                    instancesCache = updated
                                                    onShowMessage("公開サーバー一覧を更新しました (Piped ${updated.piped.size} / Invidious ${updated.invidious.size})")
                                                } finally {
                                                    refreshingInstances = false
                                                }
                                            }
                                        }
                                    },
                                    onExportBackup = { exportBackupLauncher.launch("music-backup.json") },
                                    onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                    onCheckUpdateNow = { triggerUpdateCheck(ignoreSkipped = true) },
                                    onDownloadAndInstall = ::downloadAndInstallRelease,
                                    onOpenExternalUrl = ::openExternalUrl,
                                )
                            }
                        }
                    }
                }

                // Sibling floating glass chrome OUTSIDE surfaceBackdrop recording subtree
                GlasmioBackdropProvider(sharedSurfaceBackdrop) {
                    Ios26SettingsTopBar(
                        title = currentPage.titleJa,
                        backContentDescription = if (currentPage == SettingsPage.ROOT) "設定を閉じる" else "戻る",
                        onBack = ::popOrClose,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                    if (currentPage == SettingsPage.ROOT) {
                        Ios26FloatingSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSubmit = {
                                val first = SettingsSearchIndex.search(searchQuery).firstOrNull()
                                if (first != null) {
                                    searchQuery = ""
                                    navigateTo(first.targetPage, first.id)
                                } else {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            },
                            onClear = { searchQuery = "" },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }

        // Settings dialogs sit outside all .layerBackdrop boxes and sample a cross-window raster
        CompositionLocalProvider(
            LocalBlurBackdrop provides settingsDialogBackdrop,
            LocalGlassBackdrop provides settingsDialogBackdrop,
            LocalControlLensHostBackdrop provides neutralEmptyBackdrop,
            LocalControlLensBackdrop provides cardControlLensBackdrop,
        ) {
            LiquidInputDialog(
            visible = editNameOpen,
            title = "表示名を変更",
            placeholder = "あなたの名前",
            initialValue = settings.userName,
            onDismiss = { editNameOpen = false },
            onConfirm = { name ->
                editNameOpen = false
                scope.launch {
                    container.settingsDataStore.updateUserName(name)
                    onShowMessage("表示名を更新しました")
                }
            },
        )

        LiquidInputDialog(
            visible = editYtKeyOpen,
            title = "YouTube Data API v3 キー",
            placeholder = "AIza...（空欄で解除）",
            initialValue = settings.youtubeApiKey,
            message = "端末ローカルにのみ保存され、バックアップ JSON には出力されません。",
            onDismiss = { editYtKeyOpen = false },
            onConfirm = { key ->
                editYtKeyOpen = false
                scope.launch {
                    container.settingsDataStore.updateYouTubeApiKey(key)
                    onShowMessage(if (key.isBlank()) "YouTube API キーを削除しました" else "YouTube API キーを保存しました")
                }
            },
        )

        LiquidInputDialog(
            visible = editJamendoKeyOpen,
            title = "Jamendo client_id",
            placeholder = "client_id（空欄で解除）",
            initialValue = settings.jamendoClientId,
            message = "端末ローカルにのみ保存され、バックアップ JSON には出力されません。",
            onDismiss = { editJamendoKeyOpen = false },
            onConfirm = { id ->
                editJamendoKeyOpen = false
                scope.launch {
                    container.settingsDataStore.updateJamendoClientId(id)
                    onShowMessage(if (id.isBlank()) "Jamendo client_id を削除しました" else "Jamendo client_id を保存しました")
                }
            },
        )

        LiquidConfirmDialog(
            visible = confirmResetOpen,
            title = "設定をリセットしますか？",
            message = "外観・Liquid Glass・再生・歌詞・通信設定をすべて初期値へ戻します。曲ライブラリ・プレイリスト・API キーは保持されます。",
            confirmLabel = "リセット",
            destructive = true,
            onDismiss = { confirmResetOpen = false },
            onConfirm = {
                confirmResetOpen = false
                scope.launch {
                    container.settingsDataStore.resetAllSettings(preserveApiKeys = true)
                    onShowMessage("設定を初期値にリセットしました")
                }
            },
        )

        LiquidConfirmDialog(
            visible = confirmClearPlayHistOpen,
            title = "再生履歴を消去しますか？",
            message = "最近再生した項目の一覧が消去されます。",
            confirmLabel = "消去",
            destructive = true,
            onDismiss = { confirmClearPlayHistOpen = false },
            onConfirm = {
                confirmClearPlayHistOpen = false
                scope.launch {
                    container.libraryRepository.clearPlayHistory()
                    onShowMessage("再生履歴を消去しました")
                }
            },
        )

        LiquidConfirmDialog(
            visible = confirmClearSearchHistOpen,
            title = "検索履歴を消去しますか？",
            message = "保存されている検索履歴をすべて削除します。",
            confirmLabel = "消去",
            destructive = true,
            onDismiss = { confirmClearSearchHistOpen = false },
            onConfirm = {
                confirmClearSearchHistOpen = false
                scope.launch {
                    container.libraryRepository.clearSearchHistory()
                    onShowMessage("検索履歴を消去しました")
                }
            },
        )

        LiquidConfirmDialog(
            visible = confirmResetCountsOpen,
            title = "再生回数をリセットしますか？",
            message = "すべての曲の再生回数カウント（Replay / よく再生した項目）を 0 に戻します。",
            confirmLabel = "リセット",
            destructive = true,
            onDismiss = { confirmResetCountsOpen = false },
            onConfirm = {
                confirmResetCountsOpen = false
                scope.launch {
                    container.libraryRepository.resetPlayCounts()
                    onShowMessage("再生回数をリセットしました")
                }
            },
        )
        }
    }
}

@Composable
private fun SettingsRootList(
    settings: AppSettings,
    audioEffectState: com.amiami.liquidmusic.playback.audiofx.AudioEffectState,
    stats: LibraryStatsSnapshot,
    searchQuery: String,
    contentPadding: PaddingValues,
    selectedPage: SettingsPage?,
    onNavigate: (SettingsPage, String?) -> Unit,
) {
    val colors = LocalGlassColors.current
    val searchResults = remember(searchQuery) { SettingsSearchIndex.search(searchQuery) }
    val avatarColor = parseAccentColor(settings.profileAvatarColorHex)
    val displayName = settings.userName.ifBlank { "あなた" }

    val appearanceLabel = when (settings.appearance) {
        AppearanceMode.AUTO -> "自動"
        AppearanceMode.LIGHT -> "ライト"
        AppearanceMode.DARK -> "ダーク"
    }

    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (searchQuery.isNotBlank()) {
            item(key = "settings_search_results", contentType = "search_results") {
                if (searchResults.isEmpty()) {
                    Ios26GroupedCard(header = "検索結果") {
                        Text(
                            text = "「$searchQuery」に一致する設定項目が見つかりませんでした。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryContent,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                } else {
                    Ios26GroupedCard(header = "検索結果 (${searchResults.size} 件)") {
                        searchResults.forEachIndexed { idx, entry ->
                            Ios26NavigationRow(
                                title = entry.title,
                                subtitle = "${entry.categoryTitle} · ${entry.subtitle}",
                                showTopSeparator = idx > 0,
                                onClick = { onNavigate(entry.targetPage, entry.id) },
                            )
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // 0. Profile / Account Card
        item(key = "root_profile", contentType = "profile") {
            val avatarBrush = remember(avatarColor) {
                Brush.linearGradient(listOf(avatarColor, avatarColor.copy(alpha = 0.72f)))
            }
            Ios26GroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { onNavigate(SettingsPage.PROFILE, null) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(avatarBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (settings.userName.isBlank()) {
                            LiquidIcon(
                                symbol = GlassSymbol.Vector(Heroicons.Solid.User),
                                contentDescription = null,
                                size = 26.dp,
                                tint = Color.White,
                            )
                        } else {
                            Text(
                                text = displayName.first().uppercaseChar().toString(),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                            ),
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "ライブラリ ${stats.trackCount} 曲 · お気に入り ${stats.favoriteCount} 曲",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    LiquidIcon(
                        symbol = GlassSymbol.Vector(Heroicons.Outline.ChevronRight),
                        contentDescription = null,
                        size = 14.dp,
                        tint = colors.secondaryContent.copy(alpha = 0.55f),
                    )
                }
            }
        }

        // 1. Appearance, Liquid Glass, Display & Controls
        item(key = "root_appearance_group", contentType = "group") {
            Ios26GroupedCard {
                Ios26NavigationRow(
                    title = "外観モード",
                    detail = appearanceLabel,
                    icon = LiquidMusicIcons.Circlehalf,
                    iconColor = Ios26Palette.IconIndigo,
                    showTopSeparator = false,
                    highlighted = selectedPage == SettingsPage.APPEARANCE,
                    onClick = { onNavigate(SettingsPage.APPEARANCE, null) },
                )
                Ios26NavigationRow(
                    title = "Liquid Glass",
                    detail = if (settings.isGlassTinted) "色合い調整" else "よりクリア",
                    icon = LiquidMusicIcons.Glclear,
                    iconColor = Ios26Palette.IconBlue,
                    highlighted = selectedPage == SettingsPage.LIQUID_GLASS,
                    onClick = { onNavigate(SettingsPage.LIQUID_GLASS, null) },
                )
                Ios26NavigationRow(
                    title = "表示と操作",
                    detail = if (settings.hapticsEnabled) "ハプティクス ON" else "オフ",
                    icon = Heroicons.Solid.Sun,
                    iconColor = Ios26Palette.IconCyan,
                    highlighted = selectedPage == SettingsPage.DISPLAY_CONTROLS,
                    onClick = { onNavigate(SettingsPage.DISPLAY_CONTROLS, null) },
                )
            }
        }

        // 2. Playback & Audio, Lyrics
        item(key = "root_audio_group", contentType = "group") {
            Ios26GroupedCard {
                Ios26NavigationRow(
                    title = "再生とオーディオ",
                    detail = if (audioEffectState.equalizerEnabled) "EQ オン" else if (settings.crossfadeEnabled) "クロスフェード" else "ギャップレス",
                    icon = Heroicons.Solid.SpeakerWave,
                    iconColor = Ios26Palette.IconPink,
                    showTopSeparator = false,
                    highlighted = selectedPage == SettingsPage.PLAYBACK_AUDIO,
                    onClick = { onNavigate(SettingsPage.PLAYBACK_AUDIO, null) },
                )
                Ios26NavigationRow(
                    title = "歌詞",
                    detail = if (settings.autoFetchLyrics) "自動取得" else "手動",
                    icon = Heroicons.Solid.ChatBubbleBottomCenterText,
                    iconColor = Ios26Palette.IconPurple,
                    highlighted = selectedPage == SettingsPage.LYRICS,
                    onClick = { onNavigate(SettingsPage.LYRICS, null) },
                )
            }
        }

        // 3. Library & Storage, Search & Music Sources
        item(key = "root_library_sources_group", contentType = "group") {
            Ios26GroupedCard {
                Ios26NavigationRow(
                    title = "ライブラリとストレージ",
                    detail = "${settings.audioCacheMaxMb} MB",
                    icon = Heroicons.Solid.RectangleStack,
                    iconColor = Ios26Palette.IconOrange,
                    showTopSeparator = false,
                    highlighted = selectedPage == SettingsPage.LIBRARY_STORAGE,
                    onClick = { onNavigate(SettingsPage.LIBRARY_STORAGE, null) },
                )
                Ios26NavigationRow(
                    title = "検索と音楽ソース",
                    detail = settings.defaultSearchSource.wireValue.uppercase(),
                    icon = Heroicons.Outline.GlobeAlt,
                    iconColor = Ios26Palette.IconTeal,
                    highlighted = selectedPage == SettingsPage.SEARCH_SOURCES,
                    onClick = { onNavigate(SettingsPage.SEARCH_SOURCES, null) },
                )
            }
        }

        // 4. Backup & Data, Notifications & System, Updates & About
        item(key = "root_system_group", contentType = "group") {
            Ios26GroupedCard(
                footer = "LiquidMusic ${BuildConfig.VERSION_NAME} · arm64-v8a · API ${Build.VERSION.SDK_INT}",
            ) {
                Ios26NavigationRow(
                    title = "バックアップとデータ",
                    icon = Heroicons.Outline.ArrowUpTray,
                    iconColor = Ios26Palette.IconGreen,
                    showTopSeparator = false,
                    highlighted = selectedPage == SettingsPage.BACKUP_DATA || selectedPage == SettingsPage.DIAGNOSTICS_LOG,
                    onClick = { onNavigate(SettingsPage.BACKUP_DATA, null) },
                )
                Ios26NavigationRow(
                    title = "通知とシステム",
                    icon = Heroicons.Solid.Cog6Tooth,
                    iconColor = Ios26Palette.IconRed,
                    highlighted = selectedPage == SettingsPage.NOTIFICATIONS_SYSTEM,
                    onClick = { onNavigate(SettingsPage.NOTIFICATIONS_SYSTEM, null) },
                )
                Ios26NavigationRow(
                    title = "アップデートと情報",
                    detail = BuildConfig.VERSION_NAME,
                    icon = Heroicons.Outline.InformationCircle,
                    iconColor = Ios26Palette.IconGray,
                    highlighted = selectedPage == SettingsPage.UPDATES_ABOUT || selectedPage == SettingsPage.LICENSES,
                    onClick = { onNavigate(SettingsPage.UPDATES_ABOUT, null) },
                )
            }
        }
    }
}

@Composable
private fun SettingsDetailDispatcher(
    page: SettingsPage,
    settings: AppSettings,
    stats: LibraryStatsSnapshot,
    audioEffectState: com.amiami.liquidmusic.playback.audiofx.AudioEffectState,
    outputDevice: com.amiami.liquidmusic.playback.output.AudioOutputDevice,
    activeSleepTimer: com.amiami.liquidmusic.domain.model.SleepTimerMode,
    cacheUsedBytes: Long,
    instancesCache: YouTubeInstancesCache?,
    refreshingInstances: Boolean,
    diagnosticEntries: List<com.amiami.liquidmusic.data.diagnostics.LogEntry>,
    notificationGranted: Boolean,
    checkingUpdate: Boolean,
    updateResult: UpdateCheckResult?,
    downloadProgress: UpdateDownloadProgress?,
    downloadingApk: Boolean,
    controlLensBackdrop: Backdrop,
    contentPadding: PaddingValues,
    highlightedItemId: String?,
    container: LiquidMusicContainer,
    scope: kotlinx.coroutines.CoroutineScope,
    context: android.content.Context,
    pins: List<PinItem>,
    onNavigate: (SettingsPage) -> Unit,
    onShowMessage: (String) -> Unit,
    onEditName: () -> Unit,
    onEditYtKey: () -> Unit,
    onEditJamendoKey: () -> Unit,
    onRequestResetSettings: () -> Unit,
    onRequestClearPlayHistory: () -> Unit,
    onRequestClearSearchHistory: () -> Unit,
    onRequestResetPlayCounts: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onRequestLocalImport: () -> Unit,
    onRequestAddUrl: () -> Unit,
    onOpenHiddenTracks: () -> Unit,
    onShareApp: () -> Unit,
    onClearCache: () -> Unit,
    onRefreshPiped: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onCheckUpdateNow: () -> Unit,
    onDownloadAndInstall: (GitHubReleaseInfo) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    when (page) {
        SettingsPage.PROFILE -> ProfileAccountPage(
            settings = settings,
            stats = stats,
            contentPadding = contentPadding,
            onRequestEditName = onEditName,
            onAvatarColorChange = { hex ->
                scope.launch { container.settingsDataStore.updateProfileAvatarColorHex(hex) }
            },
            onOpenBackup = { onNavigate(SettingsPage.BACKUP_DATA) },
            onRequestLocalImport = onRequestLocalImport,
            onRequestAddUrl = onRequestAddUrl,
            onShareApp = onShareApp,
        )

        SettingsPage.APPEARANCE -> AppearanceModePage(
            settings = settings,
            controlLensBackdrop = controlLensBackdrop,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onAppearanceChange = { mode -> scope.launch { container.settingsDataStore.updateAppearance(mode) } },
            onOpenLiquidGlass = { onNavigate(SettingsPage.LIQUID_GLASS) },
            onAccentChange = { hex -> scope.launch { container.settingsDataStore.updateAccentHex(hex) } },
            onFontScaleChange = { scale ->
                scope.launch { container.settingsDataStore.updateDisplayAndAccessibility(fontScale = scale) }
            },
            onBoldTextChange = { bold ->
                scope.launch { container.settingsDataStore.updateDisplayAndAccessibility(boldText = bold) }
            },
            onArtworkCornerChange = { style ->
                scope.launch { container.settingsDataStore.updateArtworkDisplay(artworkCornerStyle = style) }
            },
            onReduceMotionChange = { reduce ->
                scope.launch { container.settingsDataStore.updateDisplayAndAccessibility(reduceMotion = reduce) }
            },
            onReduceParallaxChange = { reduce ->
                scope.launch { container.settingsDataStore.updateDisplayAndAccessibility(reduceParallax = reduce) }
            },
        )

        SettingsPage.LIQUID_GLASS -> LiquidGlassPage(
            settings = settings,
            controlLensBackdrop = controlLensBackdrop,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onUpdateGlass = { refrEn, refrStr, blur, tint, adaptive, hdr, reduced ->
                scope.launch {
                    container.settingsDataStore.updateLiquidGlass(
                        refractionEnabled = refrEn,
                        refractionStrength = refrStr,
                        glassBlur = blur,
                        glassTint = tint,
                        adaptiveColor = adaptive,
                        hdrHighlights = hdr,
                        reducedTransparency = reduced,
                    )
                }
            },
        )

        SettingsPage.DISPLAY_CONTROLS -> DisplayAndControlsPage(
            settings = settings,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onNavigationModeChange = { mode ->
                scope.launch { container.settingsDataStore.updateNavigationMode(mode) }
            },
            onStartupTabChange = { tab ->
                scope.launch { container.settingsDataStore.updateStartupTab(tab) }
            },
            onArtworkQualityChange = { quality ->
                scope.launch { container.settingsDataStore.updateArtworkDisplay(artworkQuality = quality) }
            },
            onHapticsChange = { enabled ->
                scope.launch { container.settingsDataStore.updateDisplayAndAccessibility(hapticsEnabled = enabled) }
            },
            onStrongHapticsChange = { strong ->
                scope.launch { container.settingsDataStore.updateDisplayAndAccessibility(strongHaptics = strong) }
            },
        )

        SettingsPage.PLAYBACK_AUDIO -> PlaybackAudioPage(
            settings = settings,
            audioEffectState = audioEffectState,
            outputDevice = outputDevice,
            activeSleepTimer = activeSleepTimer,
            controlLensBackdrop = controlLensBackdrop,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onOpenEqualizer = onOpenEqualizer,
            onAutoHeadroomChange = { enabled ->
                container.audioEffectController.setAutoHeadroomEnabled(enabled)
            },
            onCrossfadeEnabledChange = { enabled ->
                container.playbackController.setCrossfadeEnabled(enabled)
                scope.launch { container.settingsDataStore.updatePlayback(crossfadeEnabled = enabled) }
            },
            onCrossfadeDurationChange = { sec ->
                scope.launch { container.settingsDataStore.updatePlayback(crossfadeDurationSec = sec) }
            },
            onPlaybackSpeedChange = { speed ->
                container.playbackController.setPlaybackSpeed(speed)
                scope.launch { container.settingsDataStore.updatePlayback(playbackSpeed = speed) }
            },
            onAutoplayChange = { enabled ->
                container.playbackController.setAutoplayEnabled(enabled)
                scope.launch { container.settingsDataStore.updatePlayback(autoplay = enabled) }
            },
            onRememberPlaybackChange = { enabled ->
                scope.launch { container.settingsDataStore.updatePlayback(rememberPlayback = enabled) }
            },
            onSeekIncrementChange = { sec ->
                scope.launch { container.settingsDataStore.updatePlayback(seekIncrementSec = sec) }
            },
            onAudioQualityChange = { quality ->
                scope.launch { container.settingsDataStore.updatePlayback(audioQuality = quality) }
            },
            onSleepTimerChange = { mode ->
                container.playbackController.setSleepTimer(mode)
                scope.launch { container.settingsDataStore.updatePlayback(sleepTimerMode = mode) }
            },
            onOpenOutputSwitcher = { container.outputSwitcherController.showOutputSwitcher(context) },
            onPauseOnBtDisconnectChange = { enabled ->
                scope.launch { container.settingsDataStore.updatePlayback(pauseOnBluetoothDisconnect = enabled) }
            },
        )

        SettingsPage.LYRICS -> LyricsSettingsPage(
            settings = settings,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onAutoFetchChange = { enabled ->
                scope.launch { container.settingsDataStore.updateLyrics(autoFetchLyrics = enabled) }
            },
            onFontSizeChange = { size ->
                scope.launch { container.settingsDataStore.updateLyrics(lyricsFontSizeSp = size) }
            },
            onAlignmentChange = { align ->
                scope.launch { container.settingsDataStore.updateLyrics(lyricsAlignment = align) }
            },
            onKeepScreenOnChange = { keep ->
                scope.launch { container.settingsDataStore.updateLyrics(keepScreenOnLyrics = keep) }
            },
            onAutoResumeSecChange = { sec ->
                scope.launch { container.settingsDataStore.updateLyrics(lyricsAutoResumeSec = sec) }
            },
            onTimingPolicyChange = { policy ->
                scope.launch { container.settingsDataStore.updateLyrics(lyricsTimingPolicy = policy) }
            },
        )

        SettingsPage.LIBRARY_STORAGE -> LibraryStoragePage(
            settings = settings,
            stats = stats,
            cacheUsedBytes = cacheUsedBytes,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onCacheLimitChange = { mb ->
                scope.launch { container.settingsDataStore.updateCacheAndUpdates(audioCacheMaxMb = mb) }
            },
            onClearAudioCache = onClearCache,
            onWifiOnlyStreamingChange = { enabled ->
                scope.launch { container.settingsDataStore.updateLibraryAndNetwork(wifiOnlyStreaming = enabled) }
            },
            onWifiOnlyDownloadChange = { enabled ->
                scope.launch { container.settingsDataStore.updateLibraryAndNetwork(wifiOnlyDownload = enabled) }
            },
            onCacheArtworkOfflineChange = { enabled ->
                scope.launch { container.settingsDataStore.updateLibraryAndNetwork(cacheArtworkOffline = enabled) }
            },
            onMaxPlayHistoryChange = { limit ->
                scope.launch {
                    container.settingsDataStore.updateLibraryAndNetwork(maxPlayHistoryCount = limit)
                    container.libraryRepository.trimPlayHistory(limit)
                }
            },
            onMaxSearchHistoryChange = { limit ->
                scope.launch {
                    container.settingsDataStore.updateLibraryAndNetwork(maxSearchHistoryCount = limit)
                    container.libraryRepository.trimSearchHistory(limit)
                }
            },
            onRequestLocalImport = onRequestLocalImport,
            onOpenHiddenTracks = onOpenHiddenTracks,
            onRequestClearPlayHistory = onRequestClearPlayHistory,
            onRequestClearSearchHistory = onRequestClearSearchHistory,
            onRequestResetPlayCounts = onRequestResetPlayCounts,
        )

        SettingsPage.SEARCH_SOURCES -> SearchSourcesPage(
            settings = settings,
            instancesCache = instancesCache,
            refreshingInstances = refreshingInstances,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onDefaultSourceChange = { src ->
                scope.launch { container.settingsDataStore.updateDefaultSearchSource(src) }
            },
            onYouTubePreferredClientChange = { pref ->
                scope.launch {
                    container.settingsDataStore.updateYouTubeExtraction(preferredClient = pref)
                    container.youTubeRepository.clearStreamCache()
                }
            },
            onYouTubeAutoRotateChange = { enabled ->
                scope.launch { container.settingsDataStore.updateYouTubeExtraction(autoRotateClients = enabled) }
            },
            onRefreshPipedInvidious = onRefreshPiped,
            onEditYouTubeApiKey = onEditYtKey,
            onEditJamendoClientId = onEditJamendoKey,
        )

        SettingsPage.BACKUP_DATA -> BackupDataPage(
            logCount = diagnosticEntries.size,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onRequestResetSettings = onRequestResetSettings,
            onOpenDiagnosticsLog = { onNavigate(SettingsPage.DIAGNOSTICS_LOG) },
        )

        SettingsPage.DIAGNOSTICS_LOG -> DiagnosticsLogPage(
            entries = diagnosticEntries,
            contentPadding = contentPadding,
            onCopyAll = {
                val footer = "LiquidMusic ${BuildConfig.VERSION_NAME} · API ${Build.VERSION.SDK_INT}"
                val text = container.diagnosticsLogger.exportText(footer = footer)
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("LiquidMusic Diagnostics", text))
                onShowMessage("診断ログをクリップボードにコピーしました")
            },
            onClearAll = {
                container.diagnosticsLogger.clear()
                onShowMessage("診断ログを消去しました")
            },
        )

        SettingsPage.NOTIFICATIONS_SYSTEM -> NotificationsSystemPage(
            settings = settings,
            notificationGranted = notificationGranted,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onDynamicShortcutsChange = { enabled ->
                scope.launch {
                    container.settingsDataStore.updateDynamicShortcutsEnabled(enabled)
                    AppShortcutsManager.syncDynamicShortcuts(context, enabled, pins, container.diagnosticsLogger)
                }
            },
            onSyncShortcutsNow = {
                AppShortcutsManager.syncDynamicShortcuts(
                    context = context,
                    enabled = settings.dynamicShortcutsEnabled,
                    pins = pins,
                    logger = container.diagnosticsLogger,
                )
                onShowMessage("App Shortcuts を同期しました")
            },
        )

        SettingsPage.UPDATES_ABOUT -> UpdatesAboutPage(
            settings = settings,
            checkingUpdate = checkingUpdate,
            updateResult = updateResult,
            downloadProgress = downloadProgress,
            downloadingApk = downloadingApk,
            contentPadding = contentPadding,
            highlightedItemId = highlightedItemId,
            onAutoUpdateChange = { enabled ->
                scope.launch { container.settingsDataStore.updateCacheAndUpdates(autoUpdateCheckEnabled = enabled) }
            },
            onUpdateFrequencyChange = { freq ->
                scope.launch { container.settingsDataStore.updateCacheAndUpdates(updateCheckFrequency = freq) }
            },
            onCheckNow = onCheckUpdateNow,
            onDownloadAndInstall = onDownloadAndInstall,
            onSkipVersion = { tag ->
                scope.launch {
                    container.settingsDataStore.updateCacheAndUpdates(skippedUpdateVersion = tag)
                    onShowMessage("$tag をスキップしました")
                }
            },
            onClearSkippedVersion = {
                scope.launch {
                    container.settingsDataStore.updateCacheAndUpdates(skippedUpdateVersion = "")
                    onShowMessage("スキップ設定を解除しました")
                }
            },
            onOpenGitHubUrl = onOpenExternalUrl,
            onOpenLicenses = { onNavigate(SettingsPage.LICENSES) },
        )

        SettingsPage.LICENSES -> LicensesPage(
            contentPadding = contentPadding,
            onCopiedNotice = { onShowMessage("THIRD_PARTY_NOTICES をコピーしました") },
        )

        SettingsPage.ROOT -> Unit
    }
}
