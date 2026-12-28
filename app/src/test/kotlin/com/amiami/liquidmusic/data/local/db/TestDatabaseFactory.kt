package com.amiami.liquidmusic.data.local.db

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * Creates a real in-memory Room database backed by AndroidX's cross-platform [BundledSQLiteDriver]
 * so Room DAO, foreign keys, transactions, and Flow invalidation run fast on pure JVM without Robolectric.
 */
object TestDatabaseFactory {
    fun createInMemory(): LiquidMusicDatabase {
        val stubContext = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        return Room.inMemoryDatabaseBuilder(stubContext, LiquidMusicDatabase::class.java)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .allowMainThreadQueries()
            .build()
    }
}
