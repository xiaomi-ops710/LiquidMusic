package com.amiami.liquidmusic.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryAndStatsDao {
    // Play history (capped at 60 matching legacy-web/app.js)
    @Query("SELECT * FROM play_history ORDER BY played_at DESC")
    fun observePlayHistory(): Flow<List<PlayHistoryEntity>>

    @Query("SELECT * FROM play_history ORDER BY played_at DESC")
    suspend fun getPlayHistory(): List<PlayHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayHistory(entry: PlayHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayHistoryList(entries: List<PlayHistoryEntity>)

    @Query("DELETE FROM play_history WHERE track_id = :trackId")
    suspend fun deletePlayHistoryItem(trackId: String)

    @Query(
        """
        DELETE FROM play_history
        WHERE track_id NOT IN (
            SELECT track_id FROM play_history ORDER BY played_at DESC LIMIT :maxEntries
        )
        """,
    )
    suspend fun trimPlayHistory(maxEntries: Int = 60)

    @Query("DELETE FROM play_history")
    suspend fun clearPlayHistory()

    // Play counts
    @Query("SELECT * FROM play_counts ORDER BY play_count DESC, last_played_at DESC")
    fun observePlayCounts(): Flow<List<PlayCountEntity>>

    @Query("SELECT * FROM play_counts ORDER BY play_count DESC, last_played_at DESC")
    suspend fun getPlayCounts(): List<PlayCountEntity>

    @Query("SELECT * FROM play_counts WHERE track_id = :trackId LIMIT 1")
    suspend fun getPlayCount(trackId: String): PlayCountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayCount(entry: PlayCountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayCounts(entries: List<PlayCountEntity>)

    @Query("DELETE FROM play_counts")
    suspend fun clearPlayCounts()

    // Search history (capped at 8 matching legacy-web/app.js)
    @Query("SELECT * FROM search_history ORDER BY searched_at DESC")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY searched_at DESC")
    suspend fun getSearchHistory(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchHistory(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchHistory(query: String)

    @Query(
        """
        DELETE FROM search_history
        WHERE query NOT IN (
            SELECT query FROM search_history ORDER BY searched_at DESC LIMIT :maxEntries
        )
        """,
    )
    suspend fun trimSearchHistory(maxEntries: Int = 8)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // Disliked tracks ("Suggest Less Like This")
    @Query("SELECT track_id FROM disliked_tracks ORDER BY created_at DESC")
    fun observeDislikedTrackIds(): Flow<List<String>>

    @Query("SELECT track_id FROM disliked_tracks ORDER BY created_at DESC")
    suspend fun getDislikedTrackIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDislikedTrack(entry: DislikedTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDislikedTracks(entries: List<DislikedTrackEntity>)

    @Query("DELETE FROM disliked_tracks WHERE track_id = :trackId")
    suspend fun deleteDislikedTrack(trackId: String)

    @Query("DELETE FROM disliked_tracks")
    suspend fun clearDislikedTracks()
}
