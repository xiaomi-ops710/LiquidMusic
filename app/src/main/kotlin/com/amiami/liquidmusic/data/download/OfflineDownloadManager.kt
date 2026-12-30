package com.amiami.liquidmusic.data.download

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.awaitResponse
import com.amiami.liquidmusic.data.repository.LibraryRepository
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class DownloadProgress(
    val trackId: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val fraction: Float = 0f,
    val status: DownloadStatus = DownloadStatus.PENDING,
)

/**
 * Streaming offline downloader storing audio files under `offlineDir` and artwork under `artworkDir`,
 * synchronized transactionally with Room `offline_downloads` via [LibraryRepository].
 *
 * Parity with `saveOffline()` / `Remove Download` in `legacy-web/app.js`.
 */
class OfflineDownloadManager(
    private val httpClient: OkHttpClient,
    private val libraryRepository: LibraryRepository,
    private val offlineDir: File,
    private val artworkDir: File,
    private val logger: DiagnosticsLogger? = null,
) {
    private val _activeDownloads = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, DownloadProgress>> = _activeDownloads.asStateFlow()

    suspend fun downloadTrack(
        track: Track,
        cacheArtwork: Boolean = true,
    ): Result<File> = withContext(Dispatchers.IO) {
        val url = track.streamUrl?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
        if (track.source == AudioSource.YOUTUBE || track.isLocal || url == null) {
            return@withContext Result.failure(
                UnsupportedOperationException("Track '${track.id}' does not support direct offline download"),
            )
        }

        if (!offlineDir.exists()) offlineDir.mkdirs()
        if (!artworkDir.exists()) artworkDir.mkdirs()

        updateProgress(track.id, DownloadProgress(trackId = track.id, status = DownloadStatus.DOWNLOADING))

        val safeName = sanitizeFileName(track.id)
        val tempFile = File(offlineDir, "$safeName.part")

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
                .build()

            val (finalFile, mimeType, sizeBytes) = httpClient.newCall(request).awaitResponse().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} while downloading ${track.id}")
                }
                val body = response.body
                val contentType = body.contentType()?.toString()?.substringBefore(';')?.trim()
                val totalBytes = body.contentLength()
                val extension = extensionForMime(contentType, url)
                val targetFile = File(offlineDir, "$safeName.$extension")

                var downloaded = 0L
                tempFile.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            val fraction = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            updateProgress(
                                track.id,
                                DownloadProgress(
                                    trackId = track.id,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes,
                                    fraction = fraction,
                                    status = DownloadStatus.DOWNLOADING,
                                ),
                            )
                        }
                    }
                }

                if (downloaded <= 0L) {
                    throw IOException("Downloaded file was empty for ${track.id}")
                }

                Files.move(
                    tempFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
                Triple(targetFile, contentType, downloaded)
            }

            // Best-effort artwork caching (respects user's offline artwork preference).
            val localArtPath = if (cacheArtwork) fetchArtworkBestEffort(track.artworkUrl, safeName) else null

            libraryRepository.saveOfflineDownload(
                track = track,
                localAudioPath = finalFile.absolutePath,
                localArtPath = localArtPath,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                status = DownloadStatus.COMPLETED,
                progress = 1f,
            )

            updateProgress(
                track.id,
                DownloadProgress(
                    trackId = track.id,
                    bytesDownloaded = sizeBytes,
                    totalBytes = sizeBytes,
                    fraction = 1f,
                    status = DownloadStatus.COMPLETED,
                ),
            )
            logger?.info("Offline download completed: ${track.id} ($sizeBytes bytes)")
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            tempFile.delete()
            removeProgress(track.id)
            throw ce
        } catch (t: Throwable) {
            tempFile.delete()
            updateProgress(track.id, DownloadProgress(trackId = track.id, status = DownloadStatus.FAILED))
            logger?.warn("Offline download failed for ${track.id}", t)
            Result.failure(t)
        }
    }

    /**
     * Deletes offline audio/artwork files while preserving track metadata inside the library.
     */
    suspend fun removeDownload(trackId: String) = withContext(Dispatchers.IO) {
        val existing = libraryRepository.getTrackById(trackId)
        if (existing != null) {
            existing.localUri?.takeIf { existing.source != AudioSource.UPLOAD }?.let { path ->
                runCatching { File(path).delete() }
            }
            existing.localArtPath?.let { path ->
                runCatching { File(path).delete() }
            }
        }
        libraryRepository.removeOfflineDownload(trackId)
        removeProgress(trackId)
        logger?.info("Offline download removed: $trackId")
    }

    suspend fun resolveOfflineAudioFile(trackId: String): File? = withContext(Dispatchers.IO) {
        val track = libraryRepository.getTrackById(trackId) ?: return@withContext null
        if (!track.isDownloaded) return@withContext null
        val path = track.localUri?.takeIf { it.isNotBlank() } ?: return@withContext null
        File(path).takeIf { it.exists() && it.isFile }
    }

    private suspend fun fetchArtworkBestEffort(artworkUrl: String?, safeName: String): String? {
        if (artworkUrl.isNullOrBlank() || !artworkUrl.startsWith("http", ignoreCase = true)) {
            return null
        }
        return runCatching {
            val req = Request.Builder()
                .url(artworkUrl)
                .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
                .build()
            httpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body.bytes()
                if (bytes.isEmpty()) return@use null
                val artFile = File(artworkDir, "$safeName.jpg")
                artFile.writeBytes(bytes)
                artFile.absolutePath
            }
        }.getOrNull()
    }

    private fun updateProgress(trackId: String, progress: DownloadProgress) {
        _activeDownloads.update { it + (trackId to progress) }
    }

    private fun removeProgress(trackId: String) {
        _activeDownloads.update { it - trackId }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120)

    private fun extensionForMime(mimeType: String?, url: String): String = when {
        mimeType == null -> url.substringBefore('?').substringAfterLast('.', "mp3").lowercase().take(5)
        "mp4" in mimeType || "m4a" in mimeType || "aac" in mimeType -> "m4a"
        "flac" in mimeType -> "flac"
        "ogg" in mimeType || "opus" in mimeType -> "ogg"
        "wav" in mimeType -> "wav"
        else -> "mp3"
    }

    companion object {
        private const val BUFFER_SIZE = 16 * 1024
    }
}
