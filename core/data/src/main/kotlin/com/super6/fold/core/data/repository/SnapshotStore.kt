package com.super6.fold.core.data.repository

import com.super6.fold.core.data.db.PackageSnapshotEntity
import com.super6.fold.core.data.db.SettingSnapshotEntity
import com.super6.fold.core.data.db.SnapshotBatchEntity
import com.super6.fold.core.data.db.SnapshotDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Storage abstraction for the Snapshot & Rollback Ledger so [RollbackRepository]
 * runs identically on Room (device) and in-memory (fast JVM unit tests).
 */
interface SnapshotStore {
    fun observeBatches(): Flow<List<SnapshotBatchEntity>>
    suspend fun insertBatch(batch: SnapshotBatchEntity): Long
    suspend fun insertPackageSnapshot(snapshot: PackageSnapshotEntity): Long
    suspend fun insertSettingSnapshot(snapshot: SettingSnapshotEntity): Long
    suspend fun getPackageSnapshots(batchId: Long): List<PackageSnapshotEntity>
    suspend fun getSettingSnapshots(batchId: Long): List<SettingSnapshotEntity>
    suspend fun markBatchRolledBack(batchId: Long)
}

class RoomSnapshotStore(
    private val dao: SnapshotDao,
) : SnapshotStore {
    override fun observeBatches(): Flow<List<SnapshotBatchEntity>> = dao.observeBatches()
    override suspend fun insertBatch(batch: SnapshotBatchEntity): Long = dao.insertBatch(batch)
    override suspend fun insertPackageSnapshot(snapshot: PackageSnapshotEntity): Long =
        dao.insertPackageSnapshot(snapshot)
    override suspend fun insertSettingSnapshot(snapshot: SettingSnapshotEntity): Long =
        dao.insertSettingSnapshot(snapshot)
    override suspend fun getPackageSnapshots(batchId: Long): List<PackageSnapshotEntity> =
        dao.getPackageSnapshots(batchId)
    override suspend fun getSettingSnapshots(batchId: Long): List<SettingSnapshotEntity> =
        dao.getSettingSnapshots(batchId)
    override suspend fun markBatchRolledBack(batchId: Long) = dao.markBatchRolledBack(batchId)
}

class InMemorySnapshotStore : SnapshotStore {
    private val idGen = AtomicLong(1L)
    private val batches = mutableListOf<SnapshotBatchEntity>()
    private val packages = mutableListOf<PackageSnapshotEntity>()
    private val settings = mutableListOf<SettingSnapshotEntity>()
    private val batchesFlow = MutableStateFlow<List<SnapshotBatchEntity>>(emptyList())

    override fun observeBatches(): Flow<List<SnapshotBatchEntity>> = batchesFlow.asStateFlow()

    override suspend fun insertBatch(batch: SnapshotBatchEntity): Long {
        val id = idGen.getAndIncrement()
        batches.add(0, batch.copy(id = id))
        batchesFlow.value = batches.toList()
        return id
    }

    override suspend fun insertPackageSnapshot(snapshot: PackageSnapshotEntity): Long {
        val id = idGen.getAndIncrement()
        packages.add(snapshot.copy(id = id))
        return id
    }

    override suspend fun insertSettingSnapshot(snapshot: SettingSnapshotEntity): Long {
        val id = idGen.getAndIncrement()
        settings.add(snapshot.copy(id = id))
        return id
    }

    override suspend fun getPackageSnapshots(batchId: Long): List<PackageSnapshotEntity> =
        packages.filter { it.batchId == batchId }.reversed()

    override suspend fun getSettingSnapshots(batchId: Long): List<SettingSnapshotEntity> =
        settings.filter { it.batchId == batchId }.reversed()

    override suspend fun markBatchRolledBack(batchId: Long) {
        val idx = batches.indexOfFirst { it.id == batchId }
        if (idx >= 0) {
            batches[idx] = batches[idx].copy(rolledBack = true)
            batchesFlow.value = batches.toList()
        }
    }
}
