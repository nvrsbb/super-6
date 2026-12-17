package com.super6.fold.core.data

import com.super6.fold.core.data.parser.BatteryDumpsysParser
import com.super6.fold.core.data.parser.OneUiCapabilityProber
import com.super6.fold.core.data.repository.InMemorySnapshotStore
import com.super6.fold.core.data.repository.MutationOutcome
import com.super6.fold.core.data.repository.PackageAction
import com.super6.fold.core.data.repository.RollbackRepository
import com.super6.fold.core.data.safety.ProtectedPackages
import com.super6.fold.core.shizuku.ReplaySystemBridge
import com.super6.fold.core.shizuku.SampleFold6Fixture
import com.super6.fold.core.shizuku.SettingsNamespace
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Super6CoreSafetyAndParserTest {

    @Test
    fun `protected packages guard blocks critical Fold 6 system apps and GPU drivers`() {
        assertTrue(ProtectedPackages.isProtected("com.sec.android.app.launcher"))
        assertTrue(ProtectedPackages.isProtected("com.android.systemui"))
        assertTrue(ProtectedPackages.isProtected("com.samsung.android.knox.custom"))
        assertTrue(ProtectedPackages.isProtected("com.samsung.gamedriver.sm8650"))
        assertTrue(ProtectedPackages.isProtected("com.super6.fold"))
        assertFalse(ProtectedPackages.isProtected("com.facebook.system"))
        assertFalse(ProtectedPackages.isProtected("com.samsung.android.aremoji"))
    }

    @Test
    fun `battery dumpsys parser extracts real One UI 9 telemetry, wattage, and first use date`() {
        val raw = SampleFold6Fixture.default().dumpsysOutputs.getValue("battery")
        val parsed = BatteryDumpsysParser.parse(raw)

        assertEquals(34, parsed.levelPercent)
        assertEquals(3827, parsed.voltageMv)
        assertEquals(31.9, parsed.temperatureC!!, 0.01)
        assertEquals(364.06, parsed.currentNowMa!!, 0.05)
        assertEquals(1.39, parsed.liveWattageW!!, 0.05)
        assertEquals(1457, parsed.chargeCounterMah)
        assertTrue(parsed.isCharging)
        assertEquals(92, parsed.asocPercent)
        assertEquals(758.58, parsed.cycleCount!!, 0.01)
        assertEquals("2024-07-25", parsed.firstUseDate)
        assertEquals(49.6, parsed.maxRecordedTempC!!, 0.01)
    }

    @Test
    fun `battery dumpsys parser still supports legacy unbracketed One UI 6 and 7 fields`() {
        val legacyRaw = """
            level: 85
            mSavedBatteryAsoc: 97
            mSavedBatteryUsage: 14200
        """.trimIndent()
        val parsed = BatteryDumpsysParser.parse(legacyRaw)

        assertEquals(85, parsed.levelPercent)
        assertEquals(97, parsed.asocPercent)
        assertEquals(142.0, parsed.cycleCount!!, 0.01)
    }

    @Test
    fun `capability prober reads One UI 9 global, system, and secure keys accurately`() = runTest {
        val prober = OneUiCapabilityProber(ReplaySystemBridge())
        val caps = prober.probe()

        assertEquals("SM-F956B", caps.model)
        assertEquals("9.0.0", caps.oneUiFormatted)
        assertTrue(caps.lightPerformanceMode.isSupported)
        assertEquals("1", caps.lightPerformanceMode.currentValue)
        assertEquals("95", caps.batteryProtectionThreshold.currentValue)
        assertEquals("0", caps.ramPlusSizeMb.currentValue)
        assertEquals("1", caps.wifiBackgroundScan.currentValue)
        assertEquals("1", caps.bleBackgroundScan.currentValue)
        assertEquals("0", caps.superFastCharging.currentValue)
        assertEquals("0", caps.innerRefreshRateMode.currentValue)
        assertEquals("0", caps.coverRefreshRateMode.currentValue)
    }

    @Test
    fun `rollback repository blocks protected package without calling bridge`() = runTest {
        val bridge = ReplaySystemBridge()
        val repo = RollbackRepository(bridge, InMemorySnapshotStore())

        val outcome = repo.applyPackageAction(
            packageName = "com.samsung.gamedriver.sm8650",
            action = PackageAction.DISABLE_USER,
            oneUiVersion = "9.0.0",
        )

        assertTrue(outcome is MutationOutcome.Rejected)
        assertTrue(bridge.executedCommands.isEmpty())
    }

    @Test
    fun `batch disable skips protected packages and rolls back entire batch in 1 tap`() = runTest {
        val bridge = ReplaySystemBridge()
        val repo = RollbackRepository(bridge, InMemorySnapshotStore())

        val outcome = repo.applyPackageBatch(
            packageNames = listOf(
                "com.facebook.system",
                "com.facebook.appmanager",
                "com.sec.android.app.launcher", // must be silently filtered out
            ),
            action = PackageAction.DISABLE_USER,
            oneUiVersion = "9.0.0",
            label = "Zero-Risk Clean",
        )
        assertTrue(outcome is MutationOutcome.Success)
        val disabledAfter = bridge.listDisabledPackages()
        assertTrue("com.facebook.system" in disabledAfter)
        assertTrue("com.facebook.appmanager" in disabledAfter)
        assertFalse("com.sec.android.app.launcher" in disabledAfter)

        val batchId = (outcome as MutationOutcome.Success).batchId
        assertTrue(repo.rollbackBatch(batchId) is MutationOutcome.Success)
        val disabledAfterRollback = bridge.listDisabledPackages()
        assertFalse("com.facebook.system" in disabledAfterRollback)
        assertFalse("com.facebook.appmanager" in disabledAfterRollback)
    }

    @Test
    fun `setting mutation refuses missing null key by default and rolls back cleanly`() = runTest {
        val bridge = ReplaySystemBridge()
        val repo = RollbackRepository(bridge, InMemorySnapshotStore())

        val rejected = repo.applySettingMutation(
            namespace = SettingsNamespace.GLOBAL,
            key = "nonexistent_samsung_key",
            newValue = "0",
            oneUiVersion = "9.0.0",
        )
        assertTrue(rejected is MutationOutcome.Rejected)
        assertNull(bridge.getSetting(SettingsNamespace.GLOBAL, "nonexistent_samsung_key"))

        assertEquals("1", bridge.getSetting(SettingsNamespace.GLOBAL, "sem_low_heat_mode"))
        val updated = repo.applySettingMutation(
            namespace = SettingsNamespace.GLOBAL,
            key = "sem_low_heat_mode",
            newValue = "0",
            oneUiVersion = "9.0.0",
        )
        assertTrue(updated is MutationOutcome.Success)
        assertEquals("0", bridge.getSetting(SettingsNamespace.GLOBAL, "sem_low_heat_mode"))

        val batchId = (updated as MutationOutcome.Success).batchId
        assertTrue(repo.rollbackBatch(batchId) is MutationOutcome.Success)
        assertEquals("1", bridge.getSetting(SettingsNamespace.GLOBAL, "sem_low_heat_mode"))

        val created = repo.applySettingMutation(
            namespace = SettingsNamespace.GLOBAL,
            key = "experimental_key",
            newValue = "1",
            oneUiVersion = "9.0.0",
            allowCreatingMissingKey = true,
        )
        assertTrue(created is MutationOutcome.Success)
        assertTrue(repo.rollbackBatch((created as MutationOutcome.Success).batchId) is MutationOutcome.Success)
        assertNull(bridge.getSetting(SettingsNamespace.GLOBAL, "experimental_key"))
    }
}
