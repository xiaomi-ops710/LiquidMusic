package com.amiami.liquidmusic.data.local.media

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Imports local audio files chosen via Android SAF (`OpenMultipleDocuments` / `OpenDocumentTree`),
 * persists read permission, extracts ID3/container tags + embedded artwork via [MediaMetadataRetriever],
 * and stores metadata in [LibraryRepository] without copying huge audio blobs into SQLite.
 */
class LocalAudioImporter(
    context: Context,
    private val libraryRepository: LibraryRepository,
    private val logger: DiagnosticsLogger? = null,
) {
    private val appContext: Context = context.applicationContext
    private val artCacheDir: File = File(appContext.filesDir, "art_cache")

    suspend fun importUris(
        uris: List<Uri>,
        unknownArtistLabel: String = "Unknown Artist",
        unknownAlbumLabel: String = "Unknown Album",
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): List<Track> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        if (!artCacheDir.exists()) artCacheDir.mkdirs()

        val imported = mutableListOf<Track>()
        uris.forEachIndexed { index, uri ->
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

            val track = runCatching {
                extractTrack(uri, unknownArtistLabel, unknownAlbumLabel)
            }.onFailure { error ->
                logger?.warn("Failed to import local audio URI: $uri", error)
            }.getOrNull()

            if (track != null) {
                libraryRepository.addToLibrary(track)
                imported.add(track)
            }
            onProgress(index + 1, uris.size)
        }
        imported
    }

    private fun extractTrack(
        uri: Uri,
        unknownArtistLabel: String,
        unknownAlbumLabel: String,
    ): Track {
        val (displayName, fileSizeBytes) = queryOpenableColumns(uri)
        val fallbackTitle = displayName
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringBeforeLast('.').orEmpty().ifBlank { "Untitled" }

        val id = "up" + UUID.randomUUID().toString().replace("-", "").take(10)
        var title = fallbackTitle
        var artist = unknownArtistLabel
        var album = unknownAlbumLabel
        var durationMs = 0L
        var mimeType: String? = appContext.contentResolver.getType(uri)
        var localArtPath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotEmpty() }?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotEmpty() }?.let { artist = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.takeIf { it.isNotEmpty() }?.let { album = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0L }?.let { durationMs = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?.trim()?.takeIf { it.isNotEmpty() }?.let { mimeType = it }

            val embeddedPic = runCatching { retriever.embeddedPicture }.getOrNull()
            if (embeddedPic != null && embeddedPic.isNotEmpty()) {
                val artFile = File(artCacheDir, "$id.jpg")
                artFile.writeBytes(embeddedPic)
                localArtPath = artFile.absolutePath
            }
        } finally {
            runCatching { retriever.release() }
        }

        return Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            streamUrl = null,
            artworkUrl = null,
            source = AudioSource.UPLOAD,
            localUri = uri.toString(),
            localArtPath = localArtPath,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            isDownloaded = false,
        )
    }

    private fun queryOpenableColumns(uri: Uri): Pair<String?, Long?> {
        var name: String? = null
        var size: Long? = null
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }
}
