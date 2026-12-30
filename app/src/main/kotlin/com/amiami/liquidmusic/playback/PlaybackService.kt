package com.amiami.liquidmusic.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.amiami.liquidmusic.LiquidMusicApplication
import com.amiami.liquidmusic.MainActivity
import com.amiami.liquidmusic.playback.source.LiquidMusicDataSourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Foreground Media3 [MediaSessionService] hosting background audio playback, media notification,
 * lock screen / Bluetooth AVRCP controls, and AudioFX lifecycle.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var playbackEngine: PlaybackEngine? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as LiquidMusicApplication
        val container = app.container

        val dataSourceFactory = LiquidMusicDataSourceFactory(
            context = this,
            httpClient = container.httpClient,
            audioCacheManager = container.audioCacheManager,
            resolveCoordinator = container.youTubeStreamResolveCoordinator,
            offlineFileByTrackId = { trackId ->
                runBlocking(Dispatchers.IO) {
                    container.offlineDownloadManager.resolveOfflineAudioFile(trackId)
                }
            },
            offlineFileByYouTubeId = { videoId ->
                runBlocking(Dispatchers.IO) {
                    container.offlineDownloadManager.resolveOfflineAudioFile("yt$videoId")
                }
            },
            isWifiOnlyStreamingEnabled = {
                runCatching { runBlocking(Dispatchers.IO) { container.settingsDataStore.getSettings().wifiOnlyStreaming } }
                    .getOrDefault(false)
            },
            isOnUnmeteredWifi = {
                container.networkPolicyChecker.isOnUnmeteredWifi()
            },
            logger = container.diagnosticsLogger,
        )

        val engine = PlaybackEngine(
            context = this,
            dataSourceFactory = dataSourceFactory,
            resolveCoordinator = container.youTubeStreamResolveCoordinator,
            audioEffectController = container.audioEffectController,
            libraryRepository = container.libraryRepository,
            settingsDataStore = container.settingsDataStore,
            audiusClient = container.audiusClient,
            offlineDownloadManager = container.offlineDownloadManager,
            logger = container.diagnosticsLogger,
            onInvalidateAudioCache = { cacheKey -> container.audioCacheManager.removeKey(cacheKey) },
        )
        engine.restoreResumeStateIfEmpty()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val session = MediaSession.Builder(this, engine.player)
            .setSessionActivity(sessionActivity)
            .build()

        playbackEngine = engine
        mediaSession = session
        container.outputSwitcherController.startObserving()
        container.playbackController.attachEngine(engine)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        playbackEngine?.saveResumeStateNow()
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        val app = application as? LiquidMusicApplication
        app?.container?.playbackController?.detachEngine()
        app?.container?.outputSwitcherController?.stopObserving()

        mediaSession?.run {
            release()
        }
        mediaSession = null
        playbackEngine?.release()
        playbackEngine = null
        super.onDestroy()
    }
}
