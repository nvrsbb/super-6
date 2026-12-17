package com.super6.fold.core.data.parser

/**
 * Parsed snapshot from Samsung One UI `dumpsys battery`.
 */
data class BatteryHealthSnapshot(
    val levelPercent: Int?,
    val voltageMv: Int?,
    val temperatureC: Double?,
    val isCharging: Boolean,
    val asocPercent: Int?,
    val cycleCount: Double?,
    val maxRecordedTempC: Double?,
)

object BatteryDumpsysParser {

    fun parse(rawOutput: String): BatteryHealthSnapshot {
        val kv = rawOutput
            .lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf(':')
                if (idx <= 0) return@mapNotNull null
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                key to value
            }
            .toMap()

        val level = kv["level"]?.stripBrackets()?.toIntOrNull()
        val voltageMv = kv["voltage"]?.stripBrackets()?.toIntOrNull()
        val tempTenths = kv["temperature"]?.stripBrackets()?.toIntOrNull()
        val maxTempTenths = kv["mSavedBatteryMaxTemp"]?.stripBrackets()?.toIntOrNull()

        val ac = kv["AC powered"]?.equals("true", ignoreCase = true) == true
        val usb = kv["USB powered"]?.equals("true", ignoreCase = true) == true
        val wireless = kv["Wireless powered"]?.equals("true", ignoreCase = true) == true

        val asoc = kv["mSavedBatteryAsoc"]?.stripBrackets()?.toIntOrNull()
        // Samsung encodes battery usage as hundredths of a full cycle (e.g. [75858] -> 758.58 cycles)
        val rawUsage = kv["mSavedBatteryUsage"]?.stripBrackets()?.toDoubleOrNull()
        val cycles = rawUsage?.let { it / 100.0 }

        return BatteryHealthSnapshot(
            levelPercent = level,
            voltageMv = voltageMv,
            temperatureC = tempTenths?.let { it / 10.0 },
            isCharging = ac || usb || wireless,
            asocPercent = asoc,
            cycleCount = cycles,
            maxRecordedTempC = maxTempTenths?.let { it / 10.0 },
        )
    }

    private fun String.stripBrackets(): String =
        trim().removePrefix("[").removeSuffix("]").trim()
}
