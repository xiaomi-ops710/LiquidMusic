package com.amiami.liquidmusic.playback

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource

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
        val httpError = findCause<HttpDataSource.InvalidResponseCodeException>(error)
        if (httpError != null) {
            return isRetryableHttpStatus(httpError.responseCode)
        }
        return isRetryableErrorCode(error.errorCode)
    }

    internal fun isRetryableHttpStatus(statusCode: Int): Boolean =
        statusCode in RETRYABLE_HTTP_CODES

    internal fun isRetryableErrorCode(errorCode: Int): Boolean =
        errorCode in RETRYABLE_ERROR_CODES

    private inline fun <reified T : Throwable> findCause(throwable: Throwable?): T? {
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
