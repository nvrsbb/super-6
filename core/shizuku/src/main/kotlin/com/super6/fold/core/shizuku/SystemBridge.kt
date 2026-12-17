package com.super6.fold.core.shizuku

import kotlinx.coroutines.flow.StateFlow

/**
 * Runtime privilege state of the active [SystemBridge].
 */
sealed interface PrivilegeState {
    data object ShizukuReady : PrivilegeState
    data object ShizukuPermissionRequired : PrivilegeState
    data object ShizukuNotRunning : PrivilegeState
    data object ShizukuNotInstalled : PrivilegeState
    data class ReplayMode(val fixtureLabel: String) : PrivilegeState
}

enum class SettingsNamespace(val cliName: String) {
    GLOBAL("global"),
    SECURE("secure"),
    SYSTEM("system"),
}

data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String = "",
) {
    val isSuccess: Boolean get() = exitCode == 0
}

/**
 * Privilege-abstracted gateway for reading device telemetry and applying safe,
 * reversible system operations via Shizuku (UID 2000) or [ReplaySystemBridge].
 */
interface SystemBridge {
    val privilegeState: StateFlow<PrivilegeState>

    fun refreshState()

    suspend fun runCommand(command: String): CommandResult

    suspend fun getProp(name: String): String? {
        val result = runCommand("getprop $name")
        if (!result.isSuccess) return null
        return result.stdout.trim().takeIf { it.isNotEmpty() }
    }

    suspend fun getSetting(namespace: SettingsNamespace, key: String): String? {
        val result = runCommand("settings get ${namespace.cliName} $key")
        if (!result.isSuccess) return null
        val trimmed = result.stdout.trim()
        return if (trimmed.isEmpty() || trimmed == "null") null else trimmed
    }

    suspend fun putSetting(
        namespace: SettingsNamespace,
        key: String,
        value: String,
    ): CommandResult = runCommand("settings put ${namespace.cliName} $key $value")

    suspend fun deleteSetting(
        namespace: SettingsNamespace,
        key: String,
    ): CommandResult = runCommand("settings delete ${namespace.cliName} $key")

    suspend fun dumpsys(service: String): CommandResult = runCommand("dumpsys $service")

    suspend fun listSystemPackages(): List<String> = parsePackageList(runCommand("pm list packages -s"))

    suspend fun listUserPackages(): List<String> = parsePackageList(runCommand("pm list packages -3"))

    suspend fun listDisabledPackages(): List<String> = parsePackageList(runCommand("pm list packages -d"))

    suspend fun setPackageEnabled(packageName: String, enabled: Boolean): CommandResult {
        val cmd = if (enabled) {
            "pm enable $packageName"
        } else {
            "pm disable-user --user 0 $packageName"
        }
        return runCommand(cmd)
    }

    suspend fun uninstallPackageForUser0(packageName: String): CommandResult =
        runCommand("pm uninstall -k --user 0 $packageName")

    suspend fun restorePackageForUser0(packageName: String): CommandResult =
        runCommand("pm install-existing $packageName")

    suspend fun setBackgroundRestricted(packageName: String, restricted: Boolean): CommandResult {
        val mode = if (restricted) "ignore" else "allow"
        return runCommand("appops set $packageName RUN_ANY_IN_BACKGROUND $mode")
    }

    suspend fun forceStopPackage(packageName: String): CommandResult =
        runCommand("am force-stop $packageName")

    suspend fun compilePackageSpeedProfile(packageName: String): CommandResult =
        runCommand("cmd package compile -m speed-profile $packageName")

    companion object {
        private fun parsePackageList(result: CommandResult): List<String> {
            if (!result.isSuccess) return emptyList()
            return result.stdout
                .lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("package:") }
                .map { it.removePrefix("package:") }
                .sorted()
                .toList()
        }
    }
}
