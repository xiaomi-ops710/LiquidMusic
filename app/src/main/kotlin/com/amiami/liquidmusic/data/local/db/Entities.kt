package com.amiami.liquidmusic.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.DownloadStatus
import com.amiami.liquidmusic.domain.model.PinItem
import com.amiami.liquidmusic.domain.model.Track

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "stream_url") val streamUrl: String?,
    @ColumnInfo(name = "artwork_url") val artworkUrl: String?,
    val source: String,
    @ColumnInfo(name = "youtube_id") val youtubeId: String?,
    @ColumnInfo(name = "collection_id") val collectionId: String?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "local_uri") val localUri: String?,
    @ColumnInfo(name = "local_art_path") val localArtPath: String?,
    @ColumnInfo(name = "mime_type") val mimeType: String?,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long?,
    @ColumnInfo(name = "is_downloaded") val isDownloaded: Boolean,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "is_folder") val isFolder: Boolean,
    @ColumnInfo(name = "parent_folder_id") val parentFolderId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlist_id", "track_id"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlist_id", "position"]),
        Index(value = ["track_id"]),
    ],
)
data class PlaylistItemEntity(
    @ColumnInfo(name = "playlist_id") val playlistId: String,
    @ColumnInfo(name = "track_id") val trackId: String,
    val position: Int,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(
    tableName = "play_history",
    indices = [Index(value = ["played_at"])],
)
data class PlayHistoryEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "played_at") val playedAt: Long,
    @ColumnInfo(name = "is_local_ref") val isLocalRef: Boolean,
    val title: String,
    val artist: String,
    val album: String,
    @ColumnInfo(name = "artwork_url") val artworkUrl: String?,
    @ColumnInfo(name = "stream_url") val streamUrl: String?,
    val source: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "collection_id") val collectionId: String?,
    @ColumnInfo(name = "youtube_id") val youtubeId: String?,
)

@Entity(
    tableName = "play_counts",
    indices = [Index(value = ["play_count"])],
)
data class PlayCountEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "play_count") val playCount: Int,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long,
)

@Entity(tableName = "pins")
data class PinEntity(
    @PrimaryKey val route: String,
    val name: String,
    val position: Int,
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["searched_at"])],
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    @ColumnInfo(name = "searched_at") val searchedAt: Long,
)

@Entity(tableName = "lyric_offsets")
data class LyricOffsetEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "offset_sec") val offsetSec: Double,
)

@Entity(tableName = "disliked_tracks")
data class DislikedTrackEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "offline_downloads")
data class OfflineDownloadEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: String,
    @ColumnInfo(name = "local_audio_path") val localAudioPath: String,
    @ColumnInfo(name = "local_art_path") val localArtPath: String?,
    @ColumnInfo(name = "mime_type") val mimeType: String?,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    val status: String,
    val progress: Float,
    @ColumnInfo(name = "downloaded_at") val downloadedAt: Long,
)

@Entity(tableName = "youtube_shelf_cache")
data class YouTubeShelfCacheEntity(
    @PrimaryKey @ColumnInfo(name = "query_key") val queryKey: String,
    @ColumnInfo(name = "tracks_json") val tracksJson: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    streamUrl = streamUrl,
    artworkUrl = artworkUrl,
    source = AudioSource.fromWireValue(source),
    youtubeId = youtubeId,
    collectionId = collectionId,
    addedAt = addedAt,
    localUri = localUri,
    localArtPath = localArtPath,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    isDownloaded = isDownloaded,
)

fun Track.toEntity(): TrackEntity = TrackEntity(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    streamUrl = streamUrl,
    artworkUrl = artworkUrl,
    source = source.wireValue,
    youtubeId = youtubeId,
    collectionId = collectionId,
    addedAt = addedAt,
    localUri = localUri,
    localArtPath = localArtPath,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    isDownloaded = isDownloaded,
)

fun PlayHistoryEntity.toDomainTrack(libraryLookup: (String) -> Track?): Track? =
    if (isLocalRef) {
        libraryLookup(trackId)
    } else {
        libraryLookup(trackId) ?: Track(
            id = trackId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            streamUrl = streamUrl,
            artworkUrl = artworkUrl,
            source = AudioSource.fromWireValue(source),
            youtubeId = youtubeId,
            collectionId = collectionId,
        )
    }

fun Track.toHistoryEntity(playedAt: Long): PlayHistoryEntity = PlayHistoryEntity(
    trackId = id,
    playedAt = playedAt,
    isLocalRef = isLocal,
    title = if (isLocal) "" else title,
    artist = if (isLocal) "" else artist,
    album = if (isLocal) "" else album,
    artworkUrl = if (isLocal) null else artworkUrl,
    streamUrl = if (isLocal) null else streamUrl,
    source = source.wireValue,
    durationMs = if (isLocal) 0L else durationMs,
    collectionId = if (isLocal) null else collectionId,
    youtubeId = if (isLocal) null else youtubeId,
)

fun PinEntity.toDomain(): PinItem = PinItem(
    route = route,
    name = name,
    position = position,
)

fun OfflineDownloadEntity.statusEnum(): DownloadStatus = DownloadStatus.fromWireValue(status)
