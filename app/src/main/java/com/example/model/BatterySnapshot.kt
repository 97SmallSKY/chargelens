package com.example.model

enum class ChargeState {
    CHARGING,
    DISCHARGING,
    FULL,
    NOT_CHARGING,
    UNKNOWN
}

enum class SmoothingMode {
    AVERAGE_API,
    MEDIAN_WINDOW,
    RAW_APPROX
}

data class PowerPoint(
    val timestampMs: Long,
    val powerW: Double
)

data class BatterySnapshot(
    val status: ChargeState = ChargeState.UNKNOWN,
    val levelPercent: Int = 0,
    val scale: Int = 100,
    val rawCurrentNowUa: Int = 0,
    val normalizedCurrentUa: Long = 0L,
    val voltageMv: Int = 0,
    val powerMw: Long = 0L,
    val temperatureC: Float = 0f,
    val chargeCounterUah: Int = -1,
    val chargeCounterAvailable: Boolean = false,
    val estimatedMinutesToFull: Int? = null,
    val smoothingMode: SmoothingMode = SmoothingMode.RAW_APPROX,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val powerW: Double
        get() = powerMw / 1000.0

    val currentMa: Int
        get() = (normalizedCurrentUa / 1000L).toInt()

    val isApproximate: Boolean
        get() = smoothingMode == SmoothingMode.RAW_APPROX

    val isCharging: Boolean
        get() = status == ChargeState.CHARGING
}

data class ChargerSummary(
    val chargerLabel: String,
    val sessionCount: Int,
    val avgPowerMw: Long,
    val peakPowerMw: Long,
    val avgEnergyWh: Double,
    val avgTempC: Float,
    val maxTempC: Float,
    val lastUsedTime: Long
) {
    val avgPowerW: Double get() = avgPowerMw / 1000.0
    val peakPowerW: Double get() = peakPowerMw / 1000.0
}

enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT
}

data class UserPreferences(
    val notificationsEnabled: Boolean = true,
    val backgroundGuardEnabled: Boolean = true,
    val samplingIntervalSec: Int = 3,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val manualCapacityMah: Int? = null
)

data class DetectedCapacity(
    val capacityMah: Int,
    val isSystemDetected: Boolean
)
