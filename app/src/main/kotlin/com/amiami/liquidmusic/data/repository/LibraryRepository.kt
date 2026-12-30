package com.amiami.liquidmusic.data.repository

import com.amiami.liquidmusic.data.local.db.DislikedTrackEntity
import com.amiami.liquidmusic.data.local.db.FavoriteEntity
import com.amiami.liquidmusic.data.local.db.LiquidMusicDatabase
import com.amiami.liquidmusic.data.local.db.LyricOffsetEntity
import com.amiami.liquidmusic.data.local.db.OfflineDownloadEntity
import com.amiami.liquidmusic.data.local.db.PinEntity
import com.amiami.liquidmusic.data.local.db.PlayCountEntity
import com.amiami.liquidmusic.data.local.db.PlaylistEntity
import com.amiami.liquidmusic.data.local.db.PlaylistItemEntity
import com.amiami.liquidmusic.data.local.db.SearchHistoryEntity
import com.amiami.liquidmusic.data.local.db.toDomain
import com.amiami.liquidmusic.data.local.db.toDomainTrack
import com.amiami.liquidmusic.data.local.db.toEntity
import com.amiami.liquidmusic.data.local.db.toHistoryEntity
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.PinItem
import com.amiami.liquidmusic.domain.model.Playlist
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Transactional library, playlist, favorites, history, stats, pins, and offline metadata repository.
 * Enforces all data integrity invariants from `legacy-web/app.js`.
 */
class LibraryRepository(
    private val db: LiquidMusicDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val trackDao = db.trackDao()
    private val playlistDao = db.playlistDao()
    private val historyDao = db.historyAndStatsDao()
    private val cacheDao = db.metadataCacheDao()

    fun observeLibraryTracks(): Flow<List<Track>> =
        trackDao.observeAllTracks().map { list -> list.map { it.toDomain() } }

    suspend fun getLibraryTracks(): List<Track> =
        trackDao.getAllTracks().map { it.toDomain() }

    suspend fun getTrackById(trackId: String): Track? =
        trackDao.getTrackById(trackId)?.toDomain()

    suspend fun searchLibrary(query: String): List<Track> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) {
            getLibraryTracks()
        } else {
            trackDao.searchTracks(trimmed).map { it.toDomain() }
        }
    }

    suspend fun addToLibrary(track: Track) {
        val existing = trackDao.getTrackById(track.id)
        if (existing != null) return
        val toInsert = if (track.addedAt > 0L) track else track.copy(addedAt = clock())
        trackDao.upsertTrack(toInsert.toEntity())
    }

    suspend fun addTracksToLibrary(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        db.inWriteTransaction {
            val now = clock()
            tracks.distinctBy { it.id }.forEach { track ->
                if (trackDao.getTrackById(track.id) == null) {
                    val toInsert = if (track.addedAt > 0L) track else track.copy(addedAt = now)
                    trackDao.upsertTrack(toInsert.toEntity())
                }
            }
        }
    }

    suspend fun upsertLibraryTrack(track: Track) {
        val toInsert = if (track.addedAt > 0L) track else track.copy(addedAt = clock())
        trackDao.upsertTrack(toInsert.toEntity())
    }

    /**
     * Removes a track from the library and cleans up favorites, playlists, history, and offline records
     * atomically (parity with `removeFromLib` in `legacy-web/app.js`).
     */
    suspend fun removeFromLibrary(trackId: String) {
        db.inWriteTransaction {
            trackDao.deleteTrack(trackId)
            trackDao.deleteFavorite(trackId)
            playlistDao.deleteTrackFromAllPlaylists(trackId)
            historyDao.deletePlayHistoryItem(trackId)
            trackDao.deleteOfflineDownload(trackId)
        }
    }

    // Favorites
    fun observeFavoriteIds(): Flow<Set<String>> =
        trackDao.observeFavoriteIds().map { it.toSet() }

    fun observeFavoriteTracks(): Flow<List<Track>> =
        combine(trackDao.observeFavoriteIds(), trackDao.observeAllTracks()) { favIds, tracks ->
            val byId = tracks.associateBy { it.id }
            favIds.mapNotNull { byId[it]?.toDomain() }
        }

    /**
     * Toggles favorite state. Favoriting a track automatically adds it to the library first
     * (parity with `toggleFav` in `legacy-web/app.js`).
     * @return `true` if the track is now favorited, `false` otherwise.
     */
    suspend fun toggleFavorite(track: Track): Boolean = db.inWriteTransaction {
        if (trackDao.isFavorite(track.id)) {
            trackDao.deleteFavorite(track.id)
            false
        } else {
            if (trackDao.getTrackById(track.id) == null) {
                val withTime = if (track.addedAt > 0L) track else track.copy(addedAt = clock())
                trackDao.upsertTrack(withTime.toEntity())
            }
            trackDao.insertFavorite(FavoriteEntity(trackId = track.id, addedAt = clock()))
            true
        }
    }

    // Playlists & Folders
    fun observePlaylists(): Flow<List<Playlist>> =
        combine(playlistDao.observePlaylists(), playlistDao.observeAllPlaylistItems()) { pls, items ->
            val itemsByPlaylist = items.groupBy { it.playlistId }
            pls.map { pl ->
                Playlist(
                    id = pl.id,
                    name = pl.name,
                    isFolder = pl.isFolder,
                    parentFolderId = pl.parentFolderId,
                    trackIds = itemsByPlaylist[pl.id].orEmpty().map { it.trackId },
                    createdAt = pl.createdAt,
                    updatedAt = pl.updatedAt,
                )
            }
        }

    suspend fun getPlaylists(): List<Playlist> {
        val pls = playlistDao.getPlaylists()
        val itemsByPlaylist = playlistDao.getAllPlaylistItems().groupBy { it.playlistId }
        return pls.map { pl ->
            Playlist(
                id = pl.id,
                name = pl.name,
                isFolder = pl.isFolder,
                parentFolderId = pl.parentFolderId,
                trackIds = itemsByPlaylist[pl.id].orEmpty().map { it.trackId },
                createdAt = pl.createdAt,
                updatedAt = pl.updatedAt,
            )
        }
    }

    suspend fun createPlaylist(
        name: String,
        parentFolderId: String? = null,
        initialTracks: List<Track> = emptyList(),
        id: String = generateId("pl"),
    ): Playlist = db.inWriteTransaction {
        val now = clock()
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name.trim().take(200),
                isFolder = false,
                parentFolderId = parentFolderId,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val addedIds = mutableListOf<String>()
        initialTracks.forEachIndexed { index, track ->
            if (trackDao.getTrackById(track.id) == null) {
                val withTime = if (track.addedAt > 0L) track else track.copy(addedAt = now)
                trackDao.upsertTrack(withTime.toEntity())
            }
            if (addedIds.add(track.id)) {
                playlistDao.insertPlaylistItem(
                    PlaylistItemEntity(
                        playlistId = id,
                        trackId = track.id,
                        position = index,
                        addedAt = now,
                    ),
                )
            }
        }
        Playlist(
            id = id,
            name = name.trim().take(200),
            isFolder = false,
            parentFolderId = parentFolderId,
            trackIds = addedIds,
            createdAt = now,
            updatedAt = now,
        )
    }

    suspend fun createFolder(
        name: String,
        id: String = generateId("fo"),
    ): Playlist {
        val now = clock()
        val trimmed = name.trim().take(200)
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = trimmed,
                isFolder = true,
                parentFolderId = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return Playlist(
            id = id,
            name = trimmed,
            isFolder = true,
            parentFolderId = null,
            trackIds = emptyList(),
            createdAt = now,
            updatedAt = now,
        )
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track) {
        db.inWriteTransaction {
            val now = clock()
            if (trackDao.getTrackById(track.id) == null) {
                val withTime = if (track.addedAt > 0L) track else track.copy(addedAt = now)
                trackDao.upsertTrack(withTime.toEntity())
            }
            val nextPos = playlistDao.getMaxPosition(playlistId) + 1
            playlistDao.insertPlaylistItem(
                PlaylistItemEntity(
                    playlistId = playlistId,
                    trackId = track.id,
                    position = nextPos,
                    addedAt = now,
                ),
            )
        }
    }

    suspend fun addTracksToPlaylist(playlistId: String, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        db.inWriteTransaction {
            val now = clock()
            var nextPos = playlistDao.getMaxPosition(playlistId) + 1
            val existingIds = playlistDao.getPlaylistItems(playlistId).mapTo(mutableSetOf()) { it.trackId }
            tracks.distinctBy { it.id }.forEach { track ->
                if (trackDao.getTrackById(track.id) == null) {
                    val withTime = if (track.addedAt > 0L) track else track.copy(addedAt = now)
                    trackDao.upsertTrack(withTime.toEntity())
                }
                if (existingIds.add(track.id)) {
                    playlistDao.insertPlaylistItem(
                        PlaylistItemEntity(
                            playlistId = playlistId,
                            trackId = track.id,
                            position = nextPos++,
                            addedAt = now,
                        ),
                    )
                }
            }
            playlistDao.renamePlaylist(
                id = playlistId,
                name = playlistDao.getPlaylistById(playlistId)?.name ?: return@inWriteTransaction,
                updatedAt = now,
            )
        }
    }

    suspend fun reorderPlaylistTracks(playlistId: String, orderedTrackIds: List<String>) {
        db.inWriteTransaction {
            val now = clock()
            val existingItems = playlistDao.getPlaylistItems(playlistId)
            val addedAtByTrack = existingItems.associate { it.trackId to it.addedAt }
            val validIds = existingItems.mapTo(mutableSetOf()) { it.trackId }
            val reordered = orderedTrackIds
                .distinct()
                .filter { it in validIds }
                .ifEmpty { return@inWriteTransaction }

            playlistDao.deleteAllItemsForPlaylist(playlistId)
            playlistDao.insertPlaylistItems(
                reordered.mapIndexed { index, trackId ->
                    PlaylistItemEntity(
                        playlistId = playlistId,
                        trackId = trackId,
                        position = index,
                        addedAt = addedAtByTrack[trackId] ?: now,
                    )
                },
            )
            playlistDao.getPlaylistById(playlistId)?.let { pl ->
                playlistDao.renamePlaylist(id = playlistId, name = pl.name, updatedAt = now)
            }
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        playlistDao.deletePlaylistItem(playlistId, trackId)
    }

    suspend fun renamePlaylistOrFolder(id: String, newName: String) {
        playlistDao.renamePlaylist(id = id, name = newName.trim().take(200), updatedAt = clock())
    }

    suspend fun movePlaylistToFolder(playlistId: String, folderId: String?) {
        playlistDao.updateParentFolder(id = playlistId, parentFolderId = folderId, updatedAt = clock())
    }

    /**
     * Deletes a playlist or folder, detaching child playlists if it is a folder and removing any
     * sidebar pins targeting it (parity with `plMenu` delete in `legacy-web/app.js`).
     */
    suspend fun deletePlaylistOrFolder(id: String) {
        db.inWriteTransaction {
            val now = clock()
            playlistDao.detachChildrenFromFolder(folderId = id, updatedAt = now)
            playlistDao.deletePinsForPlaylistId(id)
            playlistDao.deletePlaylist(id)
        }
    }

    // Pins
    fun observePins(): Flow<List<PinItem>> =
        playlistDao.observePins().map { list -> list.map { it.toDomain() } }

    suspend fun togglePin(route: String, name: String): Boolean = db.inWriteTransaction {
        if (playlistDao.isPinned(route)) {
            playlistDao.deletePin(route)
            false
        } else {
            val pos = playlistDao.getMaxPinPosition() + 1
            playlistDao.upsertPin(PinEntity(route = route, name = name.take(200), position = pos))
            true
        }
    }

    suspend fun removePin(route: String) {
        playlistDao.deletePin(route)
    }

    // Play history & Play counts
    fun observeRecentTracks(): Flow<List<Track>> =
        combine(historyDao.observePlayHistory(), trackDao.observeAllTracks()) { history, library ->
            val byId = library.associateBy { it.id }
            history.mapNotNull { entry -> entry.toDomainTrack { byId[it]?.toDomain() } }
        }

    fun observePlayCounts(): Flow<Map<String, Int>> =
        historyDao.observePlayCounts().map { list -> list.associate { it.trackId to it.playCount } }

    fun observeTopTracks(limit: Int = 50): Flow<List<Track>> =
        combine(
            historyDao.observePlayCounts(),
            historyDao.observePlayHistory(),
            trackDao.observeAllTracks(),
        ) { counts, history, library ->
            val libMap = library.associateBy { it.id }
            val histMap = history.associateBy { it.trackId }
            counts.mapNotNull { count ->
                val fromHist = histMap[count.trackId]?.toDomainTrack { libMap[it]?.toDomain() }
                fromHist ?: libMap[count.trackId]?.toDomain()
            }.take(limit)
        }

    suspend fun getTopTracks(limit: Int = 50): List<Track> {
        val counts = historyDao.getPlayCounts()
        val libMap = trackDao.getAllTracks().associateBy { it.id }
        val histMap = historyDao.getPlayHistory().associateBy { it.trackId }
        return counts.mapNotNull { count ->
            val fromHist = histMap[count.trackId]?.toDomainTrack { libMap[it]?.toDomain() }
            fromHist ?: libMap[count.trackId]?.toDomain()
        }.take(limit)
    }

    suspend fun recordPlay(track: Track, maxHistory: Int = MAX_HISTORY_ENTRIES) {
        val safeLimit = maxHistory.coerceIn(10, 500)
        db.inWriteTransaction {
            val now = clock()
            historyDao.upsertPlayHistory(track.toHistoryEntity(playedAt = now))
            historyDao.trimPlayHistory(safeLimit)
            val currentCount = historyDao.getPlayCount(track.id)?.playCount ?: 0
            historyDao.upsertPlayCount(
                PlayCountEntity(
                    trackId = track.id,
                    playCount = currentCount + 1,
                    lastPlayedAt = now,
                ),
            )
        }
    }

    suspend fun trimPlayHistory(maxHistory: Int) {
        historyDao.trimPlayHistory(maxHistory.coerceIn(10, 500))
    }

    suspend fun clearPlayHistory() {
        historyDao.clearPlayHistory()
    }

    suspend fun resetPlayCounts() {
        historyDao.clearPlayCounts()
    }

    // Search history (max 8 entries)
    fun observeSearchHistory(): Flow<List<String>> =
        historyDao.observeSearchHistory().map { list -> list.map { it.query } }

    suspend fun recordSearchQuery(query: String, maxEntries: Int = MAX_SEARCH_HISTORY_ENTRIES) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        val safeLimit = maxEntries.coerceIn(4, 50)
        db.inWriteTransaction {
            historyDao.upsertSearchHistory(SearchHistoryEntity(query = trimmed, searchedAt = clock()))
            historyDao.trimSearchHistory(safeLimit)
        }
    }

    suspend fun trimSearchHistory(maxEntries: Int) {
        historyDao.trimSearchHistory(maxEntries.coerceIn(4, 50))
    }

    suspend fun removeSearchQuery(query: String) {
        historyDao.deleteSearchHistory(query)
    }

    suspend fun clearSearchHistory() {
        historyDao.clearSearchHistory()
    }

    // Disliked tracks
    fun observeDislikedTrackIds(): Flow<Set<String>> =
        historyDao.observeDislikedTrackIds().map { it.toSet() }

    suspend fun markDisliked(trackId: String) {
        historyDao.insertDislikedTrack(DislikedTrackEntity(trackId = trackId, createdAt = clock()))
    }

    suspend fun unmarkDisliked(trackId: String) {
        historyDao.deleteDislikedTrack(trackId)
    }

    // Per-track lyric timing offsets (0.1s precision, deleted when reset to 0.0)
    fun observeLyricOffsets(): Flow<Map<String, Double>> =
        cacheDao.observeAllLyricOffsets().map { list -> list.associate { it.trackId to it.offsetSec } }

    suspend fun getLyricOffset(trackId: String): Double =
        cacheDao.getLyricOffset(trackId) ?: 0.0

    suspend fun adjustLyricOffset(trackId: String, deltaSec: Double): Double = db.inWriteTransaction {
        val current = cacheDao.getLyricOffset(trackId) ?: 0.0
        val next = ((current + deltaSec) * 10.0).roundToInt() / 10.0
        if (next == 0.0) {
            cacheDao.deleteLyricOffset(trackId)
        } else {
            cacheDao.upsertLyricOffset(LyricOffsetEntity(trackId = trackId, offsetSec = next))
        }
        next
    }

    suspend fun resetLyricOffset(trackId: String) {
        cacheDao.deleteLyricOffset(trackId)
    }

    // Offline downloads
    fun observeOfflineDownloads(): Flow<List<OfflineDownloadEntity>> =
        trackDao.observeOfflineDownloads()

    suspend fun saveOfflineDownload(
        track: Track,
        localAudioPath: String,
        localArtPath: String?,
        mimeType: String?,
        sizeBytes: Long,
        status: DownloadStatus = DownloadStatus.COMPLETED,
        progress: Float = 1f,
    ) {
        db.inWriteTransaction {
            val now = clock()
            val updated = track.copy(
                addedAt = if (track.addedAt > 0L) track.addedAt else now,
                localUri = localAudioPath,
                localArtPath = localArtPath ?: track.localArtPath,
                mimeType = mimeType ?: track.mimeType,
                fileSizeBytes = sizeBytes,
                isDownloaded = status == DownloadStatus.COMPLETED,
            )
            trackDao.upsertTrack(updated.toEntity())
            trackDao.upsertOfflineDownload(
                OfflineDownloadEntity(
                    trackId = track.id,
                    localAudioPath = localAudioPath,
                    localArtPath = localArtPath,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    status = status.wireValue,
                    progress = progress,
                    downloadedAt = now,
                ),
            )
        }
    }

    suspend fun removeOfflineDownload(trackId: String) {
        db.inWriteTransaction {
            trackDao.deleteOfflineDownload(trackId)
            trackDao.clearDownloadFlag(trackId)
        }
    }

    companion object {
        const val MAX_HISTORY_ENTRIES = 60
        const val MAX_SEARCH_HISTORY_ENTRIES = 8

        private fun generateId(prefix: String): String =
            prefix + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}
