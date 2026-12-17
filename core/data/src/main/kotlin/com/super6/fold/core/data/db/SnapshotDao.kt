package com.super6.fold.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SnapshotDao {

    @Insert
    suspend fun insertBatch(batch: SnapshotBatchEntity): Long

    @Insert
    suspend fun insertPackageSnapshot(snapshot: PackageSnapshotEntity): Long

    @Insert
    suspend fun insertSettingSnapshot(snapshot: SettingSnapshotEntity): Long

    @Query("SELECT * FROM snapshot_batches ORDER BY createdAtEpochMs DESC, id DESC")
    fun observeBatches(): Flow<List<SnapshotBatchEntity>>

    @Query("SELECT * FROM snapshot_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatch(batchId: Long): SnapshotBatchEntity?

    @Query("SELECT * FROM package_snapshots WHERE batchId = :batchId ORDER BY id DESC")
    suspend fun getPackageSnapshots(batchId: Long): List<PackageSnapshotEntity>

    @Query("SELECT * FROM setting_snapshots WHERE batchId = :batchId ORDER BY id DESC")
    suspend fun getSettingSnapshots(batchId: Long): List<SettingSnapshotEntity>

    @Query("UPDATE snapshot_batches SET rolledBack = 1 WHERE id = :batchId")
    suspend fun markBatchRolledBack(batchId: Long)
}
