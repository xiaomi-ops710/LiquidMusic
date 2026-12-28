package com.amiami.liquidmusic.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        FavoriteEntity::class,
        PlayHistoryEntity::class,
        PlayCountEntity::class,
        PinEntity::class,
        SearchHistoryEntity::class,
        LyricOffsetEntity::class,
        DislikedTrackEntity::class,
        OfflineDownloadEntity::class,
        YouTubeShelfCacheEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class LiquidMusicDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyAndStatsDao(): HistoryAndStatsDao
    abstract fun metadataCacheDao(): MetadataCacheDao

    /**
     * Executes [block] inside an IMMEDIATE write transaction using Room's driver-agnostic
     * connection API (works identically on Android Framework SQLite and JVM BundledSQLiteDriver).
     */
    suspend fun <R> inWriteTransaction(block: suspend () -> R): R =
        useWriterConnection { transactor ->
            transactor.immediateTransaction {
                block()
            }
        }

    companion object {
        const val DATABASE_NAME = "liquidmusic.db"

        fun create(context: Context): LiquidMusicDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LiquidMusicDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
