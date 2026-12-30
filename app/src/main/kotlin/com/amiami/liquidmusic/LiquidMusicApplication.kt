package com.amiami.liquidmusic

import android.app.Application
import android.content.Context
import com.amiami.liquidmusic.data.backup.BackupManager
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.download.OfflineDownloadManager
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.local.db.LiquidMusicDatabase
import com.amiami.liquidmusic.data.local.media.LocalAudioImporter
import com.amiami.liquidmusic.data.lyrics.LyricsRepository
import com.amiami.liquidmusic.data.remote.AndroidNetworkPolicyChecker
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.NetworkPolicyChecker
import com.amiami.liquidmusic.data.update.GitHubReleaseUpdater
import com.amiami.liquidmusic.data.remote.sources.AudiusClient
import com.amiami.liquidmusic.data.remote.sources.InternetArchiveClient
import com.amiami.liquidmusic.data.remote.sources.ItunesClient
import com.amiami.liquidmusic.data.remote.sources.JamendoClient
import com.amiami.liquidmusic.data.remote.sources.WikimediaCommonsClient
import com.amiami.liquidmusic.data.remote.youtube.InnerTubeClient
import com.amiami.liquidmusic.data.remote.youtube.PipedInvidiousClient
import com.amiami.liquidmusic.data.remote.youtube.YouTubeDataApiClient
import com.amiami.liquidmusic.data.remote.youtube.newpipe.NewPipeYouTubeResolver
import com.amiami.liquidmusic.data.repository.HomeFeedRepository
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.data.repository.MusicCatalogRepository
import com.amiami.liquidmusic.data.repository.RadioRepository
import com.amiami.liquidmusic.data.repository.YouTubeRepository
import com.amiami.liquidmusic.playback.PlaybackController
import com.amiami.liquidmusic.playback.audiofx.AudioEffectController
import com.amiami.liquidmusic.playback.output.OutputSwitcherController
import com.amiami.liquidmusic.playback.source.AudioCacheManager
import com.amiami.liquidmusic.playback.source.YouTubeStreamResolveCoordinator
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.File

/**
 * Manual dependency container wiring Phase 1 data layer and Phase 2 native playback singletons.
 */
class LiquidMusicContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val diagnosticsLogger: DiagnosticsLogger = DiagnosticsLogger()
    val httpClient: OkHttpClient = NetworkFactory.createOkHttpClient()

    val database: LiquidMusicDatabase = LiquidMusicDatabase.create(appContext)
    val settingsDataStore: SettingsDataStore = SettingsDataStore.create(appContext)

    val libraryRepository: LibraryRepository = LibraryRepository(database)

    val youTubeDataApiClient: YouTubeDataApiClient = YouTubeDataApiClient(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )
    val innerTubeClient: InnerTubeClient = InnerTubeClient(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )
    val newPipeYouTubeResolver: NewPipeYouTubeResolver = NewPipeYouTubeResolver(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )
    val pipedInvidiousClient: PipedInvidiousClient = PipedInvidiousClient(
        httpClient = httpClient,
        settingsDataStore = settingsDataStore,
        logger = diagnosticsLogger,
    )

    val youTubeRepository: YouTubeRepository = YouTubeRepository(
        dataApiClient = youTubeDataApiClient,
        searchProviders = listOf(innerTubeClient, pipedInvidiousClient, newPipeYouTubeResolver),
        streamResolvers = listOf(innerTubeClient, newPipeYouTubeResolver, pipedInvidiousClient),
        logger = diagnosticsLogger,
    )

    val audiusClient: AudiusClient = AudiusClient(httpClient = httpClient, logger = diagnosticsLogger)
    val itunesClient: ItunesClient = ItunesClient(httpClient = httpClient, logger = diagnosticsLogger)
    val internetArchiveClient: InternetArchiveClient = InternetArchiveClient(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )
    val wikimediaCommonsClient: WikimediaCommonsClient = WikimediaCommonsClient(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )
    val jamendoClient: JamendoClient = JamendoClient(httpClient = httpClient, logger = diagnosticsLogger)

    val musicCatalogRepository: MusicCatalogRepository = MusicCatalogRepository(
        youTubeRepository = youTubeRepository,
        audiusClient = audiusClient,
        itunesClient = itunesClient,
        internetArchiveClient = internetArchiveClient,
        wikimediaCommonsClient = wikimediaCommonsClient,
        jamendoClient = jamendoClient,
        libraryRepository = libraryRepository,
        settingsDataStore = settingsDataStore,
    )

    val homeFeedRepository: HomeFeedRepository = HomeFeedRepository(
        youTubeRepository = youTubeRepository,
        libraryRepository = libraryRepository,
        metadataCacheDao = database.metadataCacheDao(),
        settingsDataStore = settingsDataStore,
        logger = diagnosticsLogger,
    )

    val radioRepository: RadioRepository = RadioRepository(
        audiusClient = audiusClient,
        itunesClient = itunesClient,
        libraryRepository = libraryRepository,
    )

    val lyricsRepository: LyricsRepository = LyricsRepository(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )

    val backupManager: BackupManager = BackupManager(
        db = database,
        settingsDataStore = settingsDataStore,
    )

    // Phase 2: Native Media3 playback, caching, AudioFX, OutputSwitcher, importer & offline downloads
    val audioCacheManager: AudioCacheManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val maxMb = runCatching { runBlocking { settingsDataStore.getSettings().audioCacheMaxMb } }
            .getOrDefault(AudioCacheManager.DEFAULT_MAX_CACHE_MB)
        AudioCacheManager(
            context = appContext,
            initialMaxMb = maxMb,
            logger = diagnosticsLogger,
        )
    }

    val networkPolicyChecker: NetworkPolicyChecker = AndroidNetworkPolicyChecker(appContext)

    val releaseUpdater: GitHubReleaseUpdater = GitHubReleaseUpdater(
        httpClient = httpClient,
        logger = diagnosticsLogger,
    )

    val youTubeStreamResolveCoordinator: YouTubeStreamResolveCoordinator =
        YouTubeStreamResolveCoordinator(
            youTubeRepository = youTubeRepository,
            logger = diagnosticsLogger,
            settingsDataStore = settingsDataStore,
            innerTubeClient = innerTubeClient,
        )

    val audioEffectController: AudioEffectController = AudioEffectController(
        settingsDataStore = settingsDataStore,
        logger = diagnosticsLogger,
    )

    val outputSwitcherController: OutputSwitcherController = OutputSwitcherController(
        context = appContext,
        logger = diagnosticsLogger,
    )

    val localAudioImporter: LocalAudioImporter = LocalAudioImporter(
        context = appContext,
        libraryRepository = libraryRepository,
        logger = diagnosticsLogger,
    )

    val offlineDownloadManager: OfflineDownloadManager = OfflineDownloadManager(
        httpClient = httpClient,
        libraryRepository = libraryRepository,
        offlineDir = File(appContext.filesDir, "offline"),
        artworkDir = File(appContext.filesDir, "art_cache"),
        logger = diagnosticsLogger,
    )

    val playbackController: PlaybackController = PlaybackController(appContext)
}

class LiquidMusicApplication : Application() {
    val container: LiquidMusicContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiquidMusicContainer(this)
    }
}
