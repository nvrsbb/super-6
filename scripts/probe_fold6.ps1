<#
.SYNOPSIS
    Read-only Galaxy Z Fold 6 capability & fixture probe for Super-6.
.DESCRIPTION
    Modifies NOTHING on the device. Avoids personal data (accounts, contacts, Wi-Fi, serials, IMEI).
    Captures One UI version, dumpsys battery, thermal/device_state, targeted settings keys, and
    system package lists into probe_output/ for verification and ReplaySystemBridge fixtures.
.EXAMPLE
    .\scripts\probe_fold6.ps1
    .\scripts\probe_fold6.ps1 -Serial R5CX123456A -OutDir probe_output\my_fold6
#>

param(
    [string]$Serial = "",
    [string]$OutDir = ""
)

$ErrorActionPreference = "Stop"

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Error "'adb' not found on PATH. Install Android platform-tools first."
    exit 1
}

$adbBase = @()
if ($Serial -ne "") {
    $adbBase += @("-s", $Serial)
}

function Invoke-AdbShell {
    param([string]$Cmd)
    $out = & adb @adbBase shell $Cmd 2>$null
    if ($null -eq $out) { return "" }
    return ($out -join "`n").Replace("`r", "")
}

$state = (& adb @adbBase get-state 2>$null)
if ($state -ne "device") {
    Write-Error "No ready ADB device found (state='$state'). Run 'adb devices' to check authorization, or pass -Serial."
    exit 1
}

function Get-Prop {
    param([string]$Name)
    $val = (Invoke-AdbShell "getprop $Name").Trim()
    if ([string]::IsNullOrEmpty($val)) { return "<unset>" }
    return $val
}

function Get-Setting {
    param([string]$Namespace, [string]$Key)
    $val = (Invoke-AdbShell "settings get $Namespace $Key").Trim()
    if ([string]::IsNullOrEmpty($val)) { return "<error>" }
    return $val
}

function Format-OneUi {
    param([string]$Raw)
    if ($Raw -match '^\d{5}$') {
        $major = [int]$Raw.Substring(0, 1)
        $minor = [int]$Raw.Substring(1, 2)
        $patch = [int]$Raw.Substring(3, 2)
        return "$major.$minor.$patch"
    }
    return $Raw
}

$model = Get-Prop "ro.product.model"
$device = Get-Prop "ro.product.device"
$androidRel = Get-Prop "ro.build.version.release"
$sdkInt = Get-Prop "ro.build.version.sdk"
$oneUiRaw = Get-Prop "ro.build.version.oneui"
$oneUiFmt = Format-OneUi $oneUiRaw
$semInt = Get-Prop "ro.build.version.sem"
$secPatch = Get-Prop "ro.build.version.security_patch"
$csc = Get-Prop "ro.csc.sales_code"
$abi = Get-Prop "ro.product.cpu.abi"

$safeModel = $model -replace '[ /:]', '_'
$timestamp = Get-Date -Format "yyyyMMdd_HHmmss"

if ($OutDir -eq "") {
    $OutDir = Join-Path "probe_output" "${safeModel}_oneui_${oneUiFmt}_${timestamp}"
}
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

Write-Host "Probing device: $model ($device) | Android $androidRel (SDK $sdkInt) | One UI $oneUiFmt ($oneUiRaw)"
Write-Host "Writing read-only probe output to: $OutDir"

# 1. Device Info
$deviceInfo = @(
    "model=$model"
    "device=$device"
    "android_release=$androidRel"
    "sdk_int=$sdkInt"
    "oneui_raw=$oneUiRaw"
    "oneui_formatted=$oneUiFmt"
    "sem_int=$semInt"
    "security_patch=$secPatch"
    "csc=$csc"
    "abi=$abi"
    "--- wm size ---"
    (Invoke-AdbShell "wm size")
    "--- wm density ---"
    (Invoke-AdbShell "wm density")
)
$deviceInfo -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "device_info.txt")

# 2. Battery Dumpsys & Optional Sysfs
$battDump = Invoke-AdbShell "dumpsys battery"
$battCycle = (Invoke-AdbShell "cat /sys/class/power_supply/battery/batt_cycle").Trim()
if ($battCycle -eq "") { $battCycle = "<unreadable>" }
$fgAsoc = (Invoke-AdbShell "cat /sys/class/power_supply/battery/fg_asoc").Trim()
if ($fgAsoc -eq "") { $fgAsoc = "<unreadable>" }

@(
    $battDump
    ""
    "--- optional sysfs (may be unreadable without root) ---"
    "batt_cycle=$battCycle"
    "fg_asoc=$fgAsoc"
) -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "dumpsys_battery.txt")

# 3. Thermal Service
(Invoke-AdbShell "dumpsys thermalservice") | Set-Content -Encoding UTF8 (Join-Path $OutDir "dumpsys_thermal.txt")

# 4. Device State
(Invoke-AdbShell "dumpsys device_state") | Set-Content -Encoding UTF8 (Join-Path $OutDir "dumpsys_device_state.txt")

# 5. Memory Summary
$procMem = Invoke-AdbShell "head -n 25 /proc/meminfo"
$memSummary = (Invoke-AdbShell "dumpsys meminfo") -split "`n" | Where-Object { $_ -match '^(Total RAM:| Free RAM:| Used RAM:| Lost RAM:|   ZRAM:)' }
@(
    "--- /proc/meminfo (first 25 lines) ---"
    $procMem
    ""
    "--- dumpsys meminfo (RAM summary) ---"
    ($memSummary -join "`n")
) -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "memory_summary.txt")

# 6. Targeted Settings Keys
$globalKeys = @(
    "sem_low_heat_mode", "protect_battery", "battery_protection_threshold",
    "ram_expand_size", "ram_expand_size_list", "adaptive_battery_management_enabled",
    "app_standby_enabled", "low_power", "adaptive_power_saving_setting",
    "sem_enhanced_cpu_responsiveness", "enhanced_processing",
    "wifi_scan_always_enabled", "ble_scan_always_enabled"
)
$systemKeys = @(
    "sem_performance_mode", "sem_perfomance_mode", "refresh_rate_mode",
    "refresh_rate_mode_cover", "screen_off_timeout", "adaptive_fast_charging",
    "super_fast_charging", "wireless_fast_charging"
)
$secureKeys = @("refresh_rate_mode", "refresh_rate_mode_cover")

$settingsLines = New-Object System.Collections.Generic.List[string]
$settingsLines.Add("=== TARGETED SETTINGS PROBE ===")
$settingsLines.Add("[global]")
$globalVals = @{}
foreach ($k in $globalKeys) {
    $v = Get-Setting "global" $k
    $globalVals[$k] = $v
    $settingsLines.Add("global:$k=$v")
}
$settingsLines.Add("")
$settingsLines.Add("[system]")
foreach ($k in $systemKeys) {
    $settingsLines.Add("system:$k=$(Get-Setting 'system' $k)")
}
$settingsLines.Add("")
$settingsLines.Add("[secure]")
foreach ($k in $secureKeys) {
    $settingsLines.Add("secure:$k=$(Get-Setting 'secure' $k)")
}

$includeRegex = '^(sem_.*(heat|perf|cpu|batt|power|ram|fold|sleep)|.*(protect_battery|battery_protect|ram_expand|refresh_rate|standby|adaptive_battery|low_power|fast_charging|super_fast|screen_off_timeout))'
$excludeRegex = '(token|secret|account|email|ssid|bssid|serial|imei|android_id)'

$settingsLines.Add("")
$settingsLines.Add("=== FILTERED POWER/PERF/FOLD KEY DISCOVERY (global) ===")
((Invoke-AdbShell "settings list global") -split "`n" | Where-Object { $_ -match $includeRegex -and $_ -notmatch $excludeRegex } | Sort-Object) | ForEach-Object { $settingsLines.Add($_) }

$settingsLines.Add("")
$settingsLines.Add("=== FILTERED POWER/PERF/FOLD KEY DISCOVERY (system) ===")
((Invoke-AdbShell "settings list system") -split "`n" | Where-Object { $_ -match $includeRegex -and $_ -notmatch $excludeRegex } | Sort-Object) | ForEach-Object { $settingsLines.Add($_) }

$settingsLines -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "settings_probe.txt")

# 7. Package Lists
$sysPkgs = (Invoke-AdbShell "pm list packages -s") -split "`n" | Where-Object { $_ -ne "" } | ForEach-Object { $_ -replace '^package:', '' } | Sort-Object
$disPkgs = (Invoke-AdbShell "pm list packages -d") -split "`n" | Where-Object { $_ -ne "" } | ForEach-Object { $_ -replace '^package:', '' } | Sort-Object
$sysPkgs -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "packages_system.txt")
$disPkgs -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "packages_disabled.txt")

# 8. Capabilities Check
$shizukuPath = (Invoke-AdbShell "pm path moe.shizuku.privileged.api").Trim()
$shizukuInstalled = if ($shizukuPath -ne "") { "true" } else { "false" }
$shizukuVer = ""
if ($shizukuInstalled -eq "true") {
    $shizukuVer = ((Invoke-AdbShell "dumpsys package moe.shizuku.privileged.api") -split "`n" | Where-Object { $_ -match 'versionName=|versionCode=' } | Select-Object -First 4) -join "`n"
}

$standbyCheck = (Invoke-AdbShell "am get-standby-bucket com.android.settings").Trim()
$appOpsCheck = (Invoke-AdbShell "appops get com.android.settings RUN_ANY_IN_BACKGROUND").Trim()
$compileHelp = ((& adb @adbBase shell "cmd package compile" 2>&1) | Select-Object -First 10) -join "`n"

@(
    "=== Shizuku Presence ==="
    "shizuku_installed=$shizukuInstalled"
    $shizukuVer
    ""
    "=== Standby Bucket Read Check (com.android.settings) ==="
    $standbyCheck
    ""
    "=== AppOps Read Check (com.android.settings RUN_ANY_IN_BACKGROUND) ==="
    $appOpsCheck
    ""
    "=== cmd package compile support ==="
    $compileHelp
) -join "`n" | Set-Content -Encoding UTF8 (Join-Path $OutDir "capabilities_check.txt")

$asocLine = (($battDump -split "`n") | Where-Object { $_ -match 'mSavedBatteryAsoc' } | Select-Object -First 1)
$usageLine = (($battDump -split "`n") | Where-Object { $_ -match 'mSavedBatteryUsage' } | Select-Object -First 1)
if (-not $asocLine) { $asocLine = "<not found>" } else { $asocLine = $asocLine.Trim() }
if (-not $usageLine) { $usageLine = "<not found>" } else { $usageLine = $usageLine.Trim() }

Write-Host ""
Write-Host "================ Super-6 Fold 6 Probe Summary ================"
Write-Host "Device:                       $model ($device) / CSC: $csc"
Write-Host "OS:                           Android $androidRel (SDK $sdkInt) / One UI $oneUiFmt"
Write-Host "Shizuku Installed:            $shizukuInstalled"
Write-Host "Battery ASOC (dumpsys):       $asocLine"
Write-Host "Battery Usage/Cycles:         $usageLine"
Write-Host "sem_low_heat_mode (Light):    $($globalVals['sem_low_heat_mode'])"
Write-Host "protect_battery:              $($globalVals['protect_battery'])"
Write-Host "battery_protection_threshold: $($globalVals['battery_protection_threshold'])"
Write-Host "ram_expand_size (RAM Plus):   $($globalVals['ram_expand_size'])"
Write-Host "System Packages:              $($sysPkgs.Count) ($($disPkgs.Count) currently disabled)"
Write-Host "Saved To:                     $OutDir"
Write-Host "=============================================================="
Write-Host "Next: Review files in '$OutDir', then copy sanitized outputs into 'fixtures/' (or paste the summary here)."
