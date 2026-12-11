package com.example.domain

import com.example.model.ChargeState
import com.example.model.SmoothingMode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class SmoothedCurrentResult(
    val currentAbsUa: Long,
    val smoothingMode: SmoothingMode
)

data class EnergySamplePoint(
    val timestampMs: Long,
    val powerMw: Long
)

/**
 * Pure Kotlin calculation engine for ChargeLens battery metrics.
 * Kept Android-free so every calculation is directly covered by fast JVM unit tests.
 */
object BatteryMetricsCalculator {

    private const val MIN_MEANINGFUL_CURRENT_UA = 50_000L // 50 mA floor for stable ETA
    private const val MIN_VALID_CAPACITY_MAH = 1_000
    private const val MAX_VALID_CAPACITY_MAH = 15_000
    private const val MAX_ETA_MINUTES = 24 * 60
    const val DEFAULT_FALLBACK_CAPACITY_MAH = 4_500
    const val SLIDING_WINDOW_SIZE = 10
    private const val MIN_SAMPLES_FOR_MEDIAN = 3

    /**
     * Normalizes BatteryManager CURRENT_NOW sign differences across OEMs.
     * Some OEMs report positive values while charging and negative while discharging,
     * while others report the exact opposite. We always return non-negative magnitude (µA)
     * and rely on ChargeState (from BATTERY_PROPERTY_STATUS / EXTRA_STATUS) for direction.
     */
    fun normalizeCurrentMagnitudeUa(rawCurrentUa: Int): Long {
        if (rawCurrentUa == Int.MIN_VALUE) return 0L
        return abs(rawCurrentUa.toLong())
    }

    /**
     * Computes power in milliwatts (mW) from absolute current (µA) and voltage (mV).
     * P(W) = (I_uA * 1e-6) * (V_mV * 1e-3) = I_uA * V_mV * 1e-9
     * P(mW) = I_uA * V_mV * 1e-6
     */
    fun calculatePowerMw(absCurrentUa: Long, voltageMv: Int): Long {
        if (absCurrentUa <= 0L || voltageMv <= 0) return 0L
        return ((absCurrentUa.toDouble() * voltageMv.toDouble()) / 1_000_000.0).roundToLong()
    }

    /**
     * Computes median of a non-empty list of non-negative Long values.
     */
    fun computeMedian(values: List<Long>): Long? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
    }

    /**
     * Smoothing strategy per specification:
     * 1. Prefer API 28+ BATTERY_PROPERTY_CURRENT_AVERAGE when available and valid.
     * 2. Maintain a 10-sample sliding window median as cross-check: if CURRENT_AVERAGE
     *    deviates wildly from the rolling median (>5x or <0.2x), fall back to median.
     * 3. If CURRENT_AVERAGE is unavailable, use the sliding-window median once >= 3 samples exist.
     * 4. If neither is available, display raw instantaneous magnitude and mark RAW_APPROX ("≈").
     */
    fun smoothCurrentUa(
        rawCurrentNowUa: Int,
        rawCurrentAvgUa: Int?,
        slidingWindowAbsUa: List<Long>
    ): SmoothedCurrentResult {
        val rawAbsUa = normalizeCurrentMagnitudeUa(rawCurrentNowUa)
        val avgAbsUa = rawCurrentAvgUa
            ?.takeIf { it != Int.MIN_VALUE }
            ?.let { normalizeCurrentMagnitudeUa(it) }
            ?.takeIf { it > 0L }

        val medianUa = if (slidingWindowAbsUa.size >= MIN_SAMPLES_FOR_MEDIAN) {
            computeMedian(slidingWindowAbsUa.takeLast(SLIDING_WINDOW_SIZE))?.takeIf { it > 0L }
        } else {
            null
        }

        if (avgAbsUa != null) {
            if (medianUa != null) {
                val ratio = avgAbsUa.toDouble() / medianUa.toDouble()
                if (ratio in 0.2..5.0) {
                    return SmoothedCurrentResult(avgAbsUa, SmoothingMode.AVERAGE_API)
                }
                return SmoothedCurrentResult(medianUa, SmoothingMode.MEDIAN_WINDOW)
            }
            return SmoothedCurrentResult(avgAbsUa, SmoothingMode.AVERAGE_API)
        }

        if (medianUa != null) {
            return SmoothedCurrentResult(medianUa, SmoothingMode.MEDIAN_WINDOW)
        }

        return SmoothedCurrentResult(rawAbsUa, SmoothingMode.RAW_APPROX)
    }

    /**
     * Estimates remaining minutes to reach 100% charge.
     * Uses BATTERY_PROPERTY_CHARGE_COUNTER (µAh) when valid; falls back to
     * percentage + calibrated/system full battery capacity (mAh) when CHARGE_COUNTER
     * returns -1, 0, Int.MIN_VALUE, or implausible OEM values.
     */
    fun estimateMinutesToFull(
        status: ChargeState,
        levelPercent: Int,
        currentAbsUa: Long,
        chargeCounterUah: Int,
        fullCapacityMah: Int
    ): Int? {
        if (status == ChargeState.FULL || levelPercent >= 100) return 0
        if (status != ChargeState.CHARGING) return null
        if (currentAbsUa < MIN_MEANINGFUL_CURRENT_UA) return null

        val clampedLevel = levelPercent.coerceIn(0, 99)
        val safeCapacityMah = fullCapacityMah.coerceIn(MIN_VALID_CAPACITY_MAH, MAX_VALID_CAPACITY_MAH)

        val remainingUah: Double = if (
            chargeCounterUah > 0 &&
            chargeCounterUah != Int.MIN_VALUE &&
            clampedLevel in 1..99
        ) {
            val inferredTotalUah = chargeCounterUah.toDouble() / (clampedLevel / 100.0)
            val inferredTotalMah = inferredTotalUah / 1000.0
            if (inferredTotalMah in MIN_VALID_CAPACITY_MAH.toDouble()..25_000.0) {
                (inferredTotalUah - chargeCounterUah.toDouble()).coerceAtLeast(0.0)
            } else {
                // Buggy OEM charge counter unit fallback
                safeCapacityMah.toDouble() * 1000.0 * ((100 - clampedLevel) / 100.0)
            }
        } else {
            // Standard fallback when CHARGE_COUNTER returns -1 or unavailable
            safeCapacityMah.toDouble() * 1000.0 * ((100 - clampedLevel) / 100.0)
        }

        val hours = remainingUah / currentAbsUa.toDouble()
        if (!hours.isFinite() || hours < 0.0) return null
        return (hours * 60.0).roundToInt().coerceIn(1, MAX_ETA_MINUTES)
    }

    /**
     * Computes charged energy in Watt-hours (Wh = ∫P dt) using trapezoidal integration
     * over chronologically ordered sample points.
     */
    fun integrateEnergyWh(samples: List<EnergySamplePoint>): Double {
        if (samples.size < 2) return 0.0
        val sorted = samples.sortedBy { it.timestampMs }
        var totalWh = 0.0
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val dtMs = curr.timestampMs - prev.timestampMs
            if (dtMs <= 0L) continue
            val avgPowerW = ((prev.powerMw.coerceAtLeast(0L) + curr.powerMw.coerceAtLeast(0L)) / 2.0) / 1000.0
            val dtHours = dtMs / 3_600_000.0
            totalWh += avgPowerW * dtHours
        }
        return totalWh
    }

    /**
     * Converts Android EXTRA_TEMPERATURE (tenths of a degree Celsius) to °C.
     */
    fun tenthsCelsiusToCelsius(rawTempTenths: Int): Float {
        return rawTempTenths / 10f
    }

    /**
     * Converts °C to °F.
     */
    fun celsiusToFahrenheit(celsius: Float): Float {
        return celsius * 9f / 5f + 32f
    }
}
