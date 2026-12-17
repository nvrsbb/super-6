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
 * Curated initial Fold 6 ruleset. Final tier is always intersected with [ProtectedPackages]
 * so critical system components cannot be downgraded via catalog edits.
 */
object Fold6DebloatCatalog {

    val entries: List<DebloatPackageEntry> = listOf(
        DebloatPackageEntry(
            packageName = "com.facebook.system",
            displayName = "Meta App Installer",
            category = "Meta",
            tier = SafetyTier.SAFE,
            description = "Preinstalled Meta background stub for installing/updating Facebook apps.",
            impactIfRemoved = "None. Meta apps update normally through Google Play.",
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
            description = "Persistent Meta background service stub.",
            impactIfRemoved = "None unless relying on carrier-bundled Meta installers.",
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
            packageName = "com.samsung.android.app.spage",
            displayName = "Samsung Free / Daily",
            category = "Samsung Content",
            tier = SafetyTier.SAFE,
            description = "Left-most home screen news & entertainment feed.",
            impactIfRemoved = "Disables Samsung Free feed; Google Discover still works.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.rubin.app",
            displayName = "Customization Service",
            category = "Telemetry",
            tier = SafetyTier.SAFE,
            description = "Samsung behavioral profiling and usage personalization service.",
            impactIfRemoved = "Stops personalized ad/content profiling; Modes & Routines core triggers stay intact.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.bixby.agent",
            displayName = "Bixby Voice",
            category = "Bixby",
            tier = SafetyTier.ADVANCED,
            description = "Samsung voice assistant agent.",
            impactIfRemoved = "Breaks Bixby Voice wake-up and side-key Bixby trigger; Routines still work.",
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
            packageName = "com.samsung.android.game.gametools",
            displayName = "Game Booster Overlay",
            category = "Gaming",
            tier = SafetyTier.ADVANCED,
            description = "In-game sidebar, screenshot/recorder, and touch protection overlay.",
            impactIfRemoved = "Removes in-game Game Booster panel and bypass-charging shortcut.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.scloud",
            displayName = "Samsung Cloud",
            category = "Samsung Cloud",
            tier = SafetyTier.ADVANCED,
            description = "Samsung account backup and settings/notes cloud sync.",
            impactIfRemoved = "Breaks Samsung Cloud backup, Samsung Notes sync, and Gallery OneDrive link.",
        ),
        DebloatPackageEntry(
            packageName = "com.samsung.android.dexlauncher",
            displayName = "Samsung DeX",
            category = "Fold 6 Productivity",
            tier = SafetyTier.ADVANCED,
            description = "Desktop experience for external monitors on Fold 6.",
            impactIfRemoved = "Disables wired and wireless Samsung DeX completely.",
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
