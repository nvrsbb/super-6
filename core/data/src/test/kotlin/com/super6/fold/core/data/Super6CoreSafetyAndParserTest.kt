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
    fun `protected packages guard blocks critical Fold 6 system apps`() {
        assertTrue(ProtectedPackages.isProtected("com.sec.android.app.launcher"))
        assertTrue(ProtectedPackages.isProtected("com.android.systemui"))
        assertTrue(ProtectedPackages.isProtected("com.samsung.android.knox.custom"))
        assertTrue(ProtectedPackages.isProtected("com.super6.fold"))
        assertFalse(ProtectedPackages.isProtected("com.facebook.system"))
        assertFalse(ProtectedPackages.isProtected("com.samsung.android.aremoji"))
    }

    @Test
    fun `battery dumpsys parser extracts Samsung One UI 9 bracketed ASOC and cycles`() {
        val raw = SampleFold6Fixture.default().dumpsysOutputs.getValue("battery")
        val parsed = BatteryDumpsysParser.parse(raw)

        assertEquals(78, parsed.levelPercent)
        assertEquals(4085, parsed.voltageMv)
        assertEquals(31.4, parsed.temperatureC!!, 0.01)
        assertFalse(parsed.isCharging)
        assertEquals(92, parsed.asocPercent)
        assertEquals(758.58, parsed.cycleCount!!, 0.01)
        assertEquals(41.2, parsed.maxRecordedTempC!!, 0.01)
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
    fun `capability prober formats One UI version and flags missing keys unsupported`() = runTest {
        val fixture = SampleFold6Fixture.default().copy(
            props = SampleFold6Fixture.default().props + ("ro.build.version.oneui" to "90000"),
            settings = mapOf("global:sem_low_heat_mode" to "1"),
        )
        val prober = OneUiCapabilityProber(ReplaySystemBridge(fixture))
        val caps = prober.probe()

        assertEquals("SM-F956B", caps.model)
        assertEquals("9.0.0", caps.oneUiFormatted)
        assertTrue(caps.lightPerformanceMode.isSupported)
        assertEquals("1", caps.lightPerformanceMode.currentValue)
        assertFalse(caps.batteryProtection.isSupported)
        assertNull(caps.batteryProtection.currentValue)
    }

    @Test
    fun `rollback repository blocks protected package without calling bridge`() = runTest {
        val bridge = ReplaySystemBridge()
        val repo = RollbackRepository(bridge, InMemorySnapshotStore())

        val outcome = repo.applyPackageAction(
            packageName = "com.sec.android.app.launcher",
            action = PackageAction.DISABLE_USER,
            oneUiVersion = "9.0.0",
        )

        assertTrue(outcome is MutationOutcome.Rejected)
        assertTrue(bridge.executedCommands.isEmpty())
    }

    @Test
    fun `disable package and rollback restores enabled state`() = runTest {
        val bridge = ReplaySystemBridge()
        val repo = RollbackRepository(bridge, InMemorySnapshotStore())

        val applied = repo.applyPackageAction(
            packageName = "com.facebook.system",
            action = PackageAction.DISABLE_USER,
            oneUiVersion = "9.0.0",
        )
        assertTrue(applied is MutationOutcome.Success)
        assertTrue("com.facebook.system" in bridge.listDisabledPackages())

        val batchId = (applied as MutationOutcome.Success).batchId
        val rolledBack = repo.rollbackBatch(batchId)
        assertTrue(rolledBack is MutationOutcome.Success)
        assertFalse("com.facebook.system" in bridge.listDisabledPackages())
    }

    @Test
    fun `setting mutation refuses missing null key by default and rolls back cleanly`() = runTest {
        val bridge = ReplaySystemBridge()
        val repo = RollbackRepository(bridge, InMemorySnapshotStore())

        // Missing key should be rejected by default
        val rejected = repo.applySettingMutation(
            namespace = SettingsNamespace.GLOBAL,
            key = "nonexistent_samsung_key",
            newValue = "0",
            oneUiVersion = "9.0.0",
        )
        assertTrue(rejected is MutationOutcome.Rejected)
        assertNull(bridge.getSetting(SettingsNamespace.GLOBAL, "nonexistent_samsung_key"))

        // Existing key mutates and rolls back to exact original value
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

        // Explicit creation of a previously-null key rolls back via settings delete
        val created = repo.applySettingMutation(
            namespace = SettingsNamespace.GLOBAL,
            key = "experimental_key",
            newValue = "1",
            oneUiVersion = "9.0.0",
            allowCreatingMissingKey = true,
        )
        assertTrue(created is MutationOutcome.Success)
        assertEquals("1", bridge.getSetting(SettingsNamespace.GLOBAL, "experimental_key"))
        assertTrue(repo.rollbackBatch((created as MutationOutcome.Success).batchId) is MutationOutcome.Success)
        assertNull(bridge.getSetting(SettingsNamespace.GLOBAL, "experimental_key"))
    }
}
