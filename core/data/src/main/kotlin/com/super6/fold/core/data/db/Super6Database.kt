package com.super6.fold.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SnapshotBatchEntity::class,
        PackageSnapshotEntity::class,
        SettingSnapshotEntity::class,
        BatterySampleEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class Super6Database : RoomDatabase() {
    abstract fun snapshotDao(): SnapshotDao
    abstract fun batterySampleDao(): BatterySampleDao

    companion object {
        /**
         * Preserves existing v0.1 Rollback Ledger snapshots when upgrading to v0.2!
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `battery_samples` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampEpochMs` INTEGER NOT NULL,
                        `levelPercent` INTEGER NOT NULL,
                        `temperatureC` REAL NOT NULL,
                        `wattageW` REAL,
                        `isCharging` INTEGER NOT NULL,
                        `asocPercent` INTEGER,
                        `cycleCount` REAL,
                        `posture` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }
    }
}
