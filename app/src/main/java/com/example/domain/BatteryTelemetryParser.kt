package com.example.domain

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import com.example.model.DetectedCapacity
import kotlin.math.roundToInt

/**
 * Attempts to read the device's design battery capacity (mAh) from Android's internal
 * PowerProfile when permitted by the platform, falling back conservatively to 4500 mAh
 * if hidden-API restrictions or OEM ROM differences prevent reading it.
 */
object BatteryCapacityDetector {

    fun detect(context: Context): DetectedCapacity {
        val reflectedMah = runCatching {
            val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
            val constructor = powerProfileClass.getConstructor(Context::class.java)
            val powerProfile = constructor.newInstance(context)
            val method = powerProfileClass.getMethod("getBatteryCapacity")
            val value = (method.invoke(powerProfile) as? Double)?.roundToInt()
            value?.takeIf { it in 1_000..15_000 }
        }.getOrNull()

        return if (reflectedMah != null) {
            DetectedCapacity(capacityMah = reflectedMah, isSystemDetected = true)
        } else {
            DetectedCapacity(
                capacityMah = BatteryMetricsCalculator.DEFAULT_FALLBACK_CAPACITY_MAH,
                isSystemDetected = false
            )
        }
    }
}

/**
 * Parses ACTION_BATTERY_CHANGED broadcasts combined with BatteryManager properties
 * into normalized, smoothed BatterySnapshot objects.
 */
class BatteryTelemetryParser(
    private val batteryManager: BatteryManager
) {
    private val recentAbsCurrentWindow = ArrayDeque<Long>(BatteryMetricsCalculator.SLIDING_WINDOW_SIZE)

    @Synchronized
    fun parse(
        intent: Intent,
        effectiveCapacityMah: Int,
        nowMs: Long = System.currentTimeMillis()
    ): BatterySnapshot {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val levelPercent = if (level >= 0) {
            ((level.toFloat() / scale.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }

        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).coerceAtLeast(0)
        val rawTempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val tempC = BatteryMetricsCalculator.tenthsCelsiusToCelsius(rawTempTenths)

        val propStatus = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS)
        val intentStatus = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val resolvedStatusInt = if (
            propStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
            propStatus == BatteryManager.BATTERY_STATUS_DISCHARGING ||
            propStatus == BatteryManager.BATTERY_STATUS_FULL ||
            propStatus == BatteryManager.BATTERY_STATUS_NOT_CHARGING
        ) {
            propStatus
        } else {
            intentStatus
        }

        val chargeState = mapStatus(resolvedStatusInt)

        val rawCurrentNowUa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCurrentAvgUa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val absNowUa = BatteryMetricsCalculator.normalizeCurrentMagnitudeUa(rawCurrentNowUa)

        if (absNowUa > 0L) {
            if (recentAbsCurrentWindow.size >= BatteryMetricsCalculator.SLIDING_WINDOW_SIZE) {
                recentAbsCurrentWindow.removeFirst()
            }
            recentAbsCurrentWindow.addLast(absNowUa)
        }

        val smoothed = BatteryMetricsCalculator.smoothCurrentUa(
            rawCurrentNowUa = rawCurrentNowUa,
            rawCurrentAvgUa = rawCurrentAvgUa,
            slidingWindowAbsUa = recentAbsCurrentWindow.toList()
        )

        val powerMw = BatteryMetricsCalculator.calculatePowerMw(
            absCurrentUa = smoothed.currentAbsUa,
            voltageMv = voltageMv
        )

        val chargeCounterUah = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeCounterAvailable = chargeCounterUah > 0 && chargeCounterUah != Int.MIN_VALUE

        val etaMinutes = BatteryMetricsCalculator.estimateMinutesToFull(
            status = chargeState,
            levelPercent = levelPercent,
            currentAbsUa = smoothed.currentAbsUa,
            chargeCounterUah = chargeCounterUah,
            fullCapacityMah = effectiveCapacityMah
        )

        return BatterySnapshot(
            status = chargeState,
            levelPercent = levelPercent,
            scale = scale,
            rawCurrentNowUa = rawCurrentNowUa,
            normalizedCurrentUa = smoothed.currentAbsUa,
            voltageMv = voltageMv,
            powerMw = powerMw,
            temperatureC = tempC,
            chargeCounterUah = if (chargeCounterAvailable) chargeCounterUah else -1,
            chargeCounterAvailable = chargeCounterAvailable,
            estimatedMinutesToFull = etaMinutes,
            smoothingMode = smoothed.smoothingMode,
            timestampMs = nowMs
        )
    }

    @Synchronized
    fun resetWindow() {
        recentAbsCurrentWindow.clear()
    }

    companion object {
        fun mapStatus(statusInt: Int): ChargeState = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargeState.CHARGING
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargeState.DISCHARGING
            BatteryManager.BATTERY_STATUS_FULL -> ChargeState.FULL
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargeState.NOT_CHARGING
            else -> ChargeState.UNKNOWN
        }
    }
}
