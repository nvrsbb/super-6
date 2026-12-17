package com.super6.fold.core.shizuku

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Deterministic in-memory [SystemBridge] seeded from captured Fold 6 probe fixtures.
 * Supports stateful mutations (`settings`, `pm`, `appops`, `am`, `cmd`) so parsers,
 * rollback flows, and Compose UI can be tested end-to-end without a tethered Fold 6.
 */
class ReplaySystemBridge(
    fixture: Fold6FixtureData = SampleFold6Fixture.default(),
) : SystemBridge {

    private val _privilegeState = MutableStateFlow<PrivilegeState>(
        PrivilegeState.ReplayMode(fixture.label)
    )
    override val privilegeState: StateFlow<PrivilegeState> = _privilegeState.asStateFlow()

    private val props = ConcurrentHashMap(fixture.props)
    private val settings = ConcurrentHashMap(fixture.settings)
    private val dumpsysOutputs = ConcurrentHashMap(fixture.dumpsysOutputs)
    private val systemPackages = fixture.systemPackages.toMutableSet()
    private val userPackages = fixture.userPackages.toMutableSet()
    private val disabledPackages = fixture.disabledPackages.toMutableSet()
    private val uninstalledPackages = mutableSetOf<String>()
    private val backgroundRestricted = ConcurrentHashMap<String, Boolean>()

    private val _executedCommands = mutableListOf<String>()
    val executedCommands: List<String> get() = synchronized(_executedCommands) { _executedCommands.toList() }

    override fun refreshState() = Unit

    override suspend fun runCommand(command: String): CommandResult {
        synchronized(_executedCommands) { _executedCommands.add(command) }
        val trimmed = command.trim()
        val tokens = trimmed.split(Regex("\\s+"))
        if (tokens.isEmpty()) return CommandResult(1, "", "Empty command")

        return when (tokens[0]) {
            "getprop" -> {
                val key = tokens.getOrNull(1).orEmpty()
                CommandResult(0, props[key].orEmpty())
            }
            "dumpsys" -> {
                val service = tokens.getOrNull(1).orEmpty()
                val out = dumpsysOutputs[service]
                if (out != null) CommandResult(0, out) else CommandResult(1, "", "Unknown dumpsys: $service")
            }
            "settings" -> handleSettings(tokens)
            "pm" -> handlePm(tokens)
            "appops" -> handleAppOps(tokens)
            "am" -> handleAm(tokens)
            "cmd" -> handleCmd(tokens)
            else -> CommandResult(1, "", "Unsupported replay command: $command")
        }
    }

    private fun handleSettings(tokens: List<String>): CommandResult {
        val action = tokens.getOrNull(1) ?: return CommandResult(1, "", "Missing settings action")
        val ns = tokens.getOrNull(2) ?: return CommandResult(1, "", "Missing namespace")
        val key = tokens.getOrNull(3) ?: return CommandResult(1, "", "Missing key")
        val mapKey = "$ns:$key"

        return when (action) {
            "get" -> CommandResult(0, settings[mapKey] ?: "null")
            "put" -> {
                val value = tokens.drop(4).joinToString(" ")
                settings[mapKey] = value
                CommandResult(0, "")
            }
            "delete" -> {
                val removed = settings.remove(mapKey)
                CommandResult(0, if (removed != null) "Deleted 1 rows" else "Deleted 0 rows")
            }
            else -> CommandResult(1, "", "Unsupported settings action: $action")
        }
    }

    private fun handlePm(tokens: List<String>): CommandResult {
        val action = tokens.getOrNull(1) ?: return CommandResult(1, "", "Missing pm action")
        return when (action) {
            "list" -> {
                val flag = tokens.getOrNull(3)
                val list = when (flag) {
                    "-s" -> synchronized(systemPackages) {
                        systemPackages.filterNot { it in uninstalledPackages }.sorted()
                    }
                    "-3" -> synchronized(userPackages) {
                        userPackages.filterNot { it in uninstalledPackages }.sorted()
                    }
                    "-d" -> synchronized(disabledPackages) {
                        disabledPackages.filterNot { it in uninstalledPackages }.sorted()
                    }
                    else -> emptyList()
                }
                CommandResult(0, list.joinToString("\n") { "package:$it" })
            }
            "disable-user" -> {
                val pkg = tokens.last()
                synchronized(disabledPackages) { disabledPackages.add(pkg) }
                CommandResult(0, "Package $pkg new state: disabled-user")
            }
            "enable" -> {
                val pkg = tokens.last()
                synchronized(disabledPackages) { disabledPackages.remove(pkg) }
                CommandResult(0, "Package $pkg new state: enabled")
            }
            "uninstall" -> {
                val pkg = tokens.last()
                synchronized(uninstalledPackages) { uninstalledPackages.add(pkg) }
                CommandResult(0, "Success")
            }
            "install-existing" -> {
                val pkg = tokens.last()
                synchronized(uninstalledPackages) { uninstalledPackages.remove(pkg) }
                CommandResult(0, "Package $pkg installed for user: 0")
            }
            else -> CommandResult(1, "", "Unsupported pm action: $action")
        }
    }

    private fun handleAppOps(tokens: List<String>): CommandResult {
        if (tokens.getOrNull(1) == "set") {
            val pkg = tokens.getOrNull(2).orEmpty()
            val mode = tokens.getOrNull(4).orEmpty()
            backgroundRestricted[pkg] = (mode == "ignore")
            return CommandResult(0, "")
        }
        return CommandResult(1, "", "Unsupported appops: ${tokens.joinToString(" ")}")
    }

    private fun handleAm(tokens: List<String>): CommandResult {
        if (tokens.getOrNull(1) == "force-stop") {
            return CommandResult(0, "")
        }
        return CommandResult(1, "", "Unsupported am: ${tokens.joinToString(" ")}")
    }

    private fun handleCmd(tokens: List<String>): CommandResult {
        if (tokens.getOrNull(1) == "package" && tokens.getOrNull(2) == "compile") {
            return CommandResult(0, "Success")
        }
        return CommandResult(1, "", "Unsupported cmd: ${tokens.joinToString(" ")}")
    }
}

data class Fold6FixtureData(
    val label: String,
    val props: Map<String, String>,
    val settings: Map<String, String>,
    val dumpsysOutputs: Map<String, String>,
    val systemPackages: Set<String>,
    val userPackages: Set<String> = emptySet(),
    val disabledPackages: Set<String>,
)
