package com.super6.fold.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.super6.fold.core.data.catalog.SafetyTier
import com.super6.fold.core.data.parser.OneUiCapabilityProber
import com.super6.fold.core.data.parser.ProbedSetting
import com.super6.fold.core.shizuku.PrivilegeState
import com.super6.fold.core.shizuku.SettingsNamespace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.buildExportProfileJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.notifyMessage("Exported Super-6 JSON profile backup.")
            }.onFailure { err ->
                viewModel.notifyMessage("Export failed: ${err.message}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                viewModel.importProfileJson(raw)
            }
        }
    }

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
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isUnfolded = maxWidth >= 660.dp
            LaunchedEffect(isUnfolded) {
                viewModel.updatePosture(if (isUnfolded) "UNFOLDED" else "COVER")
            }

            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                "Super-6 • ${currentDestination.label}" +
                                    if (isUnfolded) " (Inner 7.6\")" else ""
                            )
                        },
                        actions = {
                            if (currentDestination == Super6Destination.DEBLOATER) {
                                IconButton(
                                    onClick = {
                                        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                        exportLauncher.launch("super6_profile_$stamp.json")
                                    }
                                ) {
                                    Icon(Icons.Default.Upload, contentDescription = "Export JSON Profile")
                                }
                                IconButton(
                                    onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = "Import JSON Profile")
                                }
                            }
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
                            isUnfolded = isUnfolded,
                            onRequestShizuku = viewModel::requestShizukuPermission,
                        )
                        Super6Destination.DEBLOATER -> DebloaterScreen(
                            state = state,
                            isUnfolded = isUnfolded,
                            onSelectFilter = viewModel::selectFilter,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSelectPackage = viewModel::selectPackage,
                            onTogglePackage = viewModel::togglePackageDisabled,
                            onRestrictBg = viewModel::restrictBackground,
                            onForceStop = viewModel::forceStop,
                            onZeroRiskClean = viewModel::applyZeroRiskSafeClean,
                            onRollbackBatch = viewModel::rollbackBatch,
                        )
                        Super6Destination.BATTERY -> BatteryScreen(
                            state = state,
                            isUnfolded = isUnfolded,
                            onToggleSetting = viewModel::toggleBooleanSetting,
                            onStartArtCompile = viewModel::startUserAppArtOptimization,
                            onCancelArtCompile = viewModel::cancelArtOptimization,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    state: Super6UiState,
    isUnfolded: Boolean,
    onRequestShizuku: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PrivilegeStatusCard(state.privilegeState, onRequestShizuku) }

        if (state.isChargingHot) {
            item { ThermalWarningCard(state.battery?.temperatureC ?: 0.0) }
        }

        if (isUnfolded) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        DeviceProbeCard(state)
                        RamOverviewCard(state)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BatterySummaryCard(state)
                        SafetyOverviewCard(state)
                    }
                }
            }
        } else {
            item { DeviceProbeCard(state) }
            item { BatterySummaryCard(state) }
            item { RamOverviewCard(state) }
            item { SafetyOverviewCard(state) }
        }
    }
}

@Composable
private fun ThermalWarningCard(tempC: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Column {
                Text(
                    "Charging Hot: ${"%.1f".format(tempC)}°C",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    "High heat while charging accelerates battery aging. Consider pausing fast charge or removing a thick case.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun DeviceProbeCard(state: Super6UiState) {
    val caps = state.capabilities
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Device & One UI Probe", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Model: ${caps?.model ?: "Probing…"} (${caps?.deviceCode ?: "-"}) • Posture: ${state.currentPosture}")
            Text("OS: Android ${caps?.androidRelease ?: "?"} • One UI ${caps?.oneUiFormatted ?: "?"}")
            Text("Battery Cap: ${caps?.batteryProtectionThreshold?.currentValue?.let { "$it%" } ?: "—"} • RAM Plus: ${caps?.ramPlusSizeMb?.currentValue?.let { if (it == "0") "OFF" else "$it MB" } ?: "—"}")
            Text("Refresh Rate (Inner / Cover): ${caps?.innerRefreshRateMode?.currentValue ?: "—"} / ${caps?.coverRefreshRateMode?.currentValue ?: "—"}")
        }
    }
}

@Composable
private fun BatterySummaryCard(state: Super6UiState) {
    val batt = state.battery
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Live Battery & Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val powerStr = batt?.liveWattageW?.let { "%.2f W".format(it) } ?: "—"
            Text("Charge: ${batt?.levelPercent?.let { "$it%" } ?: "—"} • Live: $powerStr • Temp: ${batt?.temperatureC?.let { "${"%.1f".format(it)}°C" } ?: "—"}")
            Text("ASOC Health: ${batt?.asocPercent?.let { "$it%" } ?: "Unavailable"} • Cycles: ${batt?.cycleCount?.let { "%.1f".format(it) } ?: "Unavailable"}")
            batt?.firstUseDate?.let { date ->
                Text("First Used: $date • Peak Temp: ${batt.maxRecordedTempC?.let { "${"%.1f".format(it)}°C" } ?: "—"}")
            }
        }
    }
}

@Composable
private fun RamOverviewCard(state: Super6UiState) {
    val mem = state.memory
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Memory, contentDescription = null)
                Text("Live Memory (dumpsys meminfo)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            val totalRam = mem?.totalRamMb
            val usedRam = mem?.usedRamMb
            if (totalRam != null && usedRam != null && totalRam > 0) {
                val ratio = (usedRam.toFloat() / totalRam.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
                Text("Used: $usedRam MB / $totalRam MB • Free: ${mem.freeRamMb ?: 0} MB • ZRAM: ${mem.zramUsedMb ?: 0} MB")
                val top3 = mem.topConsumers.take(3)
                if (top3.isNotEmpty()) {
                    Text(
                        "Top PSS: " + top3.joinToString(" • ") { "${it.packageName.substringAfterLast('.')} (${it.pssMb.toInt()} MB)" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            } else {
                Text("Tap Refresh with Shizuku active to inspect live RAM & per-app PSS.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SafetyOverviewCard(state: Super6UiState) {
    val activeSnapshots = state.snapshots.count { !it.rolledBack }
    val disabledCount = state.packages.count { it.isDisabled }
    val safeRemaining = state.packages.count { it.tier == SafetyTier.SAFE && it.isInstalled && !it.isDisabled }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("System Scanner & Rollback", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Scanned System Packages: ${state.packages.size} • User Apps: ${state.userPackageCount}")
            Text("Safe Bloat Active: $safeRemaining • Disabled System Apps: $disabledCount")
            Text("Active Reversible Snapshots: $activeSnapshots")
        }
    }
}

@Composable
private fun PrivilegeStatusCard(
    privilegeState: PrivilegeState,
    onRequestShizuku: () -> Unit,
) {
    val (title, subtitle) = when (privilegeState) {
        PrivilegeState.ShizukuReady -> "Shizuku Connected (UID 2000)" to "Full One UI 9.0 scanner, meminfo, ART optimizer & rollback active."
        PrivilegeState.ShizukuPermissionRequired -> "Shizuku Permission Needed" to "Tap below to authorize Super-6 in Shizuku."
        PrivilegeState.ShizukuNotRunning -> "Shizuku Not Running" to "Start Shizuku via Wireless Debugging after reboot; live BatteryManager remains active."
        PrivilegeState.ShizukuNotInstalled -> "Shizuku Not Installed" to "Install Shizuku for UID 2000 control."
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
    isUnfolded: Boolean,
    onSelectFilter: (DebloatFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectPackage: (String) -> Unit,
    onTogglePackage: (ScannedPackageUi) -> Unit,
    onRestrictBg: (ScannedPackageUi) -> Unit,
    onForceStop: (ScannedPackageUi) -> Unit,
    onZeroRiskClean: () -> Unit,
    onRollbackBatch: (Long) -> Unit,
) {
    val query = state.searchQuery.trim().lowercase()
    val filtered = remember(state.packages, state.selectedFilter, query) {
        val base = state.packages.filter { pkg ->
            val matchesQuery = query.isEmpty() ||
                pkg.packageName.lowercase().contains(query) ||
                pkg.displayName.lowercase().contains(query) ||
                pkg.category.lowercase().contains(query)
            if (!matchesQuery) return@filter false

            when (state.selectedFilter) {
                DebloatFilter.SAFE -> pkg.tier == SafetyTier.SAFE
                DebloatFilter.ADVANCED -> pkg.tier == SafetyTier.ADVANCED
                DebloatFilter.EXPERT -> pkg.tier == SafetyTier.EXPERT
                DebloatFilter.PROTECTED -> pkg.tier == SafetyTier.PROTECTED
                DebloatFilter.UNCLASSIFIED -> pkg.tier == null
                DebloatFilter.DISABLED -> pkg.isDisabled
                DebloatFilter.TOP_RAM -> (pkg.pssMb ?: 0.0) > 0.0
                DebloatFilter.ALL -> true
            }
        }
        if (state.selectedFilter == DebloatFilter.TOP_RAM) {
            base.sortedByDescending { it.pssMb ?: 0.0 }
        } else {
            base
        }
    }

    val safeActiveCount = state.packages.count {
        it.tier == SafetyTier.SAFE && it.isInstalled && !it.isDisabled
    }

    if (isUnfolded) {
        // True 2-pane Fold 6 Inner Screen List-Detail Layout
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    DebloatHeaderControls(
                        state = state,
                        safeActiveCount = safeActiveCount,
                        onSearchChange = onSearchChange,
                        onSelectFilter = onSelectFilter,
                        onZeroRiskClean = onZeroRiskClean,
                    )
                }
                items(filtered, key = { it.packageName }) { pkg ->
                    val selected = pkg.packageName == state.selectedPackageName
                    CompactPackageRowCard(
                        pkg = pkg,
                        selected = selected,
                        onClick = { onSelectPackage(pkg.packageName) },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val selectedPkg = state.packages.firstOrNull { it.packageName == state.selectedPackageName }
                if (selectedPkg != null) {
                    item {
                        PackageDetailInspectorCard(
                            pkg = selectedPkg,
                            onTogglePackage = onTogglePackage,
                            onRestrictBg = onRestrictBg,
                            onForceStop = onForceStop,
                        )
                    }
                }
                item {
                    RollbackLedgerSection(state, onRollbackBatch)
                }
            }
        }
    } else {
        // Cover Screen single-column layout
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                DebloatHeaderControls(
                    state = state,
                    safeActiveCount = safeActiveCount,
                    onSearchChange = onSearchChange,
                    onSelectFilter = onSelectFilter,
                    onZeroRiskClean = onZeroRiskClean,
                )
            }
            items(filtered, key = { it.packageName }) { pkg ->
                PackageDetailInspectorCard(
                    pkg = pkg,
                    onTogglePackage = onTogglePackage,
                    onRestrictBg = onRestrictBg,
                    onForceStop = onForceStop,
                )
            }
            item {
                Spacer(Modifier.height(8.dp))
                RollbackLedgerSection(state, onRollbackBatch)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebloatHeaderControls(
    state: Super6UiState,
    safeActiveCount: Int,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (DebloatFilter) -> Unit,
    onZeroRiskClean: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            },
            placeholder = { Text("Search ${state.packages.size} system packages…") },
        )

        if (safeActiveCount > 0) {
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
                            "Disable all $safeActiveCount active SAFE stubs in 1 reversible snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(onClick = onZeroRiskClean) {
                        Text("Clean ($safeActiveCount)")
                    }
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DebloatFilter.entries.forEach { filter ->
                FilterChip(
                    selected = state.selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                )
            }
        }
    }
}

@Composable
private fun CompactPackageRowCard(
    pkg: ScannedPackageUi,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${pkg.displayName}${if (pkg.isDisabled) " • Disabled" else ""}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(pkg.packageName, style = MaterialTheme.typography.labelSmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    pkg.tier?.name ?: "UNCLASSIFIED",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                pkg.pssMb?.let { mb ->
                    Text("${mb.toInt()} MB RAM", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackageDetailInspectorCard(
    pkg: ScannedPackageUi,
    onTogglePackage: (ScannedPackageUi) -> Unit,
    onRestrictBg: (ScannedPackageUi) -> Unit,
    onForceStop: (ScannedPackageUi) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${pkg.displayName}${if (pkg.isDisabled) " • Disabled" else ""}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("${pkg.category} • ${pkg.packageName}", style = MaterialTheme.typography.labelSmall)
                }
                pkg.pssMb?.let { mb ->
                    AssistChip(
                        onClick = {},
                        label = { Text("${mb.toInt()} MB") },
                    )
                }
            }
            Text(pkg.description, style = MaterialTheme.typography.bodySmall)
            Text(
                "Impact: ${pkg.impactIfRemoved}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            if (pkg.isProtected) {
                AssistChip(
                    onClick = {},
                    enabled = false,
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    label = { Text("Protected (Compile-time blocked)") },
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onTogglePackage(pkg) }) {
                        Text(if (pkg.isDisabled) "Enable" else "Disable")
                    }
                    OutlinedButton(onClick = { onRestrictBg(pkg) }) {
                        Text("Restrict BG")
                    }
                    if (pkg.pssMb != null) {
                        OutlinedButton(onClick = { onForceStop(pkg) }) {
                            Text("Force Stop")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RollbackLedgerSection(
    state: Super6UiState,
    onRollbackBatch: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rollback Ledger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (state.snapshots.isEmpty()) {
            Text("No snapshots recorded yet. Every change automatically logs a 1-tap Undo entry here.", style = MaterialTheme.typography.bodySmall)
        } else {
            state.snapshots.take(10).forEach { batch ->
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
    isUnfolded: Boolean,
    onToggleSetting: (SettingsNamespace, String, Boolean, String) -> Unit,
    onStartArtCompile: () -> Unit,
    onCancelArtCompile: () -> Unit,
) {
    if (isUnfolded) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isChargingHot) {
                    item { ThermalWarningCard(state.battery?.temperatureC ?: 0.0) }
                }
                item { BatteryTelemetryCard(state) }
                item { PostureDrainCard(state) }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { EfficiencyTogglesColumn(state, onToggleSetting) }
                item { ArtOptimizerCard(state, onStartArtCompile, onCancelArtCompile) }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isChargingHot) {
                item { ThermalWarningCard(state.battery?.temperatureC ?: 0.0) }
            }
            item { BatteryTelemetryCard(state) }
            item { PostureDrainCard(state) }
            item { EfficiencyTogglesColumn(state, onToggleSetting) }
            item { ArtOptimizerCard(state, onStartArtCompile, onCancelArtCompile) }
        }
    }
}

@Composable
private fun BatteryTelemetryCard(state: Super6UiState) {
    val batt = state.battery
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Live Fold 6 Battery Telemetry (3s auto-update)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val powerStr = batt?.liveWattageW?.let { "%.2f W (%.0f mA)".format(it, batt.currentNowMa ?: 0.0) } ?: "—"
            Text("Level: ${batt?.levelPercent?.let { "$it%" } ?: "—"} (${if (batt?.isCharging == true) "Charging" else "Discharging"}) • ${batt?.chargeCounterMah?.let { "$it mAh" } ?: "—"}")
            Text("Live Power: $powerStr")
            Text("Voltage: ${batt?.voltageMv?.let { "$it mV" } ?: "—"} • Temp: ${batt?.temperatureC?.let { "${"%.1f".format(it)}°C" } ?: "—"}")
            Text("ASOC Health: ${batt?.asocPercent?.let { "$it%" } ?: "Unavailable"} • Cycles: ${batt?.cycleCount?.let { "%.1f".format(it) } ?: "Unavailable"}")
            Text("First Used: ${batt?.firstUseDate ?: "—"} • Historical Peak Temp: ${batt?.maxRecordedTempC?.let { "${"%.1f".format(it)}°C" } ?: "—"}")
        }
    }
}

@Composable
private fun PostureDrainCard(state: Super6UiState) {
    val drain = state.drainSummary
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Cover vs. Unfolded Drain Logger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Cover Screen (6.3\"): ${drain.coverDrainPctPerHour?.let { "${"%.1f".format(it)} %/hr" } ?: "Collecting samples…"}")
            Text("Inner Screen (7.6\"): ${drain.unfoldedDrainPctPerHour?.let { "${"%.1f".format(it)} %/hr" } ?: "Collecting samples…"}")
            Text(
                "Logged Samples: ${drain.sampleCount} • Peak Logged Temp: ${drain.peakSessionTempC?.let { "${"%.1f".format(it)}°C" } ?: "—"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun EfficiencyTogglesColumn(
    state: Super6UiState,
    onToggleSetting: (SettingsNamespace, String, Boolean, String) -> Unit,
) {
    val caps = state.capabilities
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
}

@Composable
private fun ArtOptimizerCard(
    state: Super6UiState,
    onStartArtCompile: () -> Unit,
    onCancelArtCompile: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("User-App ART Speed-Profile Optimizer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Compiles your ${state.userPackageCount} installed user apps via 'cmd package compile -m speed-profile' with automatic thermal cutoff at 40.5°C.",
                style = MaterialTheme.typography.bodySmall,
            )
            state.artProgress?.let { progress ->
                val frac = (progress.completed.toFloat() / progress.total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                Text(
                    "Optimizing ${progress.completed}/${progress.total}: ${progress.currentPackage}",
                    style = MaterialTheme.typography.labelMedium,
                )
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = onCancelArtCompile) {
                    Text("Cancel Optimization")
                }
            } ?: Button(onClick = onStartArtCompile) {
                Text("Optimize All User Apps (${state.userPackageCount})")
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
