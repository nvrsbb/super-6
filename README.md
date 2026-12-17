# Super-6

A safe, reversible, foldable-native control center for the **Samsung Galaxy Z Fold 6 (`SM-F956*`)**, built with Kotlin, Jetpack Compose (Material 3 Adaptive), and **Shizuku** (`UID 2000` ADB shell privileges—no root required).

See [docs/blueprint.md](docs/blueprint.md) for the full v1 architecture, safety model, and phased roadmap.

## v1 Focus
* **Unified Dashboard** — Live wattage/temp, battery health (ASOC & cycle count), Shizuku status, and rollback summary.
* **Smart Debloater & Rollback Ledger** — Curated Fold 6 package ruleset, compile-time `ProtectedPackages` guardrails, default `pm disable-user`, pre-action Room snapshots, and 1-tap undo.
* **Battery & Efficiency Hub** — Cover vs. Inner screen-on drain comparison, ASOC/cycle history, One UI–probed efficiency toggles, and per-app ART compilation (`speed-profile`) with progress tracking.

---

## Phase 0: Probe Your Galaxy Z Fold 6 First

Before writing parsers or UI toggles, capture a **100% read-only** snapshot of your Fold 6's exact One UI version, `dumpsys battery` fields, supported `settings` keys, and installed system packages.

This probe:
* **Modifies nothing** on your phone (strictly read-only `getprop`, `dumpsys`, `settings get`, `pm list`).
* Avoids personal data (no accounts, contacts, SMS, Wi-Fi passwords, serial numbers, or IMEI).
* Outputs clean text files you can use directly as test fixtures for `:core:shizuku`'s `ReplaySystemBridge`.

### Prerequisites
1. Enable **Developer Options** and **USB Debugging** (or Wireless Debugging) on your Galaxy Z Fold 6.
2. Connect your phone and confirm `adb devices` lists it as `device`.

### Run the Probe

**macOS / Linux:**
```bash
./scripts/probe_fold6.sh
```

**Windows (PowerShell):**
```powershell
.\scripts\probe_fold6.ps1
```

Optional: pass a custom ADB device serial or output directory:
```bash
./scripts/probe_fold6.sh --serial <device_id> --out probe_output/my_fold6
```

The script prints a live capability summary in your terminal and writes raw outputs to `probe_output/<model>_oneui_<version>_<timestamp>/` (gitignored by default so raw dumps are never committed accidentally). Once reviewed, sanitized files can be copied into `fixtures/` to drive unit tests and emulator development.

---

## Build & Test

Requires JDK 17+ (tested on JDK 21) and Android SDK 35.

```bash
# Run unit tests (safety guardrails, parsers, One UI capability prober, rollback ledger)
./gradlew testDebugUnitTest

# Build debug APK (auto-uses ReplaySystemBridge on emulators without Shizuku)
./gradlew assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

