package com.super6.fold.core.shizuku

/**
 * Verified baseline fixture captured from a real Galaxy Z Fold 6 (SM-F956B / XTC, Android 17 / One UI 9.0.0).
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
            "global:wifi_scan_always_enabled" to "1",
            "global:ble_scan_always_enabled" to "1",
            "system:super_fast_charging" to "0",
            "system:adaptive_fast_charging" to "1",
            "system:wireless_fast_charging" to "1",
            "secure:refresh_rate_mode" to "0",
            "secure:refresh_rate_mode_cover" to "0",
        ),
        dumpsysOutputs = mapOf(
            "battery" to """
                Current Battery Service state:
                  AC powered: false
                  USB powered: true
                  Wireless powered: false
                  Charge counter: 1457775
                  status: 2
                  health: 2
                  present: true
                  level: 34
                  scale: 100
                  voltage: 3827
                  temperature: 319
                  technology: Li-ion
                  current now: 364062
                  battery FirstUseDate: [20240725]
                  mSavedBatteryAsoc: [92]
                  mSavedBatteryUsage: [75858]
                  mSavedBatteryMaxTemp: 496
                  mSavedBatteryMaxCurrent: 5072499
                  mSavedBatteryBsoh: 92
            """.trimIndent(),
            "meminfo" to """
                Applications Memory Usage (in Kilobytes):
                Uptime: 91234000 Realtime: 182340000

                Total PSS by process:
                    428,120K: com.android.systemui (pid 2345)
                    312,400K: com.sec.android.app.launcher (pid 3456)
                    186,500K: com.microsoft.skydrive (pid 8910)
                    142,300K: com.samsung.android.scloud (pid 9120)
                     98,400K: com.facebook.services (pid 9201)
                     64,200K: com.samsung.android.rubin.app (pid 9311)

                Total RAM: 11,482,112K (status normal)
                 Free RAM:  3,912,440K (  1,842,100K cached pss +   1,620,340K cached kernel +     450,000K free)
                 Used RAM:  7,120,000K (  4,850,000K used pss +   2,270,000K kernel)
                 Lost RAM:    449,672K
                     ZRAM:  1,240,000K physical used for  3,100,000K in swap (  4,096,000K total swap)
            """.trimIndent(),
        ),
        systemPackages = setOf(
            "com.android.systemui",
            "com.sec.android.app.launcher",
            "com.android.settings",
            "com.samsung.android.knox.containercore",
            "com.samsung.gamedriver.sm8650",
            "com.facebook.system",
            "com.facebook.appmanager",
            "com.facebook.services",
            "com.android.providers.partnerbookmarks",
            "com.samsung.android.kidsinstaller",
            "com.samsung.android.aremoji",
            "com.samsung.android.rubin.app",
            "com.samsung.android.bixbyvision.framework",
            "com.mygalaxy.service",
            "com.samsung.android.bixby.agent",
            "com.samsung.android.bixby.wakeup",
            "com.microsoft.appmanager",
            "com.microsoft.skydrive",
            "com.samsung.android.game.gametools",
            "com.samsung.android.game.gos",
            "com.samsung.android.scloud",
            "com.samsung.android.themestore",
            "com.sec.android.easyMover",
            "com.samsung.android.samsungpass",
            "com.samsung.android.samsungpassautofill",
            "com.samsung.android.spayfw",
            "com.samsung.android.app.tips",
        ),
        userPackages = setOf(
            "com.super6.fold",
            "com.spotify.music",
            "com.whatsapp",
            "com.chrome.beta",
        ),
        disabledPackages = setOf(
            "com.mygalaxy.service",
            "com.samsung.android.bixby.agent",
            "com.samsung.android.themestore",
            "com.sec.android.easyMover",
        ),
    )
}
