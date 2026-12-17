package com.super6.fold.telemetry

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class LiveBatteryReading(
    val levelPercent: Int,
    val voltageMv: Int?,
    val temperatureC: Double,
    val currentNowMa: Double?,
    val liveWattageW: Double?,
    val chargeCounterMah: Int?,
    val isCharging: Boolean,
)

/**
 * Lightweight, zero-Shizuku live battery reader using Android's sticky ACTION_BATTERY_CHANGED
 * broadcast and [BatteryManager] properties. Never holds wake locks.
 */
@Singleton
class LiveBatteryMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun readNow(): LiveBatteryReading? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return null
        val pct = (level * 100) / scale

        val voltageRaw = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val voltageMv = when {
            voltageRaw <= 0 -> null
            voltageRaw < 100 -> voltageRaw * 1000
            else -> voltageRaw
        }
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (tempTenths == Int.MIN_VALUE) return null
        val tempC = tempTenths / 10.0

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrent = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Long.MIN_VALUE && it != 0L }
        val currentNowMa = rawCurrent?.let {
            val d = it.toDouble()
            if (abs(d) > 10_000.0) d / 1000.0 else d
        }
        val wattageW = if (voltageMv != null && currentNowMa != null) {
            (voltageMv / 1000.0) * (currentNowMa / 1000.0)
        } else {
            null
        }

        val rawCounter = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0L }
        val chargeCounterMah = rawCounter?.let { (it / 1000L).toInt() }

        return LiveBatteryReading(
            levelPercent = pct,
            voltageMv = voltageMv,
            temperatureC = tempC,
            currentNowMa = currentNowMa,
            liveWattageW = wattageW,
            chargeCounterMah = chargeCounterMah,
            isCharging = isCharging,
        )
    }
}
