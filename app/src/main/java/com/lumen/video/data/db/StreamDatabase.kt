package com.lumen.video.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        StreamProgressEntity::class,
        StreamSourceEntity::class,
        WatchedEpisodeEntity::class,
        CachedStreamMediaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StreamDatabase : RoomDatabase() {
    abstract fun streamDao(): StreamDao
}
