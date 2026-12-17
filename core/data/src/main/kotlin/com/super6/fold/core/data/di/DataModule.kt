package com.super6.fold.core.data.di

import android.content.Context
import androidx.room.Room
import com.super6.fold.core.data.db.Super6Database
import com.super6.fold.core.data.repository.RoomSnapshotStore
import com.super6.fold.core.data.repository.SnapshotStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): Super6Database =
        Room.databaseBuilder(context, Super6Database::class.java, "super6.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    @Singleton
    fun provideSnapshotStore(db: Super6Database): SnapshotStore =
        RoomSnapshotStore(db.snapshotDao())
}
