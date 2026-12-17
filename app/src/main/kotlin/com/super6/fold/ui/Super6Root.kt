package com.super6.fold.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.super6.fold.core.data.catalog.SafetyTier
import com.super6.fold.core.data.parser.OneUiCapabilityProber
import com.super6.fold.core.data.parser.ProbedSetting
import com.super6.fold.core.shizuku.PrivilegeState
import com.super6.fold.core.shizuku.SettingsNamespace

private enum class Super6Destination(
    val label: String,
    val icon: ImageVector,
) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard),
    DEBLOATER("Debloater", Icons.Default.CleaningServices),
    BATTERY("Battery", Icons.Default.BatteryChargingFull),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Super6Root(
    viewModel: Super6ViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var currentDestination by rememberSaveable { mutableStateOf(Super6Destination.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Super6Destination.entries.forEach { dest ->
                item(
                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                    label = { Text(dest.label) },
                    selected = currentDestination == dest,
                    onClick = { currentDestination = dest },
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Super-6 • ${currentDestination.label}") },
                    actions = {
                        IconButton(onClick = { viewModel.refreshAll() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                when (currentDestination) {
                    Super6Destination.DASHBOARD -> DashboardScreen(
                        state = state,
                        onRequestShizuku = viewModel::requestShizukuPermission,
                    )
                    Super6Destination.DEBLOATER -> DebloaterScreen(
                        state = state,
                        onSelectFilter = viewModel::selectTierFilter,
                        onTogglePackage = viewModel::togglePackageDisabled,
                        onZeroRiskClean = viewModel::applyZeroRiskSafeClean,
                        onRollbackBatch = viewModel::rollbackBatch,
                    )
                    Super6Destination.BATTERY -> BatteryScreen(
                        state = state,
                        onToggleSetting = viewModel::toggleBooleanSetting,
                        onRunArtCompile = viewModel::runArtSpeedProfileSample,
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    state: Super6UiState,
    onRequestShizuku: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PrivilegeStatusCard(state.privilegeState, onRequestShizuku)
        }

        item {
            val caps = state.capabilities
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Device & One UI Probe", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Model: ${caps?.model ?: "Probing…"} (${caps?.deviceCode ?: "-"})")
                    Text("OS: Android ${caps?.androidRelease ?: "?"} • One UI ${caps?.oneUiFormatted ?: "?"}")
                    Text("Battery Cap: ${caps?.batteryProtectionThreshold?.currentValue?.let { "$it%" } ?: "—"} • RAM Plus: ${caps?.ramPlusSizeMb?.currentValue?.let { if (it == "0") "OFF" else "${it} MB" } ?: "—"}")
                    Text("Refresh Rate (Inner/Cover): ${caps?.innerRefreshRateMode?.currentValue ?: "—"} / ${caps?.coverRefreshRateMode?.currentValue ?: "—"}")
                }
            }
        }

        item {
            val batt = state.battery
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Battery Health Snapshot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val powerStr = batt?.liveWattageW?.let { "%.2f W".format(it) } ?: "—"
                    Text("Charge: ${batt?.levelPercent?.let { "$it%" } ?: "—"} • Power: $powerStr • Temp: ${batt?.temperatureC?.let { "${it}°C" } ?: "—"}")
                    Text("ASOC Health: ${batt?.asocPercent?.let { "$it%" } ?: "Unavailable"} • Cycles: ${batt?.cycleCount?.let { "%.1f".format(it) } ?: "Unavailable"}")
                    batt?.firstUseDate?.let { date ->
                        Text("First Used: $date • Peak Recorded Temp: ${batt.maxRecordedTempC?.let { "${it}°C" } ?: "—"}")
                    }
                }
            }
        }

        item {
            val activeSnapshots = state.snapshots.count { !it.rolledBack }
            val disabledCount = state.packages.count { it.isDisabled }
            val safeRemaining = state.packages.count { it.entry.tier == SafetyTier.SAFE && it.isInstalled && !it.isDisabled }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Safety & Debloat Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Safe Bloat Still Active: $safeRemaining • Disabled Catalog Apps: $disabledCount")
                    Text("Reversible Snapshot Batches: $activeSnapshots")
                }
            }
        }
    }
}

@Composable
private fun PrivilegeStatusCard(
    privilegeState: PrivilegeState,
    onRequestShizuku: () -> Unit,
) {
    val (title, subtitle) = when (privilegeState) {
        PrivilegeState.ShizukuReady -> "Shizuku Connected (UID 2000)" to "Direct package & verified One UI 9 control active."
        PrivilegeState.ShizukuPermissionRequired -> "Shizuku Permission Needed" to "Tap below to authorize Super-6 in Shizuku."
        PrivilegeState.ShizukuNotRunning -> "Shizuku Not Running" to "Start Shizuku via Wireless Debugging after reboot; read-only fallbacks remain active."
        PrivilegeState.ShizukuNotInstalled -> "Shizuku Not Installed" to "Install Shizuku for UID 2000 control, or use guided One UI Settings deep links."
        is PrivilegeState.ReplayMode -> "Replay Mode Active" to privilegeState.fixtureLabel
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            if (privilegeState == PrivilegeState.ShizukuPermissionRequired) {
                Button(onClick = onRequestShizuku) {
                    Text("Authorize Shizuku")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebloaterScreen(
    state: Super6UiState,
    onSelectFilter: (SafetyTier?) -> Unit,
    onTogglePackage: (CatalogPackageUi) -> Unit,
    onZeroRiskClean: () -> Unit,
    onRollbackBatch: (Long) -> Unit,
) {
    val filtered = state.packages.filter { pkg ->
        state.selectedTierFilter == null || pkg.entry.tier == state.selectedTierFilter
    }
    val safeActiveCount = state.packages.count {
        it.entry.tier == SafetyTier.SAFE && it.isInstalled && !it.isDisabled
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (safeActiveCount > 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Zero-Risk Clean", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Disable all $safeActiveCount active SAFE bloat stubs in 1 reversible snapshot.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Button(onClick = onZeroRiskClean) {
                            Text("Clean ($safeActiveCount)")
                        }
                    }
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.selectedTierFilter == null,
                    onClick = { onSelectFilter(null) },
                    label = { Text("All (${state.packages.size})") },
                )
                SafetyTier.entries.forEach { tier ->
                    val count = state.packages.count { it.entry.tier == tier }
                    FilterChip(
                        selected = state.selectedTierFilter == tier,
                        onClick = { onSelectFilter(tier) },
                        label = { Text("${tier.name} ($count)") },
                    )
                }
            }
        }

        items(filtered, key = { it.entry.packageName }) { pkg ->
            val isProtected = pkg.entry.tier == SafetyTier.PROTECTED
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${pkg.entry.displayName}${if (pkg.isDisabled) " • Disabled" else ""}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("${pkg.entry.category} • ${pkg.entry.packageName}", style = MaterialTheme.typography.labelSmall)
                        }
                        if (isProtected) {
                            AssistChip(
                                onClick = {},
                                enabled = false,
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                label = { Text("Protected") },
                            )
                        } else {
                            OutlinedButton(onClick = { onTogglePackage(pkg) }) {
                                Text(if (pkg.isDisabled) "Enable" else "Disable")
                            }
                        }
                    }
                    Text(pkg.entry.description, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Impact: ${pkg.entry.impactIfRemoved}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        if (state.snapshots.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text("Rollback Ledger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(state.snapshots.take(10), key = { it.id }) { batch ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(batch.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                if (batch.rolledBack) "Rolled back • One UI ${batch.oneUiVersion}" else "Active snapshot • One UI ${batch.oneUiVersion}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        if (!batch.rolledBack) {
                            OutlinedButton(onClick = { onRollbackBatch(batch.id) }) {
                                Icon(Icons.Default.Restore, contentDescription = null)
                                Text(" Undo")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryScreen(
    state: Super6UiState,
    onToggleSetting: (SettingsNamespace, String, Boolean, String) -> Unit,
    onRunArtCompile: () -> Unit,
) {
    val batt = state.battery
    val caps = state.capabilities

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Fold 6 Battery Telemetry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val powerStr = batt?.liveWattageW?.let { "%.2f W (%.0f mA)".format(it, batt.currentNowMa ?: 0.0) } ?: "—"
                    Text("Level: ${batt?.levelPercent?.let { "$it%" } ?: "—"} (${if (batt?.isCharging == true) "Charging" else "Discharging"}) • ${batt?.chargeCounterMah?.let { "$it mAh" } ?: "—"}")
                    Text("Live Power: $powerStr")
                    Text("Voltage: ${batt?.voltageMv?.let { "$it mV" } ?: "—"} • Temp: ${batt?.temperatureC?.let { "${it}°C" } ?: "—"}")
                    Text("ASOC Health: ${batt?.asocPercent?.let { "$it%" } ?: "Unavailable"} • Cycles: ${batt?.cycleCount?.let { "%.1f".format(it) } ?: "Unavailable"}")
                    Text("First Used: ${batt?.firstUseDate ?: "—"} • Peak Recorded Temp: ${batt?.maxRecordedTempC?.let { "${it}°C" } ?: "—"}")
                }
            }
        }

        item {
            ProbedToggleCard(
                title = "Light Performance Profile",
                description = "Prioritizes battery life and lower thermals over peak benchmark clocks.",
                setting = caps?.lightPerformanceMode,
                onToggle = { enabled ->
                    onToggleSetting(
                        SettingsNamespace.GLOBAL,
                        OneUiCapabilityProber.KEY_LIGHT_PERFORMANCE,
                        enabled,
                        if (enabled) "Enable Light Performance Profile" else "Set Standard Performance Profile",
                    )
                },
            )
        }

        item {
            ProbedToggleCard(
                title = "Wi-Fi Background Scanning",
                description = "Allows apps to scan Wi-Fi even when Wi-Fi is off. Turning OFF reduces idle drain.",
                setting = caps?.wifiBackgroundScan,
                onToggle = { enabled ->
                    onToggleSetting(
                        SettingsNamespace.GLOBAL,
                        OneUiCapabilityProber.KEY_WIFI_SCAN_ALWAYS,
                        enabled,
                        if (enabled) "Enable Wi-Fi Background Scan" else "Disable Wi-Fi Background Scan",
                    )
                },
            )
        }

        item {
            ProbedToggleCard(
                title = "Bluetooth Background Scanning",
                description = "Allows apps to scan BLE beacons in background. Turning OFF saves standby battery.",
                setting = caps?.bleBackgroundScan,
                onToggle = { enabled ->
                    onToggleSetting(
                        SettingsNamespace.GLOBAL,
                        OneUiCapabilityProber.KEY_BLE_SCAN_ALWAYS,
                        enabled,
                        if (enabled) "Enable BLE Background Scan" else "Disable BLE Background Scan",
                    )
                },
            )
        }

        item {
            ProbedToggleCard(
                title = "Super Fast Charging",
                description = "Faster wired charging; keeping OFF lowers charging heat to protect long-term battery health.",
                setting = caps?.superFastCharging,
                onToggle = { enabled ->
                    onToggleSetting(
                        SettingsNamespace.SYSTEM,
                        OneUiCapabilityProber.KEY_SUPER_FAST_CHARGING,
                        enabled,
                        if (enabled) "Enable Super Fast Charging" else "Disable Super Fast Charging",
                    )
                },
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ART Speed-Profile Optimizer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Runs per-app 'cmd package compile -m speed-profile' with visible progress instead of opaque bg-dexopt-job.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    state.artProgressText?.let { progress ->
                        Text(progress, style = MaterialTheme.typography.labelMedium)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Button(
                        onClick = onRunArtCompile,
                        enabled = state.artProgressText == null,
                    ) {
                        Text("Run Speed-Profile Optimization")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbedToggleCard(
    title: String,
    description: String,
    setting: ProbedSetting?,
    onToggle: (Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall)
                Text(
                    if (setting?.isSupported == true) {
                        "Verified: ${setting.namespace.cliName}:${setting.key} = ${setting.currentValue}"
                    } else {
                        "Not supported on this One UI build"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Switch(
                checked = setting?.currentValue == "1",
                enabled = setting?.isSupported == true,
                onCheckedChange = onToggle,
            )
        }
    }
}
