package com.super6.fold.core.data.repository

import com.super6.fold.core.data.db.PackageSnapshotEntity
import com.super6.fold.core.data.db.SettingSnapshotEntity
import com.super6.fold.core.data.db.SnapshotBatchEntity
import com.super6.fold.core.data.safety.ProtectedPackages
import com.super6.fold.core.shizuku.SettingsNamespace
import com.super6.fold.core.shizuku.SystemBridge
import kotlinx.coroutines.flow.Flow

enum class PackageAction {
    DISABLE_USER,
    ENABLE,
    UNINSTALL_USER,
}

sealed interface MutationOutcome {
    data class Success(val batchId: Long, val message: String) : MutationOutcome
    data class Rejected(val reason: String) : MutationOutcome
    data class Failed(val error: String) : MutationOutcome
}

/**
 * Transactional safety pipeline:
 * 1. Enforces compile-time [ProtectedPackages] blocklist.
 * 2. Snapshots exact pre-mutation state (`null` vs original value / package state).
 * 3. Executes via [SystemBridge] and records verification status.
 * 4. Supports 1-tap rollback in reverse order.
 */
class RollbackRepository(
    private val bridge: SystemBridge,
    private val store: SnapshotStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    fun observeBatches(): Flow<List<SnapshotBatchEntity>> = store.observeBatches()

    suspend fun applyPackageAction(
        packageName: String,
        action: PackageAction,
        oneUiVersion: String,
        label: String = "${action.name}: $packageName",
    ): MutationOutcome {
        if (action != PackageAction.ENABLE && ProtectedPackages.isProtected(packageName)) {
            return MutationOutcome.Rejected(
                "Blocked by ProtectedPackages guard: '$packageName' cannot be disabled or uninstalled."
            )
        }

        val disabledBefore = bridge.listDisabledPackages().toSet()
        val priorState = if (packageName in disabledBefore) "DISABLED_USER" else "ENABLED"

        val batchId = store.insertBatch(
            SnapshotBatchEntity(
                createdAtEpochMs = clockMs(),
                label = label,
                oneUiVersion = oneUiVersion,
            )
        )

        val result = when (action) {
            PackageAction.DISABLE_USER -> bridge.setPackageEnabled(packageName, enabled = false)
            PackageAction.ENABLE -> bridge.setPackageEnabled(packageName, enabled = true)
            PackageAction.UNINSTALL_USER -> bridge.uninstallPackageForUser0(packageName)
        }

        store.insertPackageSnapshot(
            PackageSnapshotEntity(
                batchId = batchId,
                packageName = packageName,
                priorState = priorState,
                appliedAction = action.name,
                status = if (result.isSuccess) "VERIFIED" else "FAILED",
            )
        )

        return if (result.isSuccess) {
            MutationOutcome.Success(batchId, "Applied ${action.name} to $packageName")
        } else {
            MutationOutcome.Failed(result.stderr.ifBlank { "Command failed (exit ${result.exitCode})" })
        }
    }

    suspend fun applyPackageBatch(
        packageNames: List<String>,
        action: PackageAction,
        oneUiVersion: String,
        label: String,
    ): MutationOutcome {
        val eligible = packageNames
            .distinct()
            .filter { pkg -> action == PackageAction.ENABLE || !ProtectedPackages.isProtected(pkg) }
        if (eligible.isEmpty()) {
            return MutationOutcome.Rejected("No eligible non-protected packages to modify.")
        }

        val disabledBefore = bridge.listDisabledPackages().toSet()
        val batchId = store.insertBatch(
            SnapshotBatchEntity(
                createdAtEpochMs = clockMs(),
                label = label,
                oneUiVersion = oneUiVersion,
            )
        )

        var appliedCount = 0
        var failedCount = 0
        for (pkg in eligible) {
            val priorState = if (pkg in disabledBefore) "DISABLED_USER" else "ENABLED"
            val result = when (action) {
                PackageAction.DISABLE_USER -> bridge.setPackageEnabled(pkg, enabled = false)
                PackageAction.ENABLE -> bridge.setPackageEnabled(pkg, enabled = true)
                PackageAction.UNINSTALL_USER -> bridge.uninstallPackageForUser0(pkg)
            }
            store.insertPackageSnapshot(
                PackageSnapshotEntity(
                    batchId = batchId,
                    packageName = pkg,
                    priorState = priorState,
                    appliedAction = action.name,
                    status = if (result.isSuccess) "VERIFIED" else "FAILED",
                )
            )
            if (result.isSuccess) appliedCount++ else failedCount++
        }

        return if (failedCount == 0) {
            MutationOutcome.Success(batchId, "$label ($appliedCount packages) — reversible in 1 tap.")
        } else {
            MutationOutcome.Failed("$appliedCount succeeded, $failedCount failed.")
        }
    }

    suspend fun applySettingMutation(
        namespace: SettingsNamespace,
        key: String,
        newValue: String,
        oneUiVersion: String,
        allowCreatingMissingKey: Boolean = false,
        label: String = "Set ${namespace.cliName}:$key=$newValue",
    ): MutationOutcome {
        val priorValue = bridge.getSetting(namespace, key)
        if (priorValue == null && !allowCreatingMissingKey) {
            return MutationOutcome.Rejected(
                "Refused to write missing key '${namespace.cliName}:$key' (null on One UI $oneUiVersion)."
            )
        }

        val batchId = store.insertBatch(
            SnapshotBatchEntity(
                createdAtEpochMs = clockMs(),
                label = label,
                oneUiVersion = oneUiVersion,
            )
        )

        val result = bridge.putSetting(namespace, key, newValue)
        store.insertSettingSnapshot(
            SettingSnapshotEntity(
                batchId = batchId,
                namespace = namespace.cliName,
                settingKey = key,
                priorValue = priorValue,
                appliedValue = newValue,
                status = if (result.isSuccess) "VERIFIED" else "FAILED",
            )
        )

        return if (result.isSuccess) {
            MutationOutcome.Success(batchId, "Updated $key to $newValue")
        } else {
            MutationOutcome.Failed(result.stderr.ifBlank { "settings put failed" })
        }
    }

    suspend fun rollbackBatch(batchId: Long): MutationOutcome {
        val pkgSnaps = store.getPackageSnapshots(batchId)
        val settingSnaps = store.getSettingSnapshots(batchId)
        if (pkgSnaps.isEmpty() && settingSnaps.isEmpty()) {
            return MutationOutcome.Rejected("No snapshot entries found for batch #$batchId")
        }

        var failures = 0

        for (snap in pkgSnaps) {
            val res = when (snap.appliedAction) {
                PackageAction.UNINSTALL_USER.name -> bridge.restorePackageForUser0(snap.packageName)
                PackageAction.DISABLE_USER.name -> {
                    if (snap.priorState == "ENABLED") {
                        bridge.setPackageEnabled(snap.packageName, enabled = true)
                    } else {
                        bridge.setPackageEnabled(snap.packageName, enabled = false)
                    }
                }
                PackageAction.ENABLE.name -> {
                    if (snap.priorState == "DISABLED_USER") {
                        bridge.setPackageEnabled(snap.packageName, enabled = false)
                    } else {
                        bridge.setPackageEnabled(snap.packageName, enabled = true)
                    }
                }
                else -> continue
            }
            if (!res.isSuccess) failures++
        }

        for (snap in settingSnaps) {
            val ns = SettingsNamespace.entries.firstOrNull { it.cliName == snap.namespace } ?: continue
            val res = if (snap.priorValue == null) {
                bridge.deleteSetting(ns, snap.settingKey)
            } else {
                bridge.putSetting(ns, snap.settingKey, snap.priorValue)
            }
            if (!res.isSuccess) failures++
        }

        return if (failures == 0) {
            store.markBatchRolledBack(batchId)
            MutationOutcome.Success(batchId, "Rolled back batch #$batchId cleanly.")
        } else {
            MutationOutcome.Failed("Rollback completed with $failures failure(s).")
        }
    }
}
