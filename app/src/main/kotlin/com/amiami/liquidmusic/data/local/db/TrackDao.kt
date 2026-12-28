package com.amiami.liquidmusic.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY added_at DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY added_at DESC")
    suspend fun getAllTracks(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<String>): List<TrackEntity>

    @Query(
        """
        SELECT * FROM tracks
        WHERE LOWER(title) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(artist) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(album) LIKE '%' || LOWER(:query) || '%'
        ORDER BY title COLLATE NOCASE ASC
        """,
    )
    suspend fun searchTracks(query: String): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrack(trackId: String)

    @Query("UPDATE tracks SET is_downloaded = 0, local_uri = CASE WHEN source = 'upload' THEN local_uri ELSE NULL END WHERE id = :trackId")
    suspend fun clearDownloadFlag(trackId: String)

    // Favorites
    @Query("SELECT track_id FROM favorites ORDER BY added_at DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT track_id FROM favorites ORDER BY added_at DESC")
    suspend fun getFavoriteIds(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE track_id = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(favorite: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorites(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE track_id = :trackId")
    suspend fun deleteFavorite(trackId: String)

    @Query("DELETE FROM favorites")
    suspend fun clearFavorites()

    // Offline downloads
    @Query("SELECT * FROM offline_downloads ORDER BY downloaded_at DESC")
    fun observeOfflineDownloads(): Flow<List<OfflineDownloadEntity>>

    @Query("SELECT * FROM offline_downloads WHERE track_id = :trackId LIMIT 1")
    suspend fun getOfflineDownload(trackId: String): OfflineDownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineDownload(download: OfflineDownloadEntity)

    @Query("DELETE FROM offline_downloads WHERE track_id = :trackId")
    suspend fun deleteOfflineDownload(trackId: String)
}
