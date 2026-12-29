package com.amiami.liquidmusic.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.amiami.liquidmusic.data.repository.YouTubeResolutionExhaustedException

enum class PreviousAction {
    RESTART_CURRENT,
    SKIP_TO_PREVIOUS,
}

/**
 * Pure Kotlin queue navigation, crossfade envelope, and YouTube retry classification logic.
 */
object QueueAndCrossfadeLogic {
    const val PREV_RESTART_THRESHOLD_MS = 3_000L

    fun decidePreviousAction(
        positionMs: Long,
        currentIndex: Int,
        hasPreviousInPlayer: Boolean,
    ): PreviousAction =
        if (positionMs > PREV_RESTART_THRESHOLD_MS || currentIndex <= 0 || !hasPreviousInPlayer) {
            PreviousAction.RESTART_CURRENT
        } else {
            PreviousAction.SKIP_TO_PREVIOUS
        }
}

/**
 * Matches `xfTick()` volume envelope from `legacy-web/app.js`.
 * Returns `1.0f` when crossfade is disabled (true gapless mode) or track is shorter than 12s.
 */
object CrossfadeEnvelope {
    const val MIN_TRACK_DURATION_MS = 12_000L
    const val FADE_IN_FLOOR = 0.25f
    const val FADE_OUT_FLOOR = 0.12f
    const val MAX_FADE_IN_SEC = 3.0f

    fun computeVolumeMultiplier(
        positionMs: Long,
        durationMs: Long,
        crossfadeEnabled: Boolean,
        crossfadeDurationSec: Float,
    ): Float {
        if (!crossfadeEnabled || durationMs < MIN_TRACK_DURATION_MS || crossfadeDurationSec <= 0f) {
            return 1.0f
        }
        val posSec = (positionMs.coerceAtLeast(0L)) / 1000f
        val durSec = durationMs / 1000f
        val fadeOutSec = crossfadeDurationSec.coerceIn(0.5f, 12f)
        val fadeInSec = minOf(MAX_FADE_IN_SEC, fadeOutSec)
        val remainingSec = (durSec - posSec).coerceAtLeast(0f)

        return when {
            remainingSec < fadeOutSec -> (remainingSec / fadeOutSec).coerceIn(FADE_OUT_FLOOR, 1.0f)
            posSec < fadeInSec -> (posSec / fadeInSec).coerceIn(FADE_IN_FLOOR, 1.0f)
            else -> 1.0f
        }
    }
}

@OptIn(UnstableApi::class)
object PlaybackErrorClassifier {
    fun isRetryableYouTubeError(error: PlaybackException): Boolean {
        if (findCause<YouTubeResolutionExhaustedException>(error) != null) {
            return false
        }
        val httpError = findCause<HttpDataSource.InvalidResponseCodeException>(error)
        if (httpError != null) {
            return isRetryableHttpStatus(httpError.responseCode)
        }
        return isRetryableErrorCode(error.errorCode)
    }

    fun formatUserFacingError(error: PlaybackException, isYouTube: Boolean): String {
        if (findCause<YouTubeResolutionExhaustedException>(error) != null) {
            return "YouTube の音声ストリームを取得できませんでした（別の曲をお試しください）"
        }
        val httpError = findCause<HttpDataSource.InvalidResponseCodeException>(error)
        if (httpError != null) {
            return when (httpError.responseCode) {
                403 -> if (isYouTube) {
                    "YouTube 音声の再生が拒否されました (HTTP 403)"
                } else {
                    "音声へのアクセスが拒否されました (HTTP 403)"
                }
                404, 410 -> "音声ストリームが見つかりませんでした (HTTP ${httpError.responseCode})"
                else -> "サーバーエラーで再生できませんでした (HTTP ${httpError.responseCode})"
            }
        }
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        ) {
            return "ネットワーク接続を確認してください"
        }
        return "再生エラーが発生しました (code=${error.errorCode})"
    }

    internal fun isRetryableHttpStatus(statusCode: Int): Boolean =
        statusCode in RETRYABLE_HTTP_CODES

    internal fun isRetryableErrorCode(errorCode: Int): Boolean =
        errorCode in RETRYABLE_ERROR_CODES

    internal inline fun <reified T : Throwable> findCause(throwable: Throwable?): T? {
        var current = throwable
        while (current != null) {
            if (current is T) return current
            current = current.cause
        }
        return null
    }

    private val RETRYABLE_HTTP_CODES = setOf(403, 404, 410, 429) + (500..599).toSet()

    private val RETRYABLE_ERROR_CODES = setOf(
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
    )
}

/**
 * Prevents ExoPlayer from silently retrying unrecoverable resolution failures or HTTP 403/404/410
 * responses multiple times before [PlaybackEngine] can rotate YouTube clients or surface an error.
 */
@OptIn(UnstableApi::class)
internal class YouTubeAwareLoadErrorHandlingPolicy : DefaultLoadErrorHandlingPolicy(1) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val ex = loadErrorInfo.exception
        if (PlaybackErrorClassifier.findCause<YouTubeResolutionExhaustedException>(ex) != null) {
            return C.TIME_UNSET
        }
        val httpError = PlaybackErrorClassifier.findCause<HttpDataSource.InvalidResponseCodeException>(ex)
        if (httpError != null && httpError.responseCode in NO_EXOPLAYER_RETRY_HTTP_CODES) {
            return C.TIME_UNSET
        }
        return super.getRetryDelayMsFor(loadErrorInfo)
    }

    companion object {
        private val NO_EXOPLAYER_RETRY_HTTP_CODES = setOf(403, 404, 410)
    }
}

/**
 * Recovers the single `(fromIndex, toIndex)` move operation from an old and newly reordered list.
 */
object QueueReorderHelper {
    fun <T> findSingleMove(oldList: List<T>, newList: List<T>): Pair<Int, Int>? {
        if (oldList.size != newList.size || oldList.size < 2) return null
        val firstDiff = oldList.indices.firstOrNull { oldList[it] != newList[it] } ?: return null
        val lastDiff = oldList.indices.lastOrNull { oldList[it] != newList[it] } ?: return null
        if (firstDiff == lastDiff) return null

        // Case 1: item moved forward (firstDiff -> lastDiff)
        val movedForward = oldList[firstDiff] == newList[lastDiff] &&
            (firstDiff until lastDiff).all { oldList[it + 1] == newList[it] }
        if (movedForward) return firstDiff to lastDiff

        // Case 2: item moved backward (lastDiff -> firstDiff)
        val movedBackward = oldList[lastDiff] == newList[firstDiff] &&
            (firstDiff until lastDiff).all { oldList[it] == newList[it + 1] }
        if (movedBackward) return lastDiff to firstDiff

        return null
    }
}
