package com.amiami.liquidmusic.playback.source

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import java.io.File

/**
 * Bidirectional mapper between domain [Track] models and Media3 [MediaItem] instances.
 *
 * Uses synthetic `liquidmusic://youtube/<videoId>` URIs for YouTube tracks so that
 * [LiquidMusicDataSourceFactory] resolves fresh stream URLs lazily right before playback.
 */
object TrackMediaItemMapper {
    const val YOUTUBE_SCHEME = "liquidmusic"
    const val YOUTUBE_HOST = "youtube"
    const val CACHE_KEY_YT_PREFIX = "yt:"
    const val CACHE_KEY_TRACK_PREFIX = "tr:"
    const val CACHE_ONLY_YT_BASE_URL = "https://cache.liquidmusic.local/yt/"

    const val EXTRA_SOURCE = "liquidmusic.source"
    const val EXTRA_YOUTUBE_ID = "liquidmusic.youtubeId"
    const val EXTRA_COLLECTION_ID = "liquidmusic.collectionId"
    const val EXTRA_DURATION_MS = "liquidmusic.durationMs"
    const val EXTRA_STREAM_URL = "liquidmusic.streamUrl"
    const val EXTRA_ARTWORK_URL = "liquidmusic.artworkUrl"
    const val EXTRA_LOCAL_URI = "liquidmusic.localUri"
    const val EXTRA_LOCAL_ART_PATH = "liquidmusic.localArtPath"
    const val EXTRA_IS_DOWNLOADED = "liquidmusic.isDownloaded"

    fun toMediaItem(
        track: Track,
        offlineAudioPath: String? = null,
    ): MediaItem {
        val offlineFile = offlineAudioPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            ?.takeIf { it.exists() && it.isFile }

        val resolvedUri: Uri? = when {
            offlineFile != null -> Uri.fromFile(offlineFile)
            !track.localUri.isNullOrBlank() -> track.localUri.toUri()
            track.isYouTube -> buildYouTubeSyntheticUri(track.youtubeId!!)
            !track.streamUrl.isNullOrBlank() -> track.streamUrl.toUri()
            else -> null
        }

        val isOfflineOrLocal = offlineFile != null || track.isLocal
        val cacheKey = if (isOfflineOrLocal) null else cacheKeyFor(track)

        val extras = Bundle().apply {
            putString(EXTRA_SOURCE, track.source.wireValue)
            putString(EXTRA_YOUTUBE_ID, track.youtubeId)
            putString(EXTRA_COLLECTION_ID, track.collectionId)
            putLong(EXTRA_DURATION_MS, track.durationMs)
            putString(EXTRA_STREAM_URL, track.streamUrl)
            putString(EXTRA_ARTWORK_URL, track.artworkUrl)
            putString(EXTRA_LOCAL_URI, track.localUri)
            putString(EXTRA_LOCAL_ART_PATH, track.localArtPath)
            putBoolean(EXTRA_IS_DOWNLOADED, track.isDownloaded || offlineFile != null)
        }

        val artworkUri: Uri? = when {
            !track.localArtPath.isNullOrBlank() && File(track.localArtPath).exists() ->
                Uri.fromFile(File(track.localArtPath))
            !track.artworkUrl.isNullOrBlank() -> track.artworkUrl.toUri()
            else -> null
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist.ifBlank { null })
            .setAlbumTitle(track.album.ifBlank { null })
            .setArtworkUri(artworkUri)
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(resolvedUri ?: Uri.EMPTY)
            .setCustomCacheKey(cacheKey)
            .setMediaMetadata(metadata)
            .build()
    }

    fun fromMediaItem(mediaItem: MediaItem): Track {
        val meta = mediaItem.mediaMetadata
        val extras = meta.extras
        val source = AudioSource.fromWireValue(extras?.getString(EXTRA_SOURCE))
        return Track(
            id = mediaItem.mediaId,
            title = meta.title?.toString().orEmpty().ifBlank { "Untitled" },
            artist = meta.artist?.toString().orEmpty(),
            album = meta.albumTitle?.toString().orEmpty(),
            durationMs = extras?.getLong(EXTRA_DURATION_MS, 0L) ?: 0L,
            streamUrl = extras?.getString(EXTRA_STREAM_URL),
            artworkUrl = extras?.getString(EXTRA_ARTWORK_URL) ?: meta.artworkUri?.toString(),
            source = source,
            youtubeId = extras?.getString(EXTRA_YOUTUBE_ID),
            collectionId = extras?.getString(EXTRA_COLLECTION_ID),
            localUri = extras?.getString(EXTRA_LOCAL_URI),
            localArtPath = extras?.getString(EXTRA_LOCAL_ART_PATH),
            isDownloaded = extras?.getBoolean(EXTRA_IS_DOWNLOADED, false) ?: false,
        )
    }

    fun buildYouTubeSyntheticUri(videoId: String): Uri =
        Uri.Builder()
            .scheme(YOUTUBE_SCHEME)
            .authority(YOUTUBE_HOST)
            .appendPath(videoId)
            .build()

    fun extractYouTubeId(uri: Uri): String? {
        if (!YOUTUBE_SCHEME.equals(uri.scheme, ignoreCase = true)) return null
        if (!YOUTUBE_HOST.equals(uri.host, ignoreCase = true)) return null
        return uri.lastPathSegment?.takeIf { it.isNotBlank() }
    }

    fun cacheKeyFor(track: Track): String? = when {
        track.isLocal -> null
        track.isYouTube -> "$CACHE_KEY_YT_PREFIX${track.youtubeId}"
        !track.streamUrl.isNullOrBlank() -> "$CACHE_KEY_TRACK_PREFIX${track.id}"
        else -> null
    }
}
