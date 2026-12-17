package com.super6.fold.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "battery_samples")
data class BatterySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampEpochMs: Long,
    val levelPercent: Int,
    val temperatureC: Double,
    val wattageW: Double?,
    val isCharging: Boolean,
    val asocPercent: Int?,
    val cycleCount: Double?,
    val posture: String, // COVER | UNFOLDED
)

@Dao
interface BatterySampleDao {
    @Insert
    suspend fun insertSample(sample: BatterySampleEntity): Long

    @Query("SELECT * FROM battery_samples ORDER BY timestampEpochMs DESC LIMIT :limit")
    fun observeRecentSamples(limit: Int = 200): Flow<List<BatterySampleEntity>>

    @Query("SELECT * FROM battery_samples ORDER BY timestampEpochMs DESC LIMIT 1")
    suspend fun getLatestSample(): BatterySampleEntity?

    @Query("DELETE FROM battery_samples WHERE timestampEpochMs < :cutoffEpochMs")
    suspend fun pruneOlderThan(cutoffEpochMs: Long)
}
