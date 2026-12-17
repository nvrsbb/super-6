package com.super6.fold.core.data.safety

/**
 * Compile-time safety blocklist for critical Android and Galaxy Z Fold 6 One UI packages.
 * Never rely solely on an external JSON catalog to guard these packages—this list is
 * enforced unconditionally before any disable or uninstall command reaches [SystemBridge].
 */
object ProtectedPackages {

    val exactPackages: Set<String> = setOf(
        // Core Android framework & UI
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.providers.contacts",
        "com.android.providers.media",
        "com.android.providers.media.module",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.shell",
        "com.android.bluetooth",
        "com.android.nfc",
        "com.android.networkstack",
        "com.google.android.networkstack",
        "com.android.webview",
        "com.google.android.webview",
        "com.google.android.modulemetadata",
        // Galaxy Z Fold 6 launcher, multi-window, cover/inner continuity & input
        "com.sec.android.app.launcher",
        "com.samsung.android.app.cocktailbarservice",
        "com.samsung.android.app.taskedge",
        "com.samsung.android.honeyboard",
        "com.samsung.android.biometrics.app.setting",
        "com.samsung.android.lool",
        "com.samsung.android.sdhms",
        "com.samsung.android.sm.devicesecurity",
        // Samsung Knox & security core
        "com.samsung.android.knox.containercore",
        "com.samsung.android.knox.analytics.uploader",
        "com.samsung.android.kgclient",
        "com.sec.epdg",
        "com.sec.imsservice",
        // Google Play Services core
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        // Shizuku & Super-6 itself
        "moe.shizuku.privileged.api",
        "com.super6.fold",
    )

    private val protectedPrefixes: List<String> = listOf(
        "com.android.internal.",
        "com.samsung.android.knox.",
        "com.samsung.gamedriver.",
        "com.sec.android.emergencylauncher",
    )

    fun isProtected(packageName: String): Boolean {
        val normalized = packageName.trim()
        if (normalized.isEmpty()) return true
        if (normalized in exactPackages) return true
        return protectedPrefixes.any { normalized.startsWith(it) }
    }
}
