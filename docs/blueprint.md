# Super-6 — Galaxy Z Fold 6 Control Center (v1 Architecture & MVP Blueprint)

> **Target Device:** Samsung Galaxy Z Fold 6 (`SM-F956*`, Android 14–16 / One UI 6.1.1–8.x)  
> **Platform:** Native Android (Kotlin + Jetpack Compose + Material 3 Adaptive)  
> **Privilege Engine:** Shizuku (`UID 2000` ADB shell via AIDL `UserService`) with graceful non-Shizuku fallback  
> **Distribution:** Direct APK via GitHub Releases / Obtainium / F-Droid first (avoids Play Store `QUERY_ALL_PACKAGES` & shell-tool rejections)

---

## 1. Product Vision & Scope Discipline

Super-6 unifies the highest-value power-user controls for the Galaxy Z Fold 6 into a single **safe, reversible, foldable-native** app—replacing fragmented ADB scripts, debloaters, and battery/health checkers without duplicating what Samsung One UI already does well.

### v1 Scope (3 Focused Screens)
1. **Dashboard** — Live Fold 6 status overview: Shizuku connection health, real-time charging/discharging wattage & temperature, battery ASOC & cycle count, Cover vs. Inner screen drain summary, and active rollback snapshot count.
2. **Smart Debloater & Rollback Ledger** — Curated Fold 6 package ruleset (`Safe`, `Advanced`, `Protected`), default `pm disable-user --user 0` (with opt-in `pm uninstall -k --user 0`), targeted background restriction (`appops`), pre-action Room snapshots, 1-tap restore, and JSON profile export/import.
3. **Battery & Efficiency Hub** — Real-time power telemetry (`W = V × I`), thermal headroom, Cover vs. Unfolded screen-on drain comparison, ASOC & cycle trend history, One UI–probed efficiency toggles (Light Performance Profile, Battery Protection), and per-app ART compilation (`cmd package compile -m speed-profile <pkg>`) with live progress tracking.

### Deferred to v2
* **Hardware & Foldable Health Check:** Hinge angle smoothness test, dual-display uniformity/burn-in/touch-grid tests, S Pen Fold Edition pressure/tilt/crease digitizer test, audio/sensor sweep, exportable Health Scorecard.
* **RAM & Process Inspector:** `dumpsys meminfo` & `procstats` PSS breakdown, runaway background service detection, and RAM Plus advisor (`ram_expand_size`).

### Explicit Non-Goals
* **No rebuilding Samsung Modes & Routines:** One UI's native Modes & Routines already handles folded/unfolded triggers (brightness, timeout, Light profile) at OS level with zero battery overhead. Super-6 will not run a competing background posture-rule daemon.
* **No fake "RAM Booster" / task killer:** Killing healthy cached Android apps worsens battery and launch latency. Only targeted hygiene on genuine offenders is supported.
* **No continuous background sensor polling:** Fold telemetry is event-driven or sampled conservatively so the optimizer never becomes a battery drain itself.

---

## 2. System Architecture

```mermaid
flowchart TD
    UI["Adaptive Compose UI (:app)\nCover 6.3in (Compact) | Inner 7.6in (2-Pane List-Detail)"]
    VM["Feature ViewModels (MVI / Unidirectional StateFlow)"]

    subgraph Data[":core:data — Domain, Safety & Persistence"]
        CAP["One UI Capability Prober\nValidates keys & dumpsys format per One UI build"]
        PROT["Compile-Time ProtectedPackages Guard\nHardcoded Kotlin blocklist (unbypassable)"]
        SNAP["Snapshot & Rollback Ledger (Room DB)\nStores exact pre-edit state (null vs value / pkg state)"]
        CAT["Fold 6 Debloat Catalog (JSON + Metadata)"]
    end

    subgraph Bridge[":core:shizuku — Privilege Abstraction"]
        IFACE["SystemBridge Interface"]
        REAL["ShizukuUserServiceBridge (AIDL UID 2000)"]
        FAKE["ReplaySystemBridge (Recorded Fold 6 Fixtures)"]
        FALLBACK["Standard/DeepLink Fallback (No Shizuku)"]
    end

    UI --> VM
    VM --> Data
    Data --> Bridge
    REAL --> SYS["Android Framework (pm, am, appops, settings, cmd, dumpsys)"]
```

### Core Architectural Principles

1. **Lean 3-Module Gradle Layout (Split Only When Needed):**
   ```text
   super-6/
   ├── app/                  # Compose UI, Material 3 Adaptive navigation, feature packages
   ├── core/
   │   ├── shizuku/          # SystemBridge interface, AIDL UserService, ReplaySystemBridge
   │   └── data/             # Room DB (snapshots, telemetry), DataStore, Capability Prober, ProtectedPackages
   ├── docs/                 # Blueprint and One UI research notes
   ├── fixtures/             # Sanitized real Fold 6 probe dumps for parser & UI testing
   └── scripts/              # Read-only ADB probe scripts for physical Fold 6 verification
   ```
2. **Fixture-Driven Development (`ReplaySystemBridge`):** Real `dumpsys` and `settings` outputs captured from a physical Fold 6 via `scripts/probe_fold6.sh` power a fake `SystemBridge` implementation. Parsers, safety rules, rollback logic, and adaptive Compose UI can be developed and tested in unit tests and emulators without needing the phone constantly tethered.
3. **Compile-Time Safety Guardrails:** Critical Fold 6 packages (One UI Home, SystemUI, Knox, Continuity/Cover Screen services, MultiWindow, Telephony, Settings) are hardcoded in Kotlin (`ProtectedPackages`), independent of the JSON catalog. Even a corrupted or user-edited JSON profile cannot disable protected system packages.
4. **Never Blindly Mutate Settings Keys:** Samsung frequently renames or restricts `settings` keys across One UI 6.1.1, 7, and 8.x. Before any write, the Capability Prober reads the current value and validates support—never writing `0` to a `null`/missing key. Every write records its exact prior state (`null` vs. previous string) in the Room Rollback Ledger so restoration can `settings delete` when a key originally did not exist.
5. **Graceful Degradation Without Shizuku:** Every feature checks runtime privilege state. When Shizuku is inactive (e.g., right after reboot), read-only telemetry (`BatteryManager`, `PowerManager.getThermalHeadroom()`, `UsageStatsManager`) and 1-tap One UI Settings deep links continue working cleanly alongside a guided Shizuku restart checklist.

---

## 3. Privilege & Capability Matrix (v1)

| Capability | Privilege Tier | Verified Mechanism | Fallback When Shizuku Is Off |
| :--- | :--- | :--- | :--- |
| **Package Debloat / Restore** | Shizuku (`UID 2000`) | Default: `pm disable-user --user 0` / `pm enable`. Advanced opt-in: `pm uninstall -k --user 0` / `pm install-existing` | Curated safety catalog + App Info deep link + exportable ADB script |
| **Background Restriction** | Shizuku (`UID 2000`) | `appops set <pkg> RUN_ANY_IN_BACKGROUND ignore` (Note: Samsung Device Care / Mars manages its own Deep Sleep list separately from AOSP standby buckets; verified via probe) | Deep link to One UI *Background usage limits* |
| **ART App Optimization** | Shizuku (`UID 2000`) | Iterated `cmd package compile -m speed-profile <pkg>` with live per-app progress & thermal guard (preferred over opaque `bg-dexopt-job`) | Shortcut / guidance to Good Guardians App Booster |
| **Battery Health (ASOC) & Cycles** | Shizuku (`UID 2000`) | Parse probed `dumpsys battery` fields (`mSavedBatteryAsoc`, `mSavedBatteryUsage / 100`, plus One UI 7/8 equivalents discovered via probe) | `BatteryManager` live session estimator + Settings Battery Info deep link |
| **Live Wattage, Temp & Headroom** | Standard + `UsageStats` | `BatteryManager` (`CURRENT_NOW`, `VOLTAGE`, `TEMPERATURE`) + `PowerManager.getThermalHeadroom()` + Cover/Inner window posture split | Works natively |
| **Efficiency Toggles (Light Mode / Charge Cap)** | Shizuku (`UID 2000`) | Probed `settings` keys (`sem_low_heat_mode`, `protect_battery` / charge limit keys validated per One UI build) | Direct Intent to One UI *Device care* / *Battery protection* |

---

## 4. Safety & Rollback Data Model

Every privileged mutation executes through a single transactional pipeline:

1. **Guard Check:** Reject if package is in `ProtectedPackages` or if key failed Capability Probe.
2. **Pre-Action Snapshot:** Read and persist exact current state in Room:
   * `SnapshotBatch` (`id`, `timestamp`, `label`, `oneUiVersion`)
   * `PackageSnapshot` (`batchId`, `packageName`, `priorState`: `ENABLED` | `DISABLED_USER` | `UNINSTALLED_USER`, `appliedAction`)
   * `SettingSnapshot` (`batchId`, `namespace`: `GLOBAL` | `SECURE` | `SYSTEM`, `key`, `priorValue: String?`, `appliedValue: String?`)
3. **Execute:** Run via `SystemBridge` (AIDL `UserService`).
4. **Verify:** Re-read state and mark entry `VERIFIED` or `FAILED`.
5. **1-Tap Rollback:** Replays reverse operations in reverse chronological order (`pm enable`, `pm install-existing`, `settings put`, or `settings delete` when `priorValue == null`).

---

## 5. Phased Execution Plan

### Phase 0 — Hardware Probe & Foundation (Current Phase)
- [x] Finalize tightened v1 blueprint & repo setup.
- [x] Provide read-only Fold 6 ADB probe scripts (`scripts/probe_fold6.sh` & `scripts/probe_fold6.ps1`).
- [ ] Run probe on physical Galaxy Z Fold 6 and commit sanitized fixture under `fixtures/`.
- [x] Scaffold 3-module Android project (`:app`, `:core:shizuku`, `:core:data`) with Kotlin 2.x, Compose Material 3 Adaptive, Hilt, Room, and `ReplaySystemBridge`.

### Phase 1 — Core Safety & Debloater MVP
- [ ] Implement `ShizukuUserService` (AIDL) + connection/permission state monitor.
- [ ] Implement `ProtectedPackages` compile-time blocklist + Room Snapshot/Rollback Ledger.
- [ ] Curate initial `fold6_debloat_catalog.json` verified against actual Fold 6 system package list.
- [ ] Build adaptive Debloater UI (Cover single-pane + Inner 2-pane List-Detail) with 1-tap restore & JSON profile backup.

### Phase 2 — Battery & Efficiency Hub + Dashboard
- [ ] Implement `dumpsys battery` & thermal parsers with fixture-backed unit tests.
- [ ] Build live telemetry collector (wattage, temp, thermal headroom, Cover vs. Inner screen-on drain split).
- [ ] Build One UI Capability Prober + probed toggles (Light Performance Profile, Battery Protection) with Settings Intent fallbacks.
- [ ] Build per-app ART optimizer (`compile -m speed-profile`) with progress & thermal safety cutoff.
- [ ] Build Unified Dashboard and harden Shizuku-disconnected UX.

### Phase 3 — Release Hardening (v1.0)
- [ ] End-to-end rollback & reboot-recovery verification on physical Fold 6.
- [ ] Signed release APK build, GitHub Releases workflow, Obtainium config, and Shizuku Wireless Debugging onboarding guide.
- [ ] Evaluate v2 backlog (Hardware/Hinge/S Pen Diagnostics + RAM/PSS Inspector).

---

## 6. Key Risks & Mitigations

| Risk | Mitigation |
| :--- | :--- |
| **Accidental removal of critical Fold 6 package** | Compile-time `ProtectedPackages` blocklist in Kotlin + default `disable-user` (not `uninstall`) + mandatory pre-action Room snapshot |
| **One UI 7/8 renames or locks `settings` / `dumpsys` fields** | Phase 0 physical probe + runtime Capability Prober that verifies before mutating and falls back to exact One UI Settings Intents |
| **Samsung Device Care overrides AOSP standby buckets** | Verify persistence via physical probe; pair `appops` with explicit guidance/deep link to Samsung's native Deep Sleep when needed |
| **Shizuku stops after device reboot** | Graceful runtime detection on launch; standard telemetry and deep links remain active with a 1-tap guided Shizuku restart flow |
| **App itself drains battery** | No continuous background hinge polling or persistent wake locks; event-driven foreground telemetry + coarse WorkManager sampling only |
