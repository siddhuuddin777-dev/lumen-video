package com.lumen.video.data.di

import android.content.Context
import androidx.room.Room
import com.lumen.video.data.db.PlayerDao
import com.lumen.video.data.db.PlayerDatabase
import com.lumen.video.data.db.StreamDao
import com.lumen.video.data.db.StreamDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun providePlayerDatabase(@ApplicationContext context: Context): PlayerDatabase =
        Room.databaseBuilder(context, PlayerDatabase::class.java, "lumen_player.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun providePlayerDao(db: PlayerDatabase): PlayerDao = db.playerDao()

    @Provides
    @Singleton
    fun provideStreamDatabase(@ApplicationContext context: Context): StreamDatabase =
        Room.databaseBuilder(context, StreamDatabase::class.java, "lumen_stream.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideStreamDao(db: StreamDatabase): StreamDao = db.streamDao()
}
