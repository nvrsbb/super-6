package com.super6.fold.core.data

import com.super6.fold.core.data.backup.ProfileBackupCodec
import com.super6.fold.core.data.backup.Super6ProfileBackup
import com.super6.fold.core.data.db.BatterySampleEntity
import com.super6.fold.core.data.parser.DrainStatsCalculator
import com.super6.fold.core.data.parser.MeminfoParser
import com.super6.fold.core.shizuku.SampleFold6Fixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Super6V2CoreTest {

    @Test
    fun `meminfo parser extracts RAM totals and aggregates multi-process PSS by package`() {
        val raw = SampleFold6Fixture.default().dumpsysOutputs.getValue("meminfo") + "\n"
        val parsed = MeminfoParser.parse(raw)

        assertEquals(11213, parsed.totalRamMb)
        assertEquals(6953, parsed.usedRamMb)
        assertEquals(3820, parsed.freeRamMb)
        assertEquals(1210, parsed.zramUsedMb)
        assertEquals(418.08, parsed.perPackagePssMb.getValue("com.android.systemui"), 0.2)
        assertEquals("com.android.systemui", parsed.topConsumers.first().packageName)
        assertTrue(parsed.perPackagePssMb.containsKey("com.microsoft.skydrive"))
    }

    @Test
    fun `meminfo parser aggregates sub-processes of the same package`() {
        val multiProc = """
            Total PSS by process:
                102,400K: com.example.app (pid 101 / activities)
                 51,200K: com.example.app:remote (pid 102)

            Total RAM: 12,288,000K
        """.trimIndent()

        val parsed = MeminfoParser.parse(multiProc)
        assertEquals(150.0, parsed.perPackagePssMb.getValue("com.example.app"), 0.01)
    }

    @Test
    fun `drain calculator splits Cover vs Unfolded discharge rate and ignores charging`() {
        val t0 = 1_700_000_000_000L
        val samples = listOf(
            // Cover screen: 30 minutes, 3% drop -> 6.0 %/hr
            BatterySampleEntity(timestampEpochMs = t0, levelPercent = 80, temperatureC = 30.0, wattageW = -1.2, isCharging = false, asocPercent = 92, cycleCount = 758.6, posture = "COVER"),
            BatterySampleEntity(timestampEpochMs = t0 + 30 * 60_000L, levelPercent = 77, temperatureC = 31.0, wattageW = -1.3, isCharging = false, asocPercent = 92, cycleCount = 758.6, posture = "COVER"),
            // Unfolded screen: 30 minutes, 6% drop -> 12.0 %/hr
            BatterySampleEntity(timestampEpochMs = t0 + 31 * 60_000L, levelPercent = 77, temperatureC = 33.5, wattageW = -2.8, isCharging = false, asocPercent = 92, cycleCount = 758.6, posture = "UNFOLDED"),
            BatterySampleEntity(timestampEpochMs = t0 + 61 * 60_000L, levelPercent = 71, temperatureC = 35.0, wattageW = -3.0, isCharging = false, asocPercent = 92, cycleCount = 758.6, posture = "UNFOLDED"),
            // Charging spike ignored for drain rate
            BatterySampleEntity(timestampEpochMs = t0 + 70 * 60_000L, levelPercent = 82, temperatureC = 39.5, wattageW = 18.0, isCharging = true, asocPercent = 92, cycleCount = 758.6, posture = "COVER"),
        )

        val summary = DrainStatsCalculator.compute(samples)
        assertNotNull(summary.coverDrainPctPerHour)
        assertNotNull(summary.unfoldedDrainPctPerHour)
        assertEquals(6.0, summary.coverDrainPctPerHour!!, 0.01)
        assertEquals(12.0, summary.unfoldedDrainPctPerHour!!, 0.01)
        assertEquals(39.5, summary.peakSessionTempC!!, 0.01)
        assertEquals(5, summary.sampleCount)
    }

    @Test
    fun `profile backup codec round-trips disabled packages and settings cleanly`() {
        val original = Super6ProfileBackup(
            exportedAtEpochMs = 1_765_960_000_000L,
            deviceModel = "SM-F956B",
            oneUiVersion = "9.0.0",
            disabledSystemPackages = listOf("com.facebook.system", "com.facebook.appmanager"),
            settings = mapOf("global:sem_low_heat_mode" to "1", "global:wifi_scan_always_enabled" to "0"),
        )

        val json = ProfileBackupCodec.encode(original)
        val decoded = ProfileBackupCodec.decode(json).getOrThrow()

        assertEquals(original, decoded)
    }
}
