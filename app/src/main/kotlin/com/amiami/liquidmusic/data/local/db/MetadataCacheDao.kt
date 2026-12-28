package com.amiami.liquidmusic.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MetadataCacheDao {
    // Per-track lyric timing offsets
    @Query("SELECT * FROM lyric_offsets")
    fun observeAllLyricOffsets(): Flow<List<LyricOffsetEntity>>

    @Query("SELECT * FROM lyric_offsets")
    suspend fun getAllLyricOffsets(): List<LyricOffsetEntity>

    @Query("SELECT offset_sec FROM lyric_offsets WHERE track_id = :trackId LIMIT 1")
    suspend fun getLyricOffset(trackId: String): Double?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyricOffset(entry: LyricOffsetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyricOffsets(entries: List<LyricOffsetEntity>)

    @Query("DELETE FROM lyric_offsets WHERE track_id = :trackId")
    suspend fun deleteLyricOffset(trackId: String)

    @Query("DELETE FROM lyric_offsets")
    suspend fun clearLyricOffsets()

    // YouTube home shelf cache (30-min TTL)
    @Query("SELECT * FROM youtube_shelf_cache WHERE query_key = :queryKey LIMIT 1")
    suspend fun getYouTubeShelfCache(queryKey: String): YouTubeShelfCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertYouTubeShelfCache(entry: YouTubeShelfCacheEntity)

    @Query("DELETE FROM youtube_shelf_cache WHERE fetched_at < :cutoffMs")
    suspend fun pruneExpiredYouTubeShelfCache(cutoffMs: Long)

    @Query("DELETE FROM youtube_shelf_cache")
    suspend fun clearYouTubeShelfCache()
}
