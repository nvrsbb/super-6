#!/usr/bin/env bash
# Read-only Galaxy Z Fold 6 capability & fixture probe for Super-6.
# Modifies NOTHING on the device. Avoids personal data (accounts, contacts, Wi-Fi, serials, IMEI).

set -euo pipefail

SERIAL=""
OUT_DIR=""

usage() {
  cat <<'EOF'
Usage: ./scripts/probe_fold6.sh [--serial <adb_serial>] [--out <output_dir>]

Captures read-only Galaxy Z Fold 6 diagnostics (One UI version, dumpsys battery,
thermal/device_state, targeted power/performance settings keys, and system package lists)
to verify capabilities and generate ReplaySystemBridge test fixtures.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --serial|-s)
      SERIAL="${2:-}"
      shift 2
      ;;
    --out|-o)
      OUT_DIR="${2:-}"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

if ! command -v adb >/dev/null 2>&1; then
  echo "Error: 'adb' not found on PATH. Install Android platform-tools first." >&2
  exit 1
fi

ADB_CMD=(adb)
if [[ -n "$SERIAL" ]]; then
  ADB_CMD+=(-s "$SERIAL")
fi

# Verify a single authorized device is reachable
STATE="$("${ADB_CMD[@]}" get-state 2>/dev/null || true)"
if [[ "$STATE" != "device" ]]; then
  echo "Error: No ready ADB device found (state='${STATE:-none}')." >&2
  echo "Run 'adb devices' to verify USB/Wireless debugging authorization, or pass --serial <id>." >&2
  exit 1
fi

adb_sh() {
  "${ADB_CMD[@]}" shell "$@" </dev/null | tr -d '\r'
}

get_prop() {
  local val
  val="$(adb_sh getprop "$1" 2>/dev/null || true)"
  echo "${val:-<unset>}"
}

get_setting() {
  local ns="$1"
  local key="$2"
  local val
  val="$(adb_sh settings get "$ns" "$key" 2>/dev/null || true)"
  echo "${val:-<error>}"
}

MODEL="$(get_prop ro.product.model)"
DEVICE="$(get_prop ro.product.device)"
ANDROID_REL="$(get_prop ro.build.version.release)"
SDK_INT="$(get_prop ro.build.version.sdk)"
ONEUI_RAW="$(get_prop ro.build.version.oneui)"
SEM_INT="$(get_prop ro.build.version.sem)"
SEC_PATCH="$(get_prop ro.build.version.security_patch)"
CSC="$(get_prop ro.csc.sales_code)"
ABI="$(get_prop ro.product.cpu.abi)"

# Format ro.build.version.oneui (e.g. 60101 -> 6.1.1, 70000 -> 7.0.0)
format_oneui() {
  local raw="$1"
  if [[ "$raw" =~ ^[0-9]{5}$ ]]; then
    local major=$((10#${raw:0:1}))
    local minor=$((10#${raw:1:2}))
    local patch=$((10#${raw:3:2}))
    echo "${major}.${minor}.${patch}"
  else
    echo "$raw"
  fi
}

ONEUI_FMT="$(format_oneui "$ONEUI_RAW")"
SAFE_MODEL="$(echo "$MODEL" | tr ' /:' '___')"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"

if [[ -z "$OUT_DIR" ]]; then
  OUT_DIR="probe_output/${SAFE_MODEL}_oneui_${ONEUI_FMT}_${TIMESTAMP}"
fi
mkdir -p "$OUT_DIR"

echo "Probing device: ${MODEL} (${DEVICE}) | Android ${ANDROID_REL} (SDK ${SDK_INT}) | One UI ${ONEUI_FMT} (${ONEUI_RAW})"
echo "Writing read-only probe output to: ${OUT_DIR}"

# 1. Device Info
{
  echo "model=${MODEL}"
  echo "device=${DEVICE}"
  echo "android_release=${ANDROID_REL}"
  echo "sdk_int=${SDK_INT}"
  echo "oneui_raw=${ONEUI_RAW}"
  echo "oneui_formatted=${ONEUI_FMT}"
  echo "sem_int=${SEM_INT}"
  echo "security_patch=${SEC_PATCH}"
  echo "csc=${CSC}"
  echo "abi=${ABI}"
  echo "--- wm size ---"
  adb_sh wm size 2>/dev/null || true
  echo "--- wm density ---"
  adb_sh wm density 2>/dev/null || true
} > "${OUT_DIR}/device_info.txt"

# 2. Battery Dumpsys & Optional Sysfs
{
  adb_sh dumpsys battery 2>/dev/null || true
  echo ""
  echo "--- optional sysfs (may be unreadable without root) ---"
  printf "batt_cycle="
  adb_sh cat /sys/class/power_supply/battery/batt_cycle 2>/dev/null || echo "<unreadable>"
  printf "fg_asoc="
  adb_sh cat /sys/class/power_supply/battery/fg_asoc 2>/dev/null || echo "<unreadable>"
} > "${OUT_DIR}/dumpsys_battery.txt"

# 3. Thermal Service
adb_sh dumpsys thermalservice 2>/dev/null > "${OUT_DIR}/dumpsys_thermal.txt" || true

# 4. Device State (Folded / Half-Opened / Unfolded table)
adb_sh dumpsys device_state 2>/dev/null > "${OUT_DIR}/dumpsys_device_state.txt" || true

# 5. Memory Summary (aggregate only, no process private data)
{
  echo "--- /proc/meminfo (first 25 lines) ---"
  adb_sh head -n 25 /proc/meminfo 2>/dev/null || true
  echo ""
  echo "--- dumpsys meminfo (RAM summary) ---"
  adb_sh dumpsys meminfo 2>/dev/null | grep -E '^(Total RAM:| Free RAM:| Used RAM:| Lost RAM:|   ZRAM:)' || true
} > "${OUT_DIR}/memory_summary.txt"

# 6. Targeted Samsung / Android Settings Keys (read-only)
GLOBAL_KEYS=(
  sem_low_heat_mode
  protect_battery
  battery_protection_threshold
  ram_expand_size
  ram_expand_size_list
  adaptive_battery_management_enabled
  app_standby_enabled
  low_power
  adaptive_power_saving_setting
  sem_enhanced_cpu_responsiveness
  enhanced_processing
  wifi_scan_always_enabled
  ble_scan_always_enabled
)

SYSTEM_KEYS=(
  sem_performance_mode
  sem_perfomance_mode
  refresh_rate_mode
  refresh_rate_mode_cover
  screen_off_timeout
  adaptive_fast_charging
  super_fast_charging
  wireless_fast_charging
)

SECURE_KEYS=(
  refresh_rate_mode
  refresh_rate_mode_cover
)

{
  echo "=== TARGETED SETTINGS PROBE ==="
  echo "[global]"
  for k in "${GLOBAL_KEYS[@]}"; do
    printf "global:%s=%s\n" "$k" "$(get_setting global "$k")"
  done
  echo ""
  echo "[system]"
  for k in "${SYSTEM_KEYS[@]}"; do
    printf "system:%s=%s\n" "$k" "$(get_setting system "$k")"
  done
  echo ""
  echo "[secure]"
  for k in "${SECURE_KEYS[@]}"; do
    printf "secure:%s=%s\n" "$k" "$(get_setting secure "$k")"
  done

  echo ""
  echo "=== FILTERED POWER/PERF/FOLD KEY DISCOVERY (global) ==="
  adb_sh settings list global 2>/dev/null \
    | grep -iE '^(sem_.*(heat|perf|cpu|batt|power|ram|fold|sleep)|.*(protect_battery|battery_protect|ram_expand|refresh_rate|standby|adaptive_battery|low_power|fast_charging|super_fast))' \
    | grep -ivE '(token|secret|account|email|ssid|bssid|serial|imei|android_id)' \
    | sort || true

  echo ""
  echo "=== FILTERED POWER/PERF/FOLD KEY DISCOVERY (system) ==="
  adb_sh settings list system 2>/dev/null \
    | grep -iE '^(sem_.*(heat|perf|cpu|batt|power|ram|fold|sleep)|.*(protect_battery|battery_protect|ram_expand|refresh_rate|standby|adaptive_battery|low_power|fast_charging|super_fast|screen_off_timeout))' \
    | grep -ivE '(token|secret|account|email|ssid|bssid|serial|imei|android_id)' \
    | sort || true
} > "${OUT_DIR}/settings_probe.txt"

# 7. Package Lists (system & currently disabled)
adb_sh pm list packages -s 2>/dev/null | sed 's/^package://' | sort > "${OUT_DIR}/packages_system.txt" || true
adb_sh pm list packages -d 2>/dev/null | sed 's/^package://' | sort > "${OUT_DIR}/packages_disabled.txt" || true

# 8. Capability Checks (Shizuku, cmd package compile, appops, standby bucket)
{
  echo "=== Shizuku Presence ==="
  SHIZUKU_PKG="$(adb_sh pm path moe.shizuku.privileged.api 2>/dev/null || true)"
  if [[ -n "$SHIZUKU_PKG" ]]; then
    echo "shizuku_installed=true"
    adb_sh dumpsys package moe.shizuku.privileged.api 2>/dev/null | grep -E 'versionName=|versionCode=' | head -n 4 || true
  else
    echo "shizuku_installed=false"
  fi

  echo ""
  echo "=== Standby Bucket Read Check (com.android.settings) ==="
  adb_sh am get-standby-bucket com.android.settings 2>/dev/null || echo "<unavailable>"

  echo ""
  echo "=== AppOps Read Check (com.android.settings RUN_ANY_IN_BACKGROUND) ==="
  adb_sh appops get com.android.settings RUN_ANY_IN_BACKGROUND 2>/dev/null || echo "<unavailable>"

  echo ""
  echo "=== cmd package compile support ==="
  adb_sh cmd package compile 2>&1 | head -n 10 || true
} > "${OUT_DIR}/capabilities_check.txt"

# Print concise live summary
ASOC_LINE="$(grep -i 'mSavedBatteryAsoc' "${OUT_DIR}/dumpsys_battery.txt" | head -n 1 | sed 's/^[[:space:]]*//' || true)"
USAGE_LINE="$(grep -i 'mSavedBatteryUsage' "${OUT_DIR}/dumpsys_battery.txt" | head -n 1 | sed 's/^[[:space:]]*//' || true)"
LOW_HEAT="$(grep '^global:sem_low_heat_mode=' "${OUT_DIR}/settings_probe.txt" | cut -d= -f2- || true)"
PROTECT_BATT="$(grep '^global:protect_battery=' "${OUT_DIR}/settings_probe.txt" | cut -d= -f2- || true)"
BATT_THRESH="$(grep '^global:battery_protection_threshold=' "${OUT_DIR}/settings_probe.txt" | cut -d= -f2- || true)"
RAM_PLUS="$(grep '^global:ram_expand_size=' "${OUT_DIR}/settings_probe.txt" | cut -d= -f2- || true)"
SYS_PKG_COUNT="$(wc -l < "${OUT_DIR}/packages_system.txt" | tr -d ' ')"
DIS_PKG_COUNT="$(wc -l < "${OUT_DIR}/packages_disabled.txt" | tr -d ' ')"
SHIZUKU_STATE="$(grep '^shizuku_installed=' "${OUT_DIR}/capabilities_check.txt" | cut -d= -f2- || true)"

cat <<EOF

================ Super-6 Fold 6 Probe Summary ================
Device:                       ${MODEL} (${DEVICE}) / CSC: ${CSC}
OS:                           Android ${ANDROID_REL} (SDK ${SDK_INT}) / One UI ${ONEUI_FMT}
Shizuku Installed:            ${SHIZUKU_STATE:-unknown}
Battery ASOC (dumpsys):       ${ASOC_LINE:-<not found>}
Battery Usage/Cycles:         ${USAGE_LINE:-<not found>}
sem_low_heat_mode (Light):    ${LOW_HEAT:-<null>}
protect_battery:              ${PROTECT_BATT:-<null>}
battery_protection_threshold: ${BATT_THRESH:-<null>}
ram_expand_size (RAM Plus):   ${RAM_PLUS:-<null>}
System Packages:              ${SYS_PKG_COUNT} (${DIS_PKG_COUNT} currently disabled)
Saved To:                     ${OUT_DIR}
==============================================================
Next: Review files in '${OUT_DIR}', then copy sanitized outputs into 'fixtures/' (or paste the summary here).
EOF
