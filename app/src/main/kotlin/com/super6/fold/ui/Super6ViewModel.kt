package com.super6.fold.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.super6.fold.core.data.backup.ProfileBackupCodec
import com.super6.fold.core.data.backup.Super6ProfileBackup
import com.super6.fold.core.data.catalog.DebloatPackageEntry
import com.super6.fold.core.data.catalog.Fold6DebloatCatalog
import com.super6.fold.core.data.catalog.SafetyTier
import com.super6.fold.core.data.db.BatterySampleDao
import com.super6.fold.core.data.db.BatterySampleEntity
import com.super6.fold.core.data.db.SnapshotBatchEntity
import com.super6.fold.core.data.parser.BatteryDumpsysParser
import com.super6.fold.core.data.parser.BatteryHealthSnapshot
import com.super6.fold.core.data.parser.DeviceCapabilities
import com.super6.fold.core.data.parser.DrainStatsCalculator
import com.super6.fold.core.data.parser.MeminfoParser
import com.super6.fold.core.data.parser.MemoryOverview
import com.super6.fold.core.data.parser.OneUiCapabilityProber
import com.super6.fold.core.data.parser.PostureDrainSummary
import com.super6.fold.core.data.repository.MutationOutcome
import com.super6.fold.core.data.repository.PackageAction
import com.super6.fold.core.data.repository.RollbackRepository
import com.super6.fold.core.data.safety.ProtectedPackages
import com.super6.fold.core.shizuku.PrivilegeState
import com.super6.fold.core.shizuku.SettingsNamespace
import com.super6.fold.core.shizuku.ShizukuSystemBridge
import com.super6.fold.core.shizuku.SystemBridge
import com.super6.fold.telemetry.LiveBatteryMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DebloatFilter(val label: String) {
    SAFE("Safe"),
    TOP_RAM("Top RAM"),
    DISABLED("Disabled"),
    ADVANCED("Advanced"),
    EXPERT("Expert"),
    UNCLASSIFIED("All Other"),
    PROTECTED("Protected"),
    ALL("All"),
}

data class ScannedPackageUi(
    val packageName: String,
    val displayName: String,
    val category: String,
    val tier: SafetyTier?, // null == UNCLASSIFIED system package
    val description: String,
    val impactIfRemoved: String,
    val isInstalled: Boolean,
    val isDisabled: Boolean,
    val isProtected: Boolean,
    val pssMb: Double?,
)

data class ArtProgressUi(
    val completed: Int,
    val total: Int,
    val currentPackage: String,
)

data class Super6UiState(
    val privilegeState: PrivilegeState = PrivilegeState.ShizukuNotRunning,
    val capabilities: DeviceCapabilities? = null,
    val battery: BatteryHealthSnapshot? = null,
    val memory: MemoryOverview? = null,
    val drainSummary: PostureDrainSummary = PostureDrainSummary(null, null, null, 0),
    val currentPosture: String = "COVER",
    val packages: List<ScannedPackageUi> = emptyList(),
    val userPackageCount: Int = 0,
    val selectedFilter: DebloatFilter = DebloatFilter.SAFE,
    val searchQuery: String = "",
    val selectedPackageName: String? = null,
    val snapshots: List<SnapshotBatchEntity> = emptyList(),
    val isBusy: Boolean = false,
    val artProgress: ArtProgressUi? = null,
    val statusMessage: String? = null,
) {
    val isChargingHot: Boolean
        get() = battery?.isCharging == true && (battery.temperatureC ?: 0.0) >= 39.0
}

@HiltViewModel
class Super6ViewModel @Inject constructor(
    private val bridge: SystemBridge,
    private val prober: OneUiCapabilityProber,
    private val rollbackRepo: RollbackRepository,
    private val liveBatteryMonitor: LiveBatteryMonitor,
    private val batterySampleDao: BatterySampleDao,
) : ViewModel() {

    private val internalState = MutableStateFlow(Super6UiState())
    private var artJob: Job? = null
    private var lastSampleLoggedMs: Long = 0L
    private var lastSampleLevel: Int = -1

    val uiState: StateFlow<Super6UiState> = combine(
        internalState,
        bridge.privilegeState,
        rollbackRepo.observeBatches(),
        batterySampleDao.observeRecentSamples(limit = 300),
    ) { state, priv, batches, samples ->
        state.copy(
            privilegeState = priv,
            snapshots = batches,
            drainSummary = DrainStatsCalculator.compute(samples),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = Super6UiState(),
    )

    init {
        refreshAll()
        startForegroundTelemetryLoop()
    }

    private fun startForegroundTelemetryLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(3_000L)
                // Only update live BatteryManager metrics while UI is subscribed
                if (bridge.privilegeState.value is PrivilegeState.ReplayMode) continue
                val live = liveBatteryMonitor.readNow() ?: continue
                val prev = internalState.value.battery
                val merged = BatteryHealthSnapshot(
                    levelPercent = live.levelPercent,
                    voltageMv = live.voltageMv ?: prev?.voltageMv,
                    temperatureC = live.temperatureC,
                    currentNowMa = live.currentNowMa ?: prev?.currentNowMa,
                    liveWattageW = live.liveWattageW ?: prev?.liveWattageW,
                    chargeCounterMah = live.chargeCounterMah ?: prev?.chargeCounterMah,
                    isCharging = live.isCharging,
                    asocPercent = prev?.asocPercent,
                    cycleCount = prev?.cycleCount,
                    firstUseDate = prev?.firstUseDate,
                    maxRecordedTempC = prev?.maxRecordedTempC,
                )
                internalState.value = internalState.value.copy(battery = merged)
                maybeLogBatterySample(merged)
            }
        }
    }

    private suspend fun maybeLogBatterySample(snapshot: BatteryHealthSnapshot) {
        val level = snapshot.levelPercent ?: return
        val temp = snapshot.temperatureC ?: return
        val now = System.currentTimeMillis()
        val shouldLog = (now - lastSampleLoggedMs >= 60_000L) || (level != lastSampleLevel)
        if (!shouldLog) return

        lastSampleLoggedMs = now
        lastSampleLevel = level
        runCatching {
            batterySampleDao.insertSample(
                BatterySampleEntity(
                    timestampEpochMs = now,
                    levelPercent = level,
                    temperatureC = temp,
                    wattageW = snapshot.liveWattageW,
                    isCharging = snapshot.isCharging,
                    asocPercent = snapshot.asocPercent,
                    cycleCount = snapshot.cycleCount,
                    posture = internalState.value.currentPosture,
                )
            )
            // Keep last 7 days of samples
            batterySampleDao.pruneOlderThan(now - 7L * 24L * 60L * 60L * 1000L)
        }
    }

    fun updatePosture(posture: String) {
        if (internalState.value.currentPosture != posture) {
            internalState.value = internalState.value.copy(currentPosture = posture)
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            internalState.value = internalState.value.copy(isBusy = true)
            bridge.refreshState()

            val caps = runCatching { prober.probe() }.getOrNull()

            val dumpsysBatt = bridge.dumpsys("battery")
            val parsedDump = if (dumpsysBatt.isSuccess) BatteryDumpsysParser.parse(dumpsysBatt.stdout) else null
            val live = if (bridge.privilegeState.value is PrivilegeState.ReplayMode) null else liveBatteryMonitor.readNow()
            val battery = mergeBattery(parsedDump, live)
            if (battery != null) maybeLogBatterySample(battery)

            val memDump = bridge.dumpsys("meminfo")
            val memory = if (memDump.isSuccess) MeminfoParser.parse(memDump.stdout) else null

            val systemInstalled = bridge.listSystemPackages().toSet()
            val userInstalled = bridge.listUserPackages()
            val disabled = bridge.listDisabledPackages().toSet()

            val catalogByPkg: Map<String, DebloatPackageEntry> =
                Fold6DebloatCatalog.entries.associateBy { it.packageName }

            val allSystemNames = if (systemInstalled.isNotEmpty()) {
                systemInstalled
            } else {
                catalogByPkg.keys
            }

            val scanned = allSystemNames.sorted().map { pkgName ->
                val catalog = catalogByPkg[pkgName]
                val isProt = ProtectedPackages.isProtected(pkgName)
                val tier = when {
                    isProt -> SafetyTier.PROTECTED
                    catalog != null -> catalog.tier
                    else -> null
                }
                ScannedPackageUi(
                    packageName = pkgName,
                    displayName = catalog?.displayName ?: humanizePackageName(pkgName),
                    category = catalog?.category ?: inferCategory(pkgName),
                    tier = tier,
                    description = catalog?.description ?: "Preinstalled system package discovered on this Fold 6.",
                    impactIfRemoved = catalog?.impactIfRemoved
                        ?: if (isProt) "CRITICAL: Hardcoded protected system component."
                        else "Unclassified system package. Verify function before disabling (1-tap Undo is always recorded).",
                    isInstalled = pkgName in systemInstalled || systemInstalled.isEmpty(),
                    isDisabled = pkgName in disabled,
                    isProtected = isProt,
                    pssMb = memory?.perPackagePssMb?.get(pkgName),
                )
            }

            val currentSelected = internalState.value.selectedPackageName
                ?.takeIf { sel -> scanned.any { it.packageName == sel } }
                ?: scanned.firstOrNull { it.tier == SafetyTier.SAFE }?.packageName
                ?: scanned.firstOrNull()?.packageName

            internalState.value = internalState.value.copy(
                capabilities = caps,
                battery = battery,
                memory = memory,
                packages = scanned,
                userPackageCount = userInstalled.size,
                selectedPackageName = currentSelected,
                isBusy = false,
            )
        }
    }

    fun requestShizukuPermission() {
        (bridge as? ShizukuSystemBridge)?.requestPermission()
    }

    fun selectFilter(filter: DebloatFilter) {
        internalState.value = internalState.value.copy(selectedFilter = filter)
    }

    fun updateSearchQuery(query: String) {
        internalState.value = internalState.value.copy(searchQuery = query)
    }

    fun selectPackage(packageName: String) {
        internalState.value = internalState.value.copy(selectedPackageName = packageName)
    }

    fun togglePackageDisabled(pkg: ScannedPackageUi) {
        viewModelScope.launch {
            val oneUi = internalState.value.capabilities?.oneUiFormatted ?: "unknown"
            val action = if (pkg.isDisabled) PackageAction.ENABLE else PackageAction.DISABLE_USER
            val outcome = rollbackRepo.applyPackageAction(
                packageName = pkg.packageName,
                action = action,
                oneUiVersion = oneUi,
                label = "${if (pkg.isDisabled) "Enable" else "Disable"} ${pkg.displayName}",
            )
            emitOutcome(outcome)
            refreshAll()
        }
    }

    fun restrictBackground(pkg: ScannedPackageUi) {
        viewModelScope.launch {
            if (pkg.isProtected) {
                internalState.value = internalState.value.copy(
                    statusMessage = "Blocked: '${pkg.packageName}' is protected."
                )
                return@launch
            }
            val res = bridge.setBackgroundRestricted(pkg.packageName, restricted = true)
            internalState.value = internalState.value.copy(
                statusMessage = if (res.isSuccess) {
                    "Restricted background execution (appops) for ${pkg.displayName}."
                } else {
                    "Failed to restrict background: ${res.stderr}"
                }
            )
        }
    }

    fun forceStop(pkg: ScannedPackageUi) {
        viewModelScope.launch {
            if (pkg.isProtected) {
                internalState.value = internalState.value.copy(
                    statusMessage = "Blocked: '${pkg.packageName}' is protected."
                )
                return@launch
            }
            val res = bridge.forceStopPackage(pkg.packageName)
            internalState.value = internalState.value.copy(
                statusMessage = if (res.isSuccess) {
                    "Force-stopped ${pkg.displayName}."
                } else {
                    "Force-stop failed: ${res.stderr}"
                }
            )
            refreshAll()
        }
    }

    fun applyZeroRiskSafeClean() {
        viewModelScope.launch {
            val oneUi = internalState.value.capabilities?.oneUiFormatted ?: "unknown"
            val targets = internalState.value.packages
                .filter { it.tier == SafetyTier.SAFE && it.isInstalled && !it.isDisabled }
                .map { it.packageName }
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

    fun startUserAppArtOptimization() {
        if (artJob?.isActive == true) return
        artJob = viewModelScope.launch {
            val userApps = bridge.listUserPackages()
            val targets = if (userApps.isNotEmpty()) {
                userApps
            } else {
                internalState.value.packages
                    .filter { it.isInstalled && !it.isDisabled }
                    .take(15)
                    .map { it.packageName }
            }

            if (targets.isEmpty()) {
                internalState.value = internalState.value.copy(statusMessage = "No installed user apps found to optimize.")
                return@launch
            }

            var ok = 0
            var thermalStopped = false
            try {
                targets.forEachIndexed { index, pkg ->
                    // Thermal safety guard every 5 packages
                    if (index > 0 && index % 5 == 0) {
                        val currentTemp = liveBatteryMonitor.readNow()?.temperatureC
                            ?: internalState.value.battery?.temperatureC
                            ?: 0.0
                        if (currentTemp >= ART_THERMAL_CUTOFF_C) {
                            thermalStopped = true
                            internalState.value = internalState.value.copy(
                                artProgress = null,
                                statusMessage = "Paused ART optimization at ${"%.1f".format(currentTemp)}°C ($ok/${targets.size} compiled) to protect battery.",
                            )
                            return@launch
                        }
                    }

                    internalState.value = internalState.value.copy(
                        artProgress = ArtProgressUi(index + 1, targets.size, pkg)
                    )
                    val res = bridge.compilePackageSpeedProfile(pkg)
                    if (res.isSuccess) ok++
                }
            } finally {
                if (!thermalStopped) {
                    internalState.value = internalState.value.copy(artProgress = null)
                }
            }

            internalState.value = internalState.value.copy(
                artProgress = null,
                statusMessage = "ART speed-profile complete ($ok/${targets.size} apps optimized).",
            )
        }
    }

    fun cancelArtOptimization() {
        artJob?.cancel()
        artJob = null
        internalState.value = internalState.value.copy(
            artProgress = null,
            statusMessage = "ART optimization canceled.",
        )
    }

    fun buildExportProfileJson(): String {
        val state = internalState.value
        val caps = state.capabilities
        val disabledSystem = state.packages.filter { it.isDisabled }.map { it.packageName }.sorted()
        val settingsMap = buildMap {
            caps?.lightPerformanceMode?.currentValue?.let { put("global:${OneUiCapabilityProber.KEY_LIGHT_PERFORMANCE}", it) }
            caps?.wifiBackgroundScan?.currentValue?.let { put("global:${OneUiCapabilityProber.KEY_WIFI_SCAN_ALWAYS}", it) }
            caps?.bleBackgroundScan?.currentValue?.let { put("global:${OneUiCapabilityProber.KEY_BLE_SCAN_ALWAYS}", it) }
            caps?.superFastCharging?.currentValue?.let { put("system:${OneUiCapabilityProber.KEY_SUPER_FAST_CHARGING}", it) }
        }
        return ProfileBackupCodec.encode(
            Super6ProfileBackup(
                exportedAtEpochMs = System.currentTimeMillis(),
                deviceModel = caps?.model ?: "SM-F956B",
                oneUiVersion = caps?.oneUiFormatted ?: "unknown",
                disabledSystemPackages = disabledSystem,
                settings = settingsMap,
            )
        )
    }

    fun importProfileJson(rawJson: String) {
        viewModelScope.launch {
            val decoded = ProfileBackupCodec.decode(rawJson)
            if (decoded.isFailure) {
                internalState.value = internalState.value.copy(
                    statusMessage = "Invalid Super-6 backup JSON: ${decoded.exceptionOrNull()?.message}"
                )
                return@launch
            }
            val backup = decoded.getOrThrow()
            val oneUi = internalState.value.capabilities?.oneUiFormatted ?: "unknown"
            val installedSystem = internalState.value.packages.map { it.packageName }.toSet()
            val alreadyDisabled = internalState.value.packages.filter { it.isDisabled }.map { it.packageName }.toSet()
            val toDisable = backup.disabledSystemPackages
                .filter { it in installedSystem && it !in alreadyDisabled && !ProtectedPackages.isProtected(it) }

            if (toDisable.isEmpty()) {
                internalState.value = internalState.value.copy(
                    statusMessage = "Profile imported: all ${backup.disabledSystemPackages.size} packages are already matched."
                )
                return@launch
            }

            val outcome = rollbackRepo.applyPackageBatch(
                packageNames = toDisable,
                action = PackageAction.DISABLE_USER,
                oneUiVersion = oneUi,
                label = "Imported Profile (${backup.deviceModel})",
            )
            emitOutcome(outcome)
            refreshAll()
        }
    }

    fun notifyMessage(message: String) {
        internalState.value = internalState.value.copy(statusMessage = message)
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

    private fun mergeBattery(
        dump: BatteryHealthSnapshot?,
        live: com.super6.fold.telemetry.LiveBatteryReading?,
    ): BatteryHealthSnapshot? {
        if (dump == null && live == null) return null
        return BatteryHealthSnapshot(
            levelPercent = live?.levelPercent ?: dump?.levelPercent,
            voltageMv = live?.voltageMv ?: dump?.voltageMv,
            temperatureC = live?.temperatureC ?: dump?.temperatureC,
            currentNowMa = live?.currentNowMa ?: dump?.currentNowMa,
            liveWattageW = live?.liveWattageW ?: dump?.liveWattageW,
            chargeCounterMah = live?.chargeCounterMah ?: dump?.chargeCounterMah,
            isCharging = live?.isCharging ?: dump?.isCharging ?: false,
            asocPercent = dump?.asocPercent,
            cycleCount = dump?.cycleCount,
            firstUseDate = dump?.firstUseDate,
            maxRecordedTempC = dump?.maxRecordedTempC,
        )
    }

    companion object {
        private const val ART_THERMAL_CUTOFF_C = 40.5

        private fun humanizePackageName(pkg: String): String {
            val tail = pkg.substringAfterLast('.')
            return tail.replaceFirstChar { it.uppercase() }
        }

        private fun inferCategory(pkg: String): String = when {
            pkg.startsWith("com.samsung.") || pkg.startsWith("com.sec.") -> "Samsung System"
            pkg.startsWith("com.google.") -> "Google"
            pkg.startsWith("com.qualcomm.") || pkg.startsWith("vendor.qti.") -> "Qualcomm / Hardware"
            pkg.startsWith("com.android.") -> "Android Core"
            pkg.startsWith("com.facebook.") || pkg.startsWith("com.meta.") -> "Meta"
            pkg.startsWith("com.microsoft.") -> "Microsoft"
            else -> "System"
        }
    }
}
