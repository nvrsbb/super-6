package com.super6.fold.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "snapshot_batches")
data class SnapshotBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtEpochMs: Long,
    val label: String,
    val oneUiVersion: String,
    val rolledBack: Boolean = false,
)

@Entity(
    tableName = "package_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = SnapshotBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("batchId")],
)
data class PackageSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val packageName: String,
    val priorState: String, // ENABLED | DISABLED_USER
    val appliedAction: String, // DISABLE_USER | ENABLE | UNINSTALL_USER
    val status: String, // VERIFIED | FAILED
)

@Entity(
    tableName = "setting_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = SnapshotBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("batchId")],
)
data class SettingSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val namespace: String, // global | secure | system
    val settingKey: String,
    val priorValue: String?, // null means key did not exist prior to mutation
    val appliedValue: String?,
    val status: String, // VERIFIED | FAILED
)
