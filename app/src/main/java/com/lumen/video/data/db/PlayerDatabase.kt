package com.lumen.video.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        LocalPlaybackStateEntity::class,
        LocalMediaCacheEntity::class,
        DownloadEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PlayerDatabase : RoomDatabase() {
    abstract fun playerDao(): PlayerDao
}
