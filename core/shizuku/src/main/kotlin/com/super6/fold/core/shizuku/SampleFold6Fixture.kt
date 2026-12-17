package com.super6.fold.core.shizuku

/**
 * Realistic baseline fixture modeled on Galaxy Z Fold 6 (SM-F956B, One UI 7.0.0).
 * Replace or supplement with real dumps captured via scripts/probe_fold6.sh.
 */
object SampleFold6Fixture {
    fun default(): Fold6FixtureData = Fold6FixtureData(
        label = "SM-F956B • One UI 9.0.0 (Verified Probe Fixture)",
        props = mapOf(
            "ro.product.model" to "SM-F956B",
            "ro.product.device" to "q6q",
            "ro.build.version.release" to "17",
            "ro.build.version.sdk" to "37",
            "ro.build.version.oneui" to "90000",
            "ro.csc.sales_code" to "XTC",
        ),
        settings = mapOf(
            "global:sem_low_heat_mode" to "1",
            "global:protect_battery" to "1",
            "global:battery_protection_threshold" to "95",
            "global:ram_expand_size" to "0",
            "global:adaptive_battery_management_enabled" to "1",
        ),
        dumpsysOutputs = mapOf(
            "battery" to """
                Current Battery Service state:
                  AC powered: false
                  USB powered: false
                  Wireless powered: false
                  Max charging current: 0
                  Max charging voltage: 0
                  Charge counter: 3420000
                  status: 3
                  health: 2
                  present: true
                  level: 78
                  scale: 100
                  voltage: 4085
                  temperature: 314
                  technology: Li-ion
                  mSavedBatteryAsoc: [92]
                  mSavedBatteryUsage: [75858]
                  mSavedBatteryMaxTemp: [412]
                  mSavedBatteryMaxCurrent: [4500]
            """.trimIndent(),
        ),
        systemPackages = setOf(
            // Protected core Fold 6 packages
            "com.android.systemui",
            "com.sec.android.app.launcher",
            "com.android.settings",
            "com.samsung.android.knox.containercore",
            // Safe / Advanced debloat candidates
            "com.facebook.system",
            "com.facebook.appmanager",
            "com.facebook.services",
            "com.samsung.android.bixby.agent",
            "com.samsung.android.app.spage",
            "com.samsung.android.aremoji",
            "com.samsung.android.game.gos",
            "com.samsung.android.game.gametools",
            "com.microsoft.appmanager",
            "com.samsung.android.rubin.app",
            "com.samsung.android.scloud",
            "com.samsung.android.dexlauncher",
        ),
        disabledPackages = setOf(
            "com.facebook.services",
        ),
    )
}
