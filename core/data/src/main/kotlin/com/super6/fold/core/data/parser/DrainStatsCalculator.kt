package com.super6.fold.core.data.parser

import com.super6.fold.core.data.db.BatterySampleEntity

data class PostureDrainSummary(
    val coverDrainPctPerHour: Double?,
    val unfoldedDrainPctPerHour: Double?,
    val peakSessionTempC: Double?,
    val sampleCount: Int,
)

/**
 * Computes conservative Cover vs. Unfolded discharge rates (%/hr) from chronological
 * discharging telemetry samples, ignoring charging segments and long idle gaps (> 45 min).
 */
object DrainStatsCalculator {

    private const val MAX_SEGMENT_GAP_MS = 45 * 60 * 1000L
    private const val MIN_SEGMENT_DURATION_MS = 60 * 1000L

    fun compute(samplesDescending: List<BatterySampleEntity>): PostureDrainSummary {
        if (samplesDescending.isEmpty()) {
            return PostureDrainSummary(null, null, null, 0)
        }
        val ordered = samplesDescending.sortedBy { it.timestampEpochMs }
        val peakTemp = ordered.maxOfOrNull { it.temperatureC }

        var coverDropPct = 0.0
        var coverDurationMs = 0L
        var unfoldedDropPct = 0.0
        var unfoldedDurationMs = 0L

        for (i in 1 until ordered.size) {
            val prev = ordered[i - 1]
            val curr = ordered[i]
            if (prev.isCharging || curr.isCharging) continue
            if (prev.posture != curr.posture) continue

            val dt = curr.timestampEpochMs - prev.timestampEpochMs
            if (dt < MIN_SEGMENT_DURATION_MS || dt > MAX_SEGMENT_GAP_MS) continue

            val drop = (prev.levelPercent - curr.levelPercent).coerceAtLeast(0)
            if (curr.posture == "UNFOLDED") {
                unfoldedDropPct += drop
                unfoldedDurationMs += dt
            } else {
                coverDropPct += drop
                coverDurationMs += dt
            }
        }

        val coverRate = if (coverDurationMs >= 5 * 60 * 1000L) {
            coverDropPct / (coverDurationMs / 3_600_000.0)
        } else {
            null
        }
        val unfoldedRate = if (unfoldedDurationMs >= 5 * 60 * 1000L) {
            unfoldedDropPct / (unfoldedDurationMs / 3_600_000.0)
        } else {
            null
        }

        return PostureDrainSummary(
            coverDrainPctPerHour = coverRate,
            unfoldedDrainPctPerHour = unfoldedRate,
            peakSessionTempC = peakTemp,
            sampleCount = ordered.size,
        )
    }
}
