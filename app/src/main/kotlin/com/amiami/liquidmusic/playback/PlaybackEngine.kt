package com.amiami.liquidmusic.playback

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.download.OfflineDownloadManager
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.remote.sources.AudiusClient
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.domain.model.RepeatMode
import com.amiami.liquidmusic.domain.model.ResumeState
import com.amiami.liquidmusic.domain.model.ResumeTrackRef
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.playback.audiofx.AudioEffectController
import com.amiami.liquidmusic.playback.source.LiquidMusicDataSourceFactory
import com.amiami.liquidmusic.playback.source.TrackMediaItemMapper
import com.amiami.liquidmusic.playback.source.YouTubeStreamResolveCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Owns the Media3 [ExoPlayer] instance and orchestrates:
 * - Single-playlist native gapless playback + optional crossfade envelope
 * - Queue manipulation, shuffle, repeat Off/All/One, 3-second previous rule, autoplay
 * - Automatic YouTube client rotation on HTTP 403 / expired URL / network errors
 * - Resume queue/position persistence & restoration
 * - Sleep timer countdown with 3-second fade-out & End-of-Track stop
 * - Synchronous pure-Kotlin `LiquidMusicDspAudioProcessor` wired into `DefaultAudioSink`
 *   (AudioOffload strictly disabled so DSP runs sample-accurately on all streams)
 */
@OptIn(UnstableApi::class)
class PlaybackEngine(
    context: Context,
    dataSourceFactory: LiquidMusicDataSourceFactory,
    private val resolveCoordinator: YouTubeStreamResolveCoordinator,
    private val audioEffectController: AudioEffectController,
    private val libraryRepository: LibraryRepository,
    private val settingsDataStore: SettingsDataStore,
    private val audiusClient: AudiusClient,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val logger: DiagnosticsLogger? = null,
    private val onInvalidateAudioCache: ((String) -> Unit)? = null,
) {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val queueTracks: MutableList<Track> = mutableListOf()
    private val volumeMixer = PlaybackVolumeMixer()
    private var tickerJob: Job? = null
    private var autoplayJob: Job? = null
    private var lastResumeSaveMs: Long = 0L
    private var crossfadeEnabled: Boolean = false
    private var crossfadeDurationSec: Float = 3.5f
    private var autoplayEnabled: Boolean = false
    private var rememberPlayback: Boolean = true
    private var seekIncrementSec: Int = 10
    private var maxPlayHistoryCount: Int = LibraryRepository.MAX_HISTORY_ENTRIES
    private var lastRecordedTrackId: String? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val renderersFactory = object : DefaultRenderersFactory(context.applicationContext) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParameters: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(context)
            // Keep enableFloatOutput = false so Media3 1.11.2 DefaultAudioSink.configure() always
            // includes our custom audioProcessorChain (ToInt16 -> LiquidMusicDsp -> Sonic).
            .setEnableFloatOutput(false)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
            .setAudioProcessors(arrayOf(audioEffectController.dspAudioProcessor))
            .setAudioOffloadSupportProvider { _, _ -> AudioOffloadSupport.DEFAULT_UNSUPPORTED }
            .build()
    }

    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext, renderersFactory)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(YouTubeAwareLoadErrorHandlingPolicy()),
        )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private val sleepTimerController = SleepTimerController(
        scope = mainScope,
        onFadeVolume = { factor ->
            volumeMixer.setSleepFadeMultiplier(factor)
            applyEffectiveVolume()
        },
        onTimerFinished = {
            player.pause()
            saveResumeStateNow()
            syncStateFromPlayer()
        },
    )

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val isAutoAdvance = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            if (isAutoAdvance && sleepTimerController.onTrackEnded()) {
                player.pause()
                saveResumeStateNow()
            }

            val current = currentTrackOrNull()
            current?.youtubeId?.let { resolveCoordinator.reset(it) }
            if (current != null && current.id != lastRecordedTrackId) {
                lastRecordedTrackId = current.id
                val maxHist = maxPlayHistoryCount
                ioScope.launch {
                    runCatching { libraryRepository.recordPlay(current, maxHistory = maxHist) }
                        .onFailure { logger?.warn("recordPlay failed for ${current.id}", it) }
                }
            }
            applyEffectiveVolume()
            syncStateFromPlayer(clearError = true)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startTicker()
            } else {
                stopTicker()
                saveResumeStateNow()
            }
            syncStateFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                if (sleepTimerController.onTrackEnded()) {
                    player.pause()
                } else if (autoplayEnabled && currentTrackOrNull() != null) {
                    triggerAutoplay(currentTrackOrNull()!!)
                }
                saveResumeStateNow()
            }
            syncStateFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncStateFromPlayer()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncStateFromPlayer()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            syncStateFromPlayer()
        }

        override fun onPlayerError(error: PlaybackException) {
            val current = currentTrackOrNull()
            val httpError = PlaybackErrorClassifier.findCause<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>(error)
            val rootCause = generateSequence<Throwable>(error) { it.cause }.lastOrNull()
            logger?.error(
                "PlaybackError",
                "code=${error.errorCode}",
                httpError?.let { "http=${it.responseCode}" } ?: "",
                "yt=${current?.youtubeId.orEmpty()}",
                current?.title.orEmpty(),
                rootCause?.let { "root=${it::class.java.simpleName}: ${it.message}" } ?: "",
                error,
            )

            val ytId = current?.youtubeId
            if (current != null && current.isYouTube && !ytId.isNullOrBlank()) {
                val retryable = PlaybackErrorClassifier.isRetryableYouTubeError(error)
                if (resolveCoordinator.markFailedAndShouldRetry(ytId, retryable)) {
                    val retryIndex = player.currentMediaItemIndex
                    val retryPos = player.currentPosition.coerceAtLeast(0L)
                    onInvalidateAudioCache?.invoke("${TrackMediaItemMapper.CACHE_KEY_YT_PREFIX}$ytId")
                    logger?.yt("Retrying YouTube track $ytId at ${retryPos}ms with next client")
                    player.seekTo(retryIndex, retryPos)
                    player.prepare()
                    player.play()
                    return
                }
            }

            player.playWhenReady = false
            player.stop()
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                lastErrorMessage = PlaybackErrorClassifier.formatUserFacingError(
                    error = error,
                    isYouTube = current?.isYouTube == true,
                ),
            )
            saveResumeStateNow()
        }
    }

    init {
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                    .build(),
            )
            .build()
        player.addListener(playerListener)

        mainScope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                autoplayEnabled = settings.autoplay
                rememberPlayback = settings.rememberPlayback
                crossfadeEnabled = settings.crossfadeEnabled
                crossfadeDurationSec = settings.crossfadeDurationSec
                seekIncrementSec = settings.seekIncrementSec
                maxPlayHistoryCount = settings.maxPlayHistoryCount
                player.setHandleAudioBecomingNoisy(settings.pauseOnBluetoothDisconnect)
                val targetSpeed = settings.playbackSpeed.coerceIn(0.5f, 2.5f)
                if (player.playbackParameters.speed != targetSpeed) {
                    player.playbackParameters = PlaybackParameters(targetSpeed, 1.0f)
                }
                if (!crossfadeEnabled) {
                    applyEffectiveVolume()
                }
                syncStateFromPlayer()
            }
        }

        mainScope.launch {
            sleepTimerController.mode.collect { mode ->
                _state.value = _state.value.copy(sleepTimerMode = mode)
            }
        }

        mainScope.launch {
            sleepTimerController.remainingMs.collect { remaining ->
                _state.value = _state.value.copy(sleepTimerRemainingMs = remaining)
            }
        }
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        tracks[safeIndex].youtubeId?.let { resolveCoordinator.reset(it) }
        lastRecordedTrackId = null
        queueTracks.clear()
        queueTracks.addAll(tracks)

        val mediaItems = tracks.map { track ->
            val offlinePath = resolveOfflinePathFast(track)
            TrackMediaItemMapper.toMediaItem(track, offlineAudioPath = offlinePath)
        }
        player.setMediaItems(mediaItems, safeIndex, startPositionMs.coerceAtLeast(0L))
        player.prepare()
        player.playWhenReady = autoPlay
        applyEffectiveVolume()
        syncStateFromPlayer(clearError = true)
    }

    fun togglePlayPause() {
        if (player.mediaItemCount == 0) return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0, 0L)
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
    }

    fun play() {
        if (player.mediaItemCount == 0) return
        if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        player.play()
    }

    fun pause() {
        player.pause()
        saveResumeStateNow()
    }

    fun getLivePositionMs(): Long = player.currentPosition.coerceAtLeast(0L)

    fun seekTo(positionMs: Long) {
        if (player.mediaItemCount == 0) return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        syncStateFromPlayer()
    }

    fun seekBy(deltaMs: Long) {
        if (player.mediaItemCount == 0) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
        val target = (player.currentPosition + deltaMs).let { raw ->
            if (duration != null) raw.coerceIn(0L, duration) else raw.coerceAtLeast(0L)
        }
        player.seekTo(target)
        syncStateFromPlayer()
    }

    fun seekForwardByConfiguredIncrement() = seekBy(seekIncrementSec * 1000L)

    fun seekBackwardByConfiguredIncrement() = seekBy(-seekIncrementSec * 1000L)

    fun skipNext() {
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (player.repeatMode == Player.REPEAT_MODE_ALL && player.mediaItemCount > 0) {
            player.seekTo(0, 0L)
        }
        syncStateFromPlayer()
    }

    fun skipPrevious() {
        val action = QueueAndCrossfadeLogic.decidePreviousAction(
            positionMs = player.currentPosition,
            currentIndex = player.currentMediaItemIndex,
            hasPreviousInPlayer = player.hasPreviousMediaItem(),
        )
        when (action) {
            PreviousAction.RESTART_CURRENT -> player.seekTo(0L)
            PreviousAction.SKIP_TO_PREVIOUS -> player.seekToPreviousMediaItem()
        }
        syncStateFromPlayer()
    }

    fun addPlayNext(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (queueTracks.isEmpty()) {
            playQueue(tracks, startIndex = 0, autoPlay = true)
            return
        }
        val insertIndex = (player.currentMediaItemIndex + 1).coerceIn(0, queueTracks.size)
        queueTracks.addAll(insertIndex, tracks)
        val items = tracks.map { TrackMediaItemMapper.toMediaItem(it, resolveOfflinePathFast(it)) }
        player.addMediaItems(insertIndex, items)
        syncStateFromPlayer()
    }

    fun addPlayLast(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (queueTracks.isEmpty()) {
            playQueue(tracks, startIndex = 0, autoPlay = true)
            return
        }
        queueTracks.addAll(tracks)
        val items = tracks.map { TrackMediaItemMapper.toMediaItem(it, resolveOfflinePathFast(it)) }
        player.addMediaItems(items)
        syncStateFromPlayer()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in queueTracks.indices || toIndex !in queueTracks.indices || fromIndex == toIndex) return
        val moved = queueTracks.removeAt(fromIndex)
        queueTracks.add(toIndex, moved)
        player.moveMediaItem(fromIndex, toIndex)
        syncStateFromPlayer()
    }

    fun removeQueueItem(index: Int) {
        if (index !in queueTracks.indices) return
        if (index == player.currentMediaItemIndex && queueTracks.size == 1) {
            player.stop()
            player.clearMediaItems()
            queueTracks.clear()
        } else {
            queueTracks.removeAt(index)
            player.removeMediaItem(index)
        }
        syncStateFromPlayer()
    }

    fun clearUpcoming() {
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx < 0 || currentIdx + 1 >= queueTracks.size) return
        val from = currentIdx + 1
        val to = queueTracks.size
        queueTracks.subList(from, to).clear()
        player.removeMediaItems(from, to)
        syncStateFromPlayer()
    }

    fun setShuffle(enabled: Boolean) {
        player.shuffleModeEnabled = enabled
        syncStateFromPlayer()
    }

    fun cycleRepeatMode() {
        setRepeatMode(currentRepeatMode().next())
    }

    fun setRepeatMode(mode: RepeatMode) {
        player.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        syncStateFromPlayer()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        player.playbackParameters = PlaybackParameters(clamped, 1.0f)
        ioScope.launch { settingsDataStore.updatePlayback(playbackSpeed = clamped) }
        syncStateFromPlayer()
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        crossfadeEnabled = enabled
        applyEffectiveVolume()
        ioScope.launch { settingsDataStore.updatePlayback(crossfadeEnabled = enabled) }
        syncStateFromPlayer()
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        autoplayEnabled = enabled
        ioScope.launch { settingsDataStore.updatePlayback(autoplay = enabled) }
        syncStateFromPlayer()
    }

    fun setSleepTimer(mode: SleepTimerMode) {
        sleepTimerController.setMode(mode)
        ioScope.launch { settingsDataStore.updatePlayback(sleepTimerMode = mode) }
    }

    fun restoreResumeStateIfEmpty() {
        if (queueTracks.isNotEmpty()) return
        mainScope.launch {
            val settings = settingsDataStore.getSettings()
            if (!settings.rememberPlayback) return@launch
            val resume = settingsDataStore.getResumeState() ?: return@launch
            if (resume.queue.isEmpty()) return@launch

            val restoredTracks = mutableListOf<Track>()
            var restoredIndex = -1
            withContext(Dispatchers.IO) {
                resume.queue.forEachIndexed { idx, ref ->
                    val track = if (ref.isLocal) {
                        libraryRepository.getTrackById(ref.id)
                    } else {
                        libraryRepository.getTrackById(ref.id) ?: ref.toTrack()
                    }
                    if (track != null) {
                        if (idx == resume.currentIndex) restoredIndex = restoredTracks.size
                        restoredTracks.add(track)
                    }
                }
            }
            if (restoredTracks.isEmpty() || restoredIndex < 0) return@launch
            if (queueTracks.isNotEmpty()) return@launch

            player.shuffleModeEnabled = resume.shuffle
            setRepeatMode(RepeatMode.fromWireValue(resume.repeatMode))
            playQueue(
                tracks = restoredTracks,
                startIndex = restoredIndex,
                startPositionMs = resume.positionMs,
                autoPlay = false,
            )
            logger?.info("Restored resume queue (${restoredTracks.size} tracks, idx=$restoredIndex, pos=${resume.positionMs}ms)")
        }
    }

    fun saveResumeStateNow() {
        if (!rememberPlayback || queueTracks.isEmpty()) return
        val snapshotTracks = queueTracks.take(ResumeState.MAX_SAVED_QUEUE)
        val currentIdx = player.currentMediaItemIndex.coerceIn(0, snapshotTracks.lastIndex)
        val position = player.currentPosition.coerceAtLeast(0L)
        val shuffle = player.shuffleModeEnabled
        val repeat = currentRepeatMode().wireValue
        lastResumeSaveMs = System.currentTimeMillis()

        ioScope.launch {
            runCatching {
                settingsDataStore.saveResumeState(
                    ResumeState(
                        queue = snapshotTracks.map { ResumeTrackRef.fromTrack(it) },
                        currentIndex = currentIdx,
                        positionMs = position,
                        shuffle = shuffle,
                        repeatMode = repeat,
                    ),
                )
            }
        }
    }

    fun release() {
        saveResumeStateNow()
        stopTicker()
        autoplayJob?.cancel()
        sleepTimerController.release()
        player.removeListener(playerListener)
        player.release()
        mainScope.cancel()
        ioScope.cancel()
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = mainScope.launch {
            while (isActive) {
                applyEffectiveVolume()
                syncStateFromPlayer()
                val now = System.currentTimeMillis()
                if (now - lastResumeSaveMs >= RESUME_SAVE_INTERVAL_MS) {
                    saveResumeStateNow()
                }
                delay(TICKER_INTERVAL_MS)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    /**
     * Combines independent playback envelope stages without overwriting another's multiplier:
     * `effective = baseVolume * crossfade * sleepFade`.
     *
     * Auto-headroom, loudness, EQ, bass boost, stereo widening, and soft limiting execute
     * synchronously sample-by-sample inside `LiquidMusicDspAudioProcessor`.
     */
    private fun applyEffectiveVolume() {
        val xfMultiplier = CrossfadeEnvelope.computeVolumeMultiplier(
            positionMs = player.currentPosition,
            durationMs = player.duration.coerceAtLeast(0L),
            crossfadeEnabled = crossfadeEnabled,
            crossfadeDurationSec = crossfadeDurationSec,
        )
        volumeMixer.setCrossfadeMultiplier(xfMultiplier)
        player.volume = volumeMixer.effectiveVolume()
    }

    private fun triggerAutoplay(seedTrack: Track) {
        if (autoplayJob?.isActive == true || seedTrack.artist.isBlank()) return
        autoplayJob = mainScope.launch {
            val existingIds = queueTracks.map { it.id }.toHashSet()
            val candidates = withContext(Dispatchers.IO) {
                runCatching { audiusClient.searchTracks(seedTrack.artist, limit = 12) }
                    .getOrDefault(emptyList())
                    .filter { it.id !in existingIds }
            }
            if (candidates.isNotEmpty()) {
                val startIdx = queueTracks.size
                queueTracks.addAll(candidates)
                val items = candidates.map { TrackMediaItemMapper.toMediaItem(it, resolveOfflinePathFast(it)) }
                player.addMediaItems(items)
                player.seekTo(startIdx, 0L)
                player.prepare()
                player.play()
                logger?.info("Autoplay appended ${candidates.size} tracks based on '${seedTrack.artist}'")
            }
        }
    }

    private fun resolveOfflinePathFast(track: Track): String? =
        if (!track.isDownloaded) {
            null
        } else {
            runBlocking(Dispatchers.IO) {
                offlineDownloadManager.resolveOfflineAudioFile(track.id)?.absolutePath
            }
        }

    private fun currentTrackOrNull(): Track? =
        queueTracks.getOrNull(player.currentMediaItemIndex)

    private fun currentRepeatMode(): RepeatMode = when (player.repeatMode) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }

    private fun syncStateFromPlayer(clearError: Boolean = false) {
        val idx = player.currentMediaItemIndex
        val current = queueTracks.getOrNull(idx)
        val rawDuration = player.duration
        val durationMs = if (rawDuration != C.TIME_UNSET && rawDuration > 0L) {
            rawDuration
        } else {
            current?.durationMs ?: 0L
        }
        _state.value = _state.value.copy(
            queue = queueTracks.toList(),
            currentIndex = idx,
            currentTrack = current,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            positionUpdatedElapsedMs = SystemClock.elapsedRealtime(),
            durationMs = durationMs,
            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = currentRepeatMode(),
            playbackSpeed = player.playbackParameters.speed,
            autoplayEnabled = autoplayEnabled,
            crossfadeEnabled = crossfadeEnabled,
            crossfadeDurationSec = crossfadeDurationSec,
            lastErrorMessage = if (clearError) null else _state.value.lastErrorMessage,
        )
    }

    companion object {
        private const val TICKER_INTERVAL_MS = 250L
        private const val RESUME_SAVE_INTERVAL_MS = 4_000L
    }
}
