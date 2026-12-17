package com.super6.fold.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.super6.fold.core.data.catalog.DebloatPackageEntry
import com.super6.fold.core.data.catalog.Fold6DebloatCatalog
import com.super6.fold.core.data.catalog.SafetyTier
import com.super6.fold.core.data.db.SnapshotBatchEntity
import com.super6.fold.core.data.parser.BatteryDumpsysParser
import com.super6.fold.core.data.parser.BatteryHealthSnapshot
import com.super6.fold.core.data.parser.DeviceCapabilities
import com.super6.fold.core.data.parser.OneUiCapabilityProber
import com.super6.fold.core.data.repository.MutationOutcome
import com.super6.fold.core.data.repository.PackageAction
import com.super6.fold.core.data.repository.RollbackRepository
import com.super6.fold.core.shizuku.PrivilegeState
import com.super6.fold.core.shizuku.SettingsNamespace
import com.super6.fold.core.shizuku.ShizukuSystemBridge
import com.super6.fold.core.shizuku.SystemBridge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CatalogPackageUi(
    val entry: DebloatPackageEntry,
    val isInstalled: Boolean,
    val isDisabled: Boolean,
)

data class Super6UiState(
    val privilegeState: PrivilegeState = PrivilegeState.ShizukuNotRunning,
    val capabilities: DeviceCapabilities? = null,
    val battery: BatteryHealthSnapshot? = null,
    val packages: List<CatalogPackageUi> = emptyList(),
    val selectedTierFilter: SafetyTier? = SafetyTier.SAFE,
    val snapshots: List<SnapshotBatchEntity> = emptyList(),
    val isBusy: Boolean = false,
    val artProgressText: String? = null,
    val statusMessage: String? = null,
)

@HiltViewModel
class Super6ViewModel @Inject constructor(
    private val bridge: SystemBridge,
    private val prober: OneUiCapabilityProber,
    private val rollbackRepo: RollbackRepository,
) : ViewModel() {

    private val internalState = MutableStateFlow(Super6UiState())

    val uiState: StateFlow<Super6UiState> = combine(
        internalState,
        bridge.privilegeState,
        rollbackRepo.observeBatches(),
    ) { state, priv, batches ->
        state.copy(
            privilegeState = priv,
            snapshots = batches,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = Super6UiState(),
    )

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            internalState.value = internalState.value.copy(isBusy = true)
            bridge.refreshState()

            val caps = runCatching { prober.probe() }.getOrNull()
            val batteryDump = bridge.dumpsys("battery")
            val battery = if (batteryDump.isSuccess) {
                BatteryDumpsysParser.parse(batteryDump.stdout)
            } else {
                null
            }

            val systemInstalled = bridge.listSystemPackages().toSet()
            val disabled = bridge.listDisabledPackages().toSet()
            val catalogUi = Fold6DebloatCatalog.entries
                .map { entry ->
                    CatalogPackageUi(
                        entry = entry,
                        isInstalled = entry.packageName in systemInstalled,
                        isDisabled = entry.packageName in disabled,
                    )
                }
                .filter { it.isInstalled || it.isDisabled || systemInstalled.isEmpty() }

            internalState.value = internalState.value.copy(
                capabilities = caps,
                battery = battery,
                packages = catalogUi,
                isBusy = false,
            )
        }
    }

    fun requestShizukuPermission() {
        (bridge as? ShizukuSystemBridge)?.requestPermission()
    }

    fun selectTierFilter(tier: SafetyTier?) {
        internalState.value = internalState.value.copy(selectedTierFilter = tier)
    }

    fun togglePackageDisabled(pkg: CatalogPackageUi) {
        viewModelScope.launch {
            val oneUi = internalState.value.capabilities?.oneUiFormatted ?: "unknown"
            val action = if (pkg.isDisabled) PackageAction.ENABLE else PackageAction.DISABLE_USER
            val outcome = rollbackRepo.applyPackageAction(
                packageName = pkg.entry.packageName,
                action = action,
                oneUiVersion = oneUi,
                label = "${if (pkg.isDisabled) "Enable" else "Disable"} ${pkg.entry.displayName}",
            )
            emitOutcome(outcome)
            refreshAll()
        }
    }

    fun applyZeroRiskSafeClean() {
        viewModelScope.launch {
            val oneUi = internalState.value.capabilities?.oneUiFormatted ?: "unknown"
            val targets = internalState.value.packages
                .filter { it.entry.tier == SafetyTier.SAFE && it.isInstalled && !it.isDisabled }
                .map { it.entry.packageName }
            val outcome = rollbackRepo.applyPackageBatch(
                packageNames = targets,
                action = PackageAction.DISABLE_USER,
                oneUiVersion = oneUi,
                label = "Zero-Risk Clean (All Safe)",
            )
            emitOutcome(outcome)
            refreshAll()
        }
    }

    fun toggleBooleanSetting(
        namespace: SettingsNamespace,
        key: String,
        enable: Boolean,
        label: String,
    ) {
        viewModelScope.launch {
            val oneUi = internalState.value.capabilities?.oneUiFormatted ?: "unknown"
            val outcome = rollbackRepo.applySettingMutation(
                namespace = namespace,
                key = key,
                newValue = if (enable) "1" else "0",
                oneUiVersion = oneUi,
                label = label,
            )
            emitOutcome(outcome)
            refreshAll()
        }
    }

    fun rollbackBatch(batchId: Long) {
        viewModelScope.launch {
            val outcome = rollbackRepo.rollbackBatch(batchId)
            emitOutcome(outcome)
            refreshAll()
        }
    }

    fun runArtSpeedProfileSample() {
        viewModelScope.launch {
            val targets = internalState.value.packages
                .filter { it.isInstalled && !it.isDisabled }
                .take(8)
            if (targets.isEmpty()) {
                internalState.value = internalState.value.copy(statusMessage = "No eligible packages to compile.")
                return@launch
            }
            var ok = 0
            targets.forEachIndexed { index, pkg ->
                internalState.value = internalState.value.copy(
                    artProgressText = "Optimizing ${index + 1}/${targets.size}: ${pkg.entry.displayName}"
                )
                val res = bridge.compilePackageSpeedProfile(pkg.entry.packageName)
                if (res.isSuccess) ok++
            }
            internalState.value = internalState.value.copy(
                artProgressText = null,
                statusMessage = "ART speed-profile complete ($ok/${targets.size} packages).",
            )
        }
    }

    fun clearStatusMessage() {
        internalState.value = internalState.value.copy(statusMessage = null)
    }

    private fun emitOutcome(outcome: MutationOutcome) {
        val msg = when (outcome) {
            is MutationOutcome.Success -> outcome.message
            is MutationOutcome.Rejected -> outcome.reason
            is MutationOutcome.Failed -> "Failed: ${outcome.error}"
        }
        internalState.value = internalState.value.copy(statusMessage = msg)
    }
}
