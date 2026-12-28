package com.amiami.liquidmusic

import android.app.Application
import android.content.Context
import com.amiami.liquidmusic.data.backup.BackupManager
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.local.db.LiquidMusicDatabase
import com.amiami.liquidmusic.data.lyrics.LyricsRepository
import com.amiami.liquidmusic.data.remote.NetworkFactory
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
import okhttp3.OkHttpClient

/**
 * Manual dependency container wiring Phase 1 data layer singletons for Phase 2+ services and ViewModels.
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
}

class LiquidMusicApplication : Application() {
    val container: LiquidMusicContainer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LiquidMusicContainer(this)
    }
}
