package com.amiami.liquidmusic.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY created_at ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY created_at ASC")
    suspend fun getPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylistById(id: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Query("UPDATE playlists SET name = :name, updated_at = :updatedAt WHERE id = :id")
    suspend fun renamePlaylist(id: String, name: String, updatedAt: Long)

    @Query("UPDATE playlists SET parent_folder_id = :parentFolderId, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateParentFolder(id: String, parentFolderId: String?, updatedAt: Long)

    @Query("UPDATE playlists SET parent_folder_id = NULL, updated_at = :updatedAt WHERE parent_folder_id = :folderId")
    suspend fun detachChildrenFromFolder(folderId: String, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("DELETE FROM playlists")
    suspend fun clearPlaylists()

    // Playlist items
    @Query("SELECT * FROM playlist_items ORDER BY playlist_id ASC, position ASC")
    fun observeAllPlaylistItems(): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistItems(playlistId: String): List<PlaylistItemEntity>

    @Query("SELECT * FROM playlist_items ORDER BY playlist_id ASC, position ASC")
    suspend fun getAllPlaylistItems(): List<PlaylistItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlist_id = :playlistId")
    suspend fun getMaxPosition(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistItem(item: PlaylistItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId AND track_id = :trackId")
    suspend fun deletePlaylistItem(playlistId: String, trackId: String)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId")
    suspend fun deleteAllItemsForPlaylist(playlistId: String)

    @Query("DELETE FROM playlist_items WHERE track_id = :trackId")
    suspend fun deleteTrackFromAllPlaylists(trackId: String)

    @Query("DELETE FROM playlist_items")
    suspend fun clearPlaylistItems()

    // Sidebar pins
    @Query("SELECT * FROM pins ORDER BY position ASC")
    fun observePins(): Flow<List<PinEntity>>

    @Query("SELECT * FROM pins ORDER BY position ASC")
    suspend fun getPins(): List<PinEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM pins")
    suspend fun getMaxPinPosition(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM pins WHERE route = :route)")
    suspend fun isPinned(route: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPin(pin: PinEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPins(pins: List<PinEntity>)

    @Query("DELETE FROM pins WHERE route = :route")
    suspend fun deletePin(route: String)

    @Query("DELETE FROM pins WHERE route LIKE '%:' || :playlistId")
    suspend fun deletePinsForPlaylistId(playlistId: String)

    @Query("DELETE FROM pins")
    suspend fun clearPins()
}
