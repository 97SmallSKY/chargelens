package com.example

import com.example.data.local.SessionEntity
import com.example.data.repository.ChargingRepository
import com.example.domain.BatteryMetricsCalculator
import com.example.domain.CsvExporter
import com.example.domain.EnergySamplePoint
import com.example.model.ChargeState
import com.example.model.SmoothingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryMetricsCalculatorTest {

    @Test
    fun normalizeCurrent_handlesPositiveNegativeAndMinValue() {
        assertEquals(3_200_000L, BatteryMetricsCalculator.normalizeCurrentMagnitudeUa(3_200_000))
        assertEquals(3_200_000L, BatteryMetricsCalculator.normalizeCurrentMagnitudeUa(-3_200_000))
        assertEquals(0L, BatteryMetricsCalculator.normalizeCurrentMagnitudeUa(Int.MIN_VALUE))
        assertEquals(0L, BatteryMetricsCalculator.normalizeCurrentMagnitudeUa(0))
    }

    @Test
    fun calculatePowerMw_computesAccuratePowerFromMicroAmpsAndMilliVolts() {
        // 3.0 A (3,000,000 uA) * 4.2 V (4,200 mV) = 12.6 W = 12,600 mW
        assertEquals(12_600L, BatteryMetricsCalculator.calculatePowerMw(3_000_000L, 4_200))
        // 6.5 A * 9.0 V = 58.5 W = 58,500 mW
        assertEquals(58_500L, BatteryMetricsCalculator.calculatePowerMw(6_500_000L, 9_000))
        // Zero guards
        assertEquals(0L, BatteryMetricsCalculator.calculatePowerMw(0L, 4_200))
        assertEquals(0L, BatteryMetricsCalculator.calculatePowerMw(2_000_000L, 0))
    }

    @Test
    fun smoothCurrent_prefersApiAverageWhenConsistentWithMedian() {
        val window = listOf(2_900_000L, 3_000_000L, 3_100_000L, 3_050_000L)
        val result = BatteryMetricsCalculator.smoothCurrentUa(
            rawCurrentNowUa = -3_100_000,
            rawCurrentAvgUa = -3_020_000,
            slidingWindowAbsUa = window
        )
        assertEquals(SmoothingMode.AVERAGE_API, result.smoothingMode)
        assertEquals(3_020_000L, result.currentAbsUa)
    }

    @Test
    fun smoothCurrent_fallsBackToMedianWhenAverageWildlyDeviatesOrMissing() {
        val window = listOf(2_800_000L, 3_000_000L, 3_200_000L, 2_900_000L, 3_100_000L)

        // Case 1: CURRENT_AVERAGE unavailable (Int.MIN_VALUE)
        val missingAvg = BatteryMetricsCalculator.smoothCurrentUa(
            rawCurrentNowUa = 3_100_000,
            rawCurrentAvgUa = Int.MIN_VALUE,
            slidingWindowAbsUa = window
        )
        assertEquals(SmoothingMode.MEDIAN_WINDOW, missingAvg.smoothingMode)
        assertEquals(3_000_000L, missingAvg.currentAbsUa)

        // Case 2: Buggy OEM CURRENT_AVERAGE reports 100x too small
        val bogusAvg = BatteryMetricsCalculator.smoothCurrentUa(
            rawCurrentNowUa = 3_100_000,
            rawCurrentAvgUa = 3_000,
            slidingWindowAbsUa = window
        )
        assertEquals(SmoothingMode.MEDIAN_WINDOW, bogusAvg.smoothingMode)
        assertEquals(3_000_000L, bogusAvg.currentAbsUa)
    }

    @Test
    fun smoothCurrent_marksRawApproxWhenNeitherAverageNorMedianAvailable() {
        val result = BatteryMetricsCalculator.smoothCurrentUa(
            rawCurrentNowUa = -2_450_000,
            rawCurrentAvgUa = Int.MIN_VALUE,
            slidingWindowAbsUa = listOf(2_450_000L)
        )
        assertEquals(SmoothingMode.RAW_APPROX, result.smoothingMode)
        assertEquals(2_450_000L, result.currentAbsUa)
    }

    @Test
    fun estimateMinutesToFull_usesChargeCounterWhenValid() {
        // 50% level, chargeCounter = 2,500,000 uAh => total = 5,000,000 uAh, remaining = 2,500,000 uAh
        // Charging at 2,500,000 uA (2.5 A) => 1.0 hour = 60 minutes
        val eta = BatteryMetricsCalculator.estimateMinutesToFull(
            status = ChargeState.CHARGING,
            levelPercent = 50,
            currentAbsUa = 2_500_000L,
            chargeCounterUah = 2_500_000,
            fullCapacityMah = 4_500
        )
        assertEquals(60, eta)
    }

    @Test
    fun estimateMinutesToFull_fallsBackToCapacityWhenChargeCounterIsMinusOne() {
        // 60% level => 40% remaining of 5,000 mAh = 2,000 mAh remaining
        // Charging at 2,000 mA (2,000,000 uA) => 1.0 hour = 60 minutes
        val eta = BatteryMetricsCalculator.estimateMinutesToFull(
            status = ChargeState.CHARGING,
            levelPercent = 60,
            currentAbsUa = 2_000_000L,
            chargeCounterUah = -1,
            fullCapacityMah = 5_000
        )
        assertEquals(60, eta)
    }

    @Test
    fun estimateMinutesToFull_handlesDischargingFullAndTinyCurrent() {
        assertNull(
            BatteryMetricsCalculator.estimateMinutesToFull(
                status = ChargeState.DISCHARGING,
                levelPercent = 50,
                currentAbsUa = 2_000_000L,
                chargeCounterUah = 2_000_000,
                fullCapacityMah = 4_500
            )
        )
        assertEquals(
            0,
            BatteryMetricsCalculator.estimateMinutesToFull(
                status = ChargeState.FULL,
                levelPercent = 100,
                currentAbsUa = 100_000L,
                chargeCounterUah = 4_500_000,
                fullCapacityMah = 4_500
            )
        )
        assertNull(
            BatteryMetricsCalculator.estimateMinutesToFull(
                status = ChargeState.CHARGING,
                levelPercent = 50,
                currentAbsUa = 10_000L, // 10 mA below 50 mA floor
                chargeCounterUah = -1,
                fullCapacityMah = 4_500
            )
        )
    }

    @Test
    fun integrateEnergyWh_computesTrapezoidalAreaAccurately() {
        val hourMs = 3_600_000L

        // Constant 20 W for 1 hour = 20.0 Wh
        val constantSamples = listOf(
            EnergySamplePoint(0L, 20_000L),
            EnergySamplePoint(hourMs / 2, 20_000L),
            EnergySamplePoint(hourMs, 20_000L)
        )
        assertEquals(20.0, BatteryMetricsCalculator.integrateEnergyWh(constantSamples), 0.001)

        // Ramp: 10 W -> 30 W over 30 min (avg 20 W * 0.5 h = 10 Wh),
        // then 30 W -> 10 W over 30 min (avg 20 W * 0.5 h = 10 Wh) => 20.0 Wh
        val rampSamples = listOf(
            EnergySamplePoint(hourMs, 10_000L),      // Intentionally unsorted
            EnergySamplePoint(0L, 10_000L),
            EnergySamplePoint(hourMs / 2, 30_000L)
        )
        assertEquals(20.0, BatteryMetricsCalculator.integrateEnergyWh(rampSamples), 0.001)

        // Single sample returns 0.0 Wh
        assertEquals(0.0, BatteryMetricsCalculator.integrateEnergyWh(listOf(EnergySamplePoint(0L, 25_000L))), 0.0001)
    }

    @Test
    fun temperatureConversions_areAccurate() {
        assertEquals(36.5f, BatteryMetricsCalculator.tenthsCelsiusToCelsius(365), 0.001f)
        assertEquals(97.7f, BatteryMetricsCalculator.celsiusToFahrenheit(36.5f), 0.05f)
    }

    @Test
    fun chargerSummaryAggregation_groupsByLabelAndComputesStats() {
        val sessions = listOf(
            SessionEntity(
                id = 1,
                chargerLabel = "65W 原装",
                startTime = 1_000L,
                endTime = 2_000L,
                startLevel = 20,
                endLevel = 80,
                avgPowerMw = 30_000L,
                peakPowerMw = 55_000L,
                energyWh = 12.0,
                avgTempC = 37.0f,
                maxTempC = 40.0f,
                sampleCount = 20
            ),
            SessionEntity(
                id = 2,
                chargerLabel = "65W 原装",
                startTime = 5_000L,
                endTime = 6_000L,
                startLevel = 15,
                endLevel = 85,
                avgPowerMw = 34_000L,
                peakPowerMw = 58_000L,
                energyWh = 14.0,
                avgTempC = 39.0f,
                maxTempC = 42.0f,
                sampleCount = 25
            ),
            SessionEntity(
                id = 3,
                chargerLabel = "旧 18W",
                startTime = 3_000L,
                endTime = 4_000L,
                startLevel = 30,
                endLevel = 70,
                avgPowerMw = 14_000L,
                peakPowerMw = 16_000L,
                energyWh = 8.0,
                avgTempC = 34.0f,
                maxTempC = 36.0f,
                sampleCount = 30
            )
        )

        val summaries = ChargingRepository.computeChargerSummaries(sessions)
        assertEquals(2, summaries.size)
        val fast = summaries.first { it.chargerLabel == "65W 原装" }
        assertEquals(2, fast.sessionCount)
        assertEquals(32_000L, fast.avgPowerMw)
        assertEquals(58_000L, fast.peakPowerMw)
        assertEquals(13.0, fast.avgEnergyWh, 0.001)
        assertEquals(42.0f, fast.maxTempC, 0.01f)
    }

    @Test
    fun csvExporter_includesBomAndEscapesCommas() {
        val csv = CsvExporter.buildSessionsCsv(
            listOf(
                SessionEntity(
                    id = 1,
                    chargerLabel = "GaN 65W, C1口",
                    startTime = 0L,
                    endTime = 60_000L,
                    startLevel = 20,
                    endLevel = 25,
                    avgPowerMw = 25_000L,
                    peakPowerMw = 30_000L,
                    energyWh = 0.417,
                    avgTempC = 35.5f,
                    maxTempC = 36.2f,
                    sampleCount = 10
                )
            )
        )
        assertTrue(csv.startsWith("\uFEFFID,ChargerLabel"))
        assertTrue(csv.contains("\"GaN 65W, C1口\""))
    }
}
