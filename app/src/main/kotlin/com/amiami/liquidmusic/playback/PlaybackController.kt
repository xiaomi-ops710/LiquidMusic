package com.amiami.liquidmusic.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.amiami.liquidmusic.domain.model.RepeatMode
import com.amiami.liquidmusic.domain.model.SleepTimerMode
import com.amiami.liquidmusic.domain.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * App-scoped facade connecting future ViewModels/UI to [PlaybackService] and [PlaybackEngine].
 * Automatically starts the foreground service when playback commands are invoked.
 */
@OptIn(UnstableApi::class)
class PlaybackController(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var engine: PlaybackEngine? = null
    private var engineStateJob: Job? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val pendingActions = mutableListOf<(PlaybackEngine) -> Unit>()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    fun attachEngine(activeEngine: PlaybackEngine) {
        engine = activeEngine
        engineStateJob?.cancel()
        engineStateJob = scope.launch {
            activeEngine.state.collect { _state.value = it }
        }
        val queued = pendingActions.toList()
        pendingActions.clear()
        queued.forEach { it(activeEngine) }
    }

    fun detachEngine() {
        engineStateJob?.cancel()
        engineStateJob = null
        engine = null
    }

    fun ensureServiceConnected() {
        if (mediaControllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        mediaControllerFuture = future
        future.addListener(
            {
                runCatching { mediaController = future.get() }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        dispatch { it.playQueue(tracks, startIndex, startPositionMs, autoPlay) }
    }

    fun togglePlayPause() = dispatch { it.togglePlayPause() }
    fun play() = dispatch { it.play() }
    fun pause() = dispatchIfAttached { it.pause() }
    fun getLivePositionMs(): Long = engine?.getLivePositionMs() ?: _state.value.positionMs
    fun seekTo(positionMs: Long) = dispatchIfAttached { it.seekTo(positionMs) }
    fun seekForwardByConfiguredIncrement() = dispatchIfAttached { it.seekForwardByConfiguredIncrement() }
    fun seekBackwardByConfiguredIncrement() = dispatchIfAttached { it.seekBackwardByConfiguredIncrement() }
    fun skipNext() = dispatchIfAttached { it.skipNext() }
    fun skipPrevious() = dispatchIfAttached { it.skipPrevious() }
    fun addPlayNext(tracks: List<Track>) = dispatch { it.addPlayNext(tracks) }
    fun addPlayLast(tracks: List<Track>) = dispatch { it.addPlayLast(tracks) }
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = dispatchIfAttached { it.moveQueueItem(fromIndex, toIndex) }
    fun removeQueueItem(index: Int) = dispatchIfAttached { it.removeQueueItem(index) }
    fun clearUpcoming() = dispatchIfAttached { it.clearUpcoming() }
    fun setShuffle(enabled: Boolean) = dispatchIfAttached { it.setShuffle(enabled) }
    fun cycleRepeatMode() = dispatchIfAttached { it.cycleRepeatMode() }
    fun setRepeatMode(mode: RepeatMode) = dispatchIfAttached { it.setRepeatMode(mode) }
    fun setPlaybackSpeed(speed: Float) = dispatchIfAttached { it.setPlaybackSpeed(speed) }
    fun setCrossfadeEnabled(enabled: Boolean) = dispatchIfAttached { it.setCrossfadeEnabled(enabled) }
    fun setAutoplayEnabled(enabled: Boolean) = dispatchIfAttached { it.setAutoplayEnabled(enabled) }
    fun setSleepTimer(mode: SleepTimerMode) = dispatchIfAttached { it.setSleepTimer(mode) }

    fun releaseController() {
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        mediaController = null
    }

    private fun dispatch(action: (PlaybackEngine) -> Unit) {
        val active = engine
        if (active != null) {
            action(active)
        } else {
            pendingActions.add(action)
            runCatching {
                appContext.startForegroundService(Intent(appContext, PlaybackService::class.java))
            }.onFailure {
                appContext.startService(Intent(appContext, PlaybackService::class.java))
            }
            ensureServiceConnected()
        }
    }

    private fun dispatchIfAttached(action: (PlaybackEngine) -> Unit) {
        engine?.let(action)
    }
}
