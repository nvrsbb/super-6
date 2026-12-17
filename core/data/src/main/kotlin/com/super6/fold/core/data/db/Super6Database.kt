package com.super6.fold.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SnapshotBatchEntity::class,
        PackageSnapshotEntity::class,
        SettingSnapshotEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class Super6Database : RoomDatabase() {
    abstract fun snapshotDao(): SnapshotDao
}
