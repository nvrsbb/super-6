package com.super6.fold.core.data.parser

import com.super6.fold.core.shizuku.SettingsNamespace
import com.super6.fold.core.shizuku.SystemBridge

data class ProbedSetting(
    val namespace: SettingsNamespace,
    val key: String,
    val currentValue: String?,
) {
    /**
     * Never blindly write `0` to a `null` Samsung settings key; only keys verified as
     * present on this One UI build are marked supported for direct mutation.
     */
    val isSupported: Boolean get() = currentValue != null
}

data class DeviceCapabilities(
    val model: String,
    val deviceCode: String,
    val androidRelease: String,
    val sdkInt: Int?,
    val oneUiRaw: String,
    val oneUiFormatted: String,
    val lightPerformanceMode: ProbedSetting,
    val batteryProtection: ProbedSetting,
    val batteryProtectionThreshold: ProbedSetting,
    val ramPlusSizeMb: ProbedSetting,
    val wifiBackgroundScan: ProbedSetting,
    val bleBackgroundScan: ProbedSetting,
    val superFastCharging: ProbedSetting,
    val innerRefreshRateMode: ProbedSetting,
    val coverRefreshRateMode: ProbedSetting,
)

class OneUiCapabilityProber(
    private val bridge: SystemBridge,
) {
    suspend fun probe(): DeviceCapabilities {
        val model = bridge.getProp("ro.product.model") ?: "Unknown"
        val deviceCode = bridge.getProp("ro.product.device") ?: "unknown"
        val androidRelease = bridge.getProp("ro.build.version.release") ?: "?"
        val sdkInt = bridge.getProp("ro.build.version.sdk")?.toIntOrNull()
        val oneUiRaw = bridge.getProp("ro.build.version.oneui") ?: "unknown"

        return DeviceCapabilities(
            model = model,
            deviceCode = deviceCode,
            androidRelease = androidRelease,
            sdkInt = sdkInt,
            oneUiRaw = oneUiRaw,
            oneUiFormatted = formatOneUiVersion(oneUiRaw),
            lightPerformanceMode = probeKey(SettingsNamespace.GLOBAL, KEY_LIGHT_PERFORMANCE),
            batteryProtection = probeKey(SettingsNamespace.GLOBAL, KEY_PROTECT_BATTERY),
            batteryProtectionThreshold = probeKey(SettingsNamespace.GLOBAL, KEY_BATTERY_THRESHOLD),
            ramPlusSizeMb = probeKey(SettingsNamespace.GLOBAL, KEY_RAM_EXPAND_SIZE),
            wifiBackgroundScan = probeKey(SettingsNamespace.GLOBAL, KEY_WIFI_SCAN_ALWAYS),
            bleBackgroundScan = probeKey(SettingsNamespace.GLOBAL, KEY_BLE_SCAN_ALWAYS),
            superFastCharging = probeKey(SettingsNamespace.SYSTEM, KEY_SUPER_FAST_CHARGING),
            innerRefreshRateMode = probeKey(SettingsNamespace.SECURE, KEY_REFRESH_RATE_MODE),
            coverRefreshRateMode = probeKey(SettingsNamespace.SECURE, KEY_REFRESH_RATE_MODE_COVER),
        )
    }

    private suspend fun probeKey(namespace: SettingsNamespace, key: String): ProbedSetting {
        return ProbedSetting(
            namespace = namespace,
            key = key,
            currentValue = bridge.getSetting(namespace, key),
        )
    }

    companion object {
        const val KEY_LIGHT_PERFORMANCE = "sem_low_heat_mode"
        const val KEY_PROTECT_BATTERY = "protect_battery"
        const val KEY_BATTERY_THRESHOLD = "battery_protection_threshold"
        const val KEY_RAM_EXPAND_SIZE = "ram_expand_size"
        const val KEY_WIFI_SCAN_ALWAYS = "wifi_scan_always_enabled"
        const val KEY_BLE_SCAN_ALWAYS = "ble_scan_always_enabled"
        const val KEY_SUPER_FAST_CHARGING = "super_fast_charging"
        const val KEY_REFRESH_RATE_MODE = "refresh_rate_mode"
        const val KEY_REFRESH_RATE_MODE_COVER = "refresh_rate_mode_cover"

        fun formatOneUiVersion(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length == 5 && trimmed.all { it.isDigit() }) {
                val major = trimmed.substring(0, 1).toInt()
                val minor = trimmed.substring(1, 3).toInt()
                val patch = trimmed.substring(3, 5).toInt()
                return "$major.$minor.$patch"
            }
            return trimmed
        }
    }
}
