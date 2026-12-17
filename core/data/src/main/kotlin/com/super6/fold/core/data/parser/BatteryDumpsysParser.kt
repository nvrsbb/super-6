package com.super6.fold.core.data.parser

import kotlin.math.abs

/**
 * Parsed snapshot from Samsung One UI `dumpsys battery` (supports One UI 6.1.1 through 9.0+).
 */
data class BatteryHealthSnapshot(
    val levelPercent: Int?,
    val voltageMv: Int?,
    val temperatureC: Double?,
    val currentNowMa: Double?,
    val liveWattageW: Double?,
    val chargeCounterMah: Int?,
    val isCharging: Boolean,
    val asocPercent: Int?,
    val cycleCount: Double?,
    val firstUseDate: String?,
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

        // One UI 9 reports `current now` in microamps (e.g. 364062 uA -> 364.062 mA)
        val rawCurrent = kv["current now"]?.stripBrackets()?.toDoubleOrNull()
        val currentNowMa = rawCurrent?.let { if (abs(it) > 10_000.0) it / 1000.0 else it }
        val liveWattageW = if (voltageMv != null && currentNowMa != null) {
            (voltageMv / 1000.0) * (currentNowMa / 1000.0)
        } else {
            null
        }

        // `Charge counter` / `charge counter` in microamp-hours (e.g. 1457775 -> 1457 mAh)
        val rawCounter = (kv["Charge counter"] ?: kv["charge counter"])?.stripBrackets()?.toLongOrNull()
        val chargeCounterMah = rawCounter?.let { (it / 1000L).toInt() }

        val asoc = (kv["mSavedBatteryAsoc"] ?: kv["mSavedBatteryBsoh"])?.stripBrackets()?.toIntOrNull()
        // Samsung encodes battery usage as hundredths of a full cycle (e.g. [75858] -> 758.58 cycles)
        val rawUsage = kv["mSavedBatteryUsage"]?.stripBrackets()?.toDoubleOrNull()
        val cycles = rawUsage?.let { it / 100.0 }

        val firstUseRaw = kv["battery FirstUseDate"]?.stripBrackets()
        val firstUseDate = formatYyyyMmDd(firstUseRaw)

        return BatteryHealthSnapshot(
            levelPercent = level,
            voltageMv = voltageMv,
            temperatureC = tempTenths?.let { it / 10.0 },
            currentNowMa = currentNowMa,
            liveWattageW = liveWattageW,
            chargeCounterMah = chargeCounterMah,
            isCharging = ac || usb || wireless,
            asocPercent = asoc,
            cycleCount = cycles,
            firstUseDate = firstUseDate,
            maxRecordedTempC = maxTempTenths?.let { it / 10.0 },
        )
    }

    private fun String.stripBrackets(): String =
        trim().removePrefix("[").removeSuffix("]").trim()

    private fun formatYyyyMmDd(raw: String?): String? {
        if (raw == null || raw.length != 8 || !raw.all { it.isDigit() }) return null
        return "${raw.substring(0, 4)}-${raw.substring(4, 6)}-${raw.substring(6, 8)}"
    }
}
