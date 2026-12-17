package com.super6.fold.core.data.catalog

import com.super6.fold.core.data.safety.ProtectedPackages
import kotlinx.serialization.Serializable

@Serializable
enum class SafetyTier {
    SAFE,
    ADVANCED,
    EXPERT,
    PROTECTED,
}

@Serializable
data class DebloatPackageEntry(
    val packageName: String,
    val displayName: String,
    val category: String,
    val tier: SafetyTier,
    val description: String,
    val impactIfRemoved: String,
)

/**
 * Curated Galaxy Z Fold 6 (SM-F956B / One UI 9.0) ruleset calibrated against real hardware probe.
 * Final tier is always intersected with [ProtectedPackages] so critical system components
 * cannot be downgraded via catalog edits.
 */
object Fold6DebloatCatalog {

    val entries: List<DebloatPackageEntry> = listOf(
        // === SAFE (Recommended: Zero core One UI / Fold 6 impact) ===
        DebloatPackageEntry(
            packageName = "com.facebook.system",
            displayName = "Meta App Installer",
            category = "Meta",
            tier = SafetyTier.SAFE,
            description = "Preinstalled Meta background stub for silently installing/updating Facebook apps.",
            impactIfRemoved = "None. Facebook/Instagram/Messenger update normally via Google Play.",
        ),
        DebloatPackageEntry(
            packageName = "com.facebook.appmanager",
            displayName = "Meta App Manager",
            category = "Meta",
            tier = SafetyTier.SAFE,
            description = "Background update helper bundled on Samsung firmware for Meta apps.",
            impactIfRemoved = "None. Safe to disable.",
        ),
        DebloatPackageEntry(
            packageName = "com.facebook.services",
            displayName = "Meta Services",
            category = "Meta",
            tier = SafetyTier.SAFE,
            description = "Persistent Meta background telemetry and helper service stub.",
            impactIfRemoved = "None unless relying on carrier-bundled Meta installers.",
        ),
        DebloatPackageEntry(
            packageName = "com.android.providers.partnerbookmarks",
            displayName = "Partner Bookmarks",
            category = "Carrier / Partner",
            tier = SafetyTier.SAFE,
            description = "Preloaded carrier/OEM browser bookmark stub.",
            impactIfRemoved = "None. Your own browser bookmarks are unaffected.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.kidsinstaller",
            displayName = "Samsung Kids Installer",
            category = "Samsung Stub",
            tier = SafetyTier.SAFE,
            description = "Stub installer for Samsung Kids mode.",
            impactIfRemoved = "Removes Samsung Kids quick-install toggle only.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.aremoji",
            displayName = "AR Emoji",
            category = "Samsung AR",
            tier = SafetyTier.SAFE,
            description = "Avatar and AR Emoji camera add-on.",
            impactIfRemoved = "Removes AR Emoji mode inside Camera; normal camera & Pro mode unaffected.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.rubin.app",
            displayName = "Customization Service",
            category = "Telemetry",
            tier = SafetyTier.SAFE,
            description = "Samsung behavioral profiling and usage personalization service.",
            impactIfRemoved = "Stops personalized profiling; core Modes & Routines triggers remain intact.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.bixbyvision.framework",
            displayName = "Bixby Vision Framework",
            category = "Bixby",
            tier = SafetyTier.SAFE,
            description = "Bixby camera visual lookup add-on.",
            impactIfRemoved = "Disables Bixby Vision only; Google Lens and Circle to Search still work.",
        ),
        DebloatPackageEntry(
            packageName = "com.mygalaxy.service",
            displayName = "My Galaxy Service",
            category = "Promotions",
            tier = SafetyTier.SAFE,
            description = "Regional Samsung promotional notifications and rewards service.",
            impactIfRemoved = "None. Stops regional promo background service.",
        ),
        // === ADVANCED (Breaks a specific Samsung or Microsoft feature) ===
        DebloatPackageEntry(
            packageName = "com.samsung.android.bixby.agent",
            displayName = "Bixby Voice",
            category = "Bixby",
            tier = SafetyTier.ADVANCED,
            description = "Samsung voice assistant agent.",
            impactIfRemoved = "Breaks Bixby Voice commands and side-key Bixby trigger; Routines still work.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.bixby.wakeup",
            displayName = "Bixby Voice Wake-Up",
            category = "Bixby",
            tier = SafetyTier.ADVANCED,
            description = "Always-listening 'Hi Bixby' hotword engine.",
            impactIfRemoved = "Disables hands-free Bixby wake-up (saves mic wakeups if you don't use Bixby).",
        ),
        DebloatPackageEntry(
            packageName = "com.microsoft.appmanager",
            displayName = "Link to Windows Service",
            category = "Microsoft",
            tier = SafetyTier.ADVANCED,
            description = "Background bridge for Windows Phone Link integration.",
            impactIfRemoved = "Breaks Phone Link / Link to Windows sync with Windows PCs.",
        ),
        DebloatPackageEntry(
            packageName = "com.microsoft.skydrive",
            displayName = "Microsoft OneDrive",
            category = "Microsoft",
            tier = SafetyTier.ADVANCED,
            description = "Preinstalled OneDrive cloud storage and Gallery sync client.",
            impactIfRemoved = "Stops Samsung Gallery <-> OneDrive cloud sync and OneDrive app.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.game.gametools",
            displayName = "Game Booster Overlay",
            category = "Gaming",
            tier = SafetyTier.ADVANCED,
            description = "In-game sidebar, touch protection, and Pause USB Power Delivery toggle.",
            impactIfRemoved = "Removes in-game Game Booster panel and bypass-charging shortcut.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.scloud",
            displayName = "Samsung Cloud",
            category = "Samsung Cloud",
            tier = SafetyTier.ADVANCED,
            description = "Samsung account backup and Samsung Notes/Settings cloud sync.",
            impactIfRemoved = "Breaks Samsung Cloud backup and Samsung Notes cross-device sync.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.themestore",
            displayName = "Galaxy Themes",
            category = "Samsung Store",
            tier = SafetyTier.ADVANCED,
            description = "Samsung theme, icon pack, and wallpaper storefront.",
            impactIfRemoved = "Cannot download new Samsung themes; existing wallpapers stay intact.",
        ),
        DebloatPackageEntry(
            packageName = "com.sec.android.easyMover",
            displayName = "Smart Switch",
            category = "Migration",
            tier = SafetyTier.ADVANCED,
            description = "Samsung device-to-device migration and PC backup tool.",
            impactIfRemoved = "Re-enable before transferring data to a new phone or using Smart Switch PC.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.samsungpass",
            displayName = "Samsung Pass",
            category = "Samsung Wallet",
            tier = SafetyTier.ADVANCED,
            description = "Biometric password and passkey manager.",
            impactIfRemoved = "Breaks Samsung Pass autofill and stored passkeys (Google/Bitwarden unaffected).",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.samsungpassautofill",
            displayName = "Samsung Pass Autofill",
            category = "Samsung Wallet",
            tier = SafetyTier.ADVANCED,
            description = "Autofill service provider for Samsung Pass.",
            impactIfRemoved = "Breaks Samsung Pass autofill prompts.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.spayfw",
            displayName = "Samsung Wallet Framework",
            category = "Samsung Wallet",
            tier = SafetyTier.ADVANCED,
            description = "Background payment framework for Samsung Wallet / Samsung Pay.",
            impactIfRemoved = "Breaks Samsung Pay / Samsung Wallet cards (Google Wallet unaffected).",
        ),
        // === EXPERT (Keep enabled unless intentionally testing) ===
        DebloatPackageEntry(
            packageName = "com.samsung.android.game.gos",
            displayName = "Game Optimizing Service (GOS)",
            category = "Thermal / Gaming",
            tier = SafetyTier.EXPERT,
            description = "Samsung thermal & performance governor for games and heavy workloads.",
            impactIfRemoved = "Can increase peak device heat (your Fold 6 already peaked at 49.6°C) and drain battery faster.",
        ),
        // === PROTECTED (Hardcoded blocklist — cannot be disabled) ===
        DebloatPackageEntry(
            packageName = "com.samsung.gamedriver.sm8650",
            displayName = "Snapdragon 8 Gen 3 GPU Driver",
            category = "Hardware Driver",
            tier = SafetyTier.PROTECTED,
            description = "System Adreno GPU driver package for Fold 6 (SM8650).",
            impactIfRemoved = "CRITICAL: Never disable GPU driver packages.",
        ),
        DebloatPackageEntry(
            packageName = "com.sec.android.app.launcher",
            displayName = "One UI Home",
            category = "Fold 6 Core",
            tier = SafetyTier.PROTECTED,
            description = "Primary Cover + Inner screen launcher, Taskbar, and Recents host.",
            impactIfRemoved = "CRITICAL: Breaks Taskbar, Recents, and Cover/Inner layout switching.",
        ),
        DebloatPackageEntry(
            packageName = "com.android.systemui",
            displayName = "Android System UI",
            category = "System Core",
            tier = SafetyTier.PROTECTED,
            description = "Status bar, Quick Settings, Lock Screen, and Split-Screen chrome.",
            impactIfRemoved = "CRITICAL: Soft-bricks UI immediately.",
        ),
    ).map { entry ->
        if (ProtectedPackages.isProtected(entry.packageName)) {
            entry.copy(tier = SafetyTier.PROTECTED)
        } else {
            entry
        }
    }
}
