package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SessionEntity
import com.example.domain.BatteryMetricsCalculator
import com.example.model.TemperatureUnit
import com.example.ui.theme.LocalChargeLensColors
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionCompareSheet(
    sessionA: SessionEntity,
    sessionB: SessionEntity,
    tempUnit: TemperatureUnit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extendedColors = LocalChargeLensColors.current

    val durationMinA = (((sessionA.endTime ?: System.currentTimeMillis()) - sessionA.startTime)
        .coerceAtLeast(0L) / 60_000L).toInt()
    val durationMinB = (((sessionB.endTime ?: System.currentTimeMillis()) - sessionB.startTime)
        .coerceAtLeast(0L) / 60_000L).toInt()

    val avgPowerWA = sessionA.avgPowerMw / 1000.0
    val avgPowerWB = sessionB.avgPowerMw / 1000.0
    val peakPowerWA = sessionA.peakPowerMw / 1000.0
    val peakPowerWB = sessionB.peakPowerMw / 1000.0

    val avgTempA = if (tempUnit == TemperatureUnit.CELSIUS) sessionA.avgTempC
    else BatteryMetricsCalculator.celsiusToFahrenheit(sessionA.avgTempC)
    val avgTempB = if (tempUnit == TemperatureUnit.CELSIUS) sessionB.avgTempC
    else BatteryMetricsCalculator.celsiusToFahrenheit(sessionB.avgTempC)

    val maxTempA = if (tempUnit == TemperatureUnit.CELSIUS) sessionA.maxTempC
    else BatteryMetricsCalculator.celsiusToFahrenheit(sessionA.maxTempC)
    val maxTempB = if (tempUnit == TemperatureUnit.CELSIUS) sessionB.maxTempC
    else BatteryMetricsCalculator.celsiusToFahrenheit(sessionB.maxTempC)
    val tempSymbol = if (tempUnit == TemperatureUnit.CELSIUS) "°C" else "°F"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.compare_sheet_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Header cards for A and B
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CompareHeaderPill(
                    slotLabel = stringResource(R.string.compare_slot_a),
                    chargerLabel = sessionA.chargerLabel,
                    timestamp = formatTimestampShort(sessionA.startTime),
                    accent = extendedColors.chargingAccent,
                    modifier = Modifier.weight(1f)
                )
                CompareHeaderPill(
                    slotLabel = stringResource(R.string.compare_slot_b),
                    chargerLabel = sessionB.chargerLabel,
                    timestamp = formatTimestampShort(sessionB.startTime),
                    accent = extendedColors.chargingAccentSecondary,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            CompareMetricRow(
                label = stringResource(R.string.records_metric_avg_power),
                valueA = String.format(Locale.US, "%.1f W", avgPowerWA),
                valueB = String.format(Locale.US, "%.1f W", avgPowerWB),
                deltaText = formatSignedDelta(avgPowerWA - avgPowerWB, "%.1f W"),
                aIsBetter = avgPowerWA > avgPowerWB,
                isTie = abs(avgPowerWA - avgPowerWB) < 0.05
            )
            HorizontalDivider(color = extendedColors.cardBorder)

            CompareMetricRow(
                label = stringResource(R.string.records_metric_peak_power),
                valueA = String.format(Locale.US, "%.1f W", peakPowerWA),
                valueB = String.format(Locale.US, "%.1f W", peakPowerWB),
                deltaText = formatSignedDelta(peakPowerWA - peakPowerWB, "%.1f W"),
                aIsBetter = peakPowerWA > peakPowerWB,
                isTie = abs(peakPowerWA - peakPowerWB) < 0.05
            )
            HorizontalDivider(color = extendedColors.cardBorder)

            CompareMetricRow(
                label = stringResource(R.string.records_metric_energy),
                valueA = String.format(Locale.US, "%.2f Wh", sessionA.energyWh),
                valueB = String.format(Locale.US, "%.2f Wh", sessionB.energyWh),
                deltaText = formatSignedDelta(sessionA.energyWh - sessionB.energyWh, "%.2f Wh"),
                aIsBetter = sessionA.energyWh > sessionB.energyWh,
                isTie = abs(sessionA.energyWh - sessionB.energyWh) < 0.01
            )
            HorizontalDivider(color = extendedColors.cardBorder)

            CompareMetricRow(
                label = stringResource(R.string.records_metric_avg_temp),
                valueA = String.format(Locale.US, "%.1f %s", avgTempA, tempSymbol),
                valueB = String.format(Locale.US, "%.1f %s", avgTempB, tempSymbol),
                deltaText = formatSignedDelta((avgTempA - avgTempB).toDouble(), "%.1f $tempSymbol"),
                aIsBetter = avgTempA < avgTempB, // Lower temp is better
                isTie = abs(avgTempA - avgTempB) < 0.1f
            )
            HorizontalDivider(color = extendedColors.cardBorder)

            CompareMetricRow(
                label = stringResource(R.string.records_metric_max_temp),
                valueA = String.format(Locale.US, "%.1f %s", maxTempA, tempSymbol),
                valueB = String.format(Locale.US, "%.1f %s", maxTempB, tempSymbol),
                deltaText = formatSignedDelta((maxTempA - maxTempB).toDouble(), "%.1f $tempSymbol"),
                aIsBetter = maxTempA < maxTempB, // Lower peak temp is better
                isTie = abs(maxTempA - maxTempB) < 0.1f
            )
            HorizontalDivider(color = extendedColors.cardBorder)

            CompareMetricRow(
                label = stringResource(R.string.records_metric_duration),
                valueA = formatDurationMinutes(durationMinA),
                valueB = formatDurationMinutes(durationMinB),
                deltaText = formatSignedDelta((durationMinA - durationMinB).toDouble(), "%.0f min"),
                aIsBetter = durationMinA < durationMinB,
                isTie = durationMinA == durationMinB
            )
            HorizontalDivider(color = extendedColors.cardBorder)

            CompareMetricRow(
                label = stringResource(R.string.records_metric_level_gain),
                valueA = stringResource(R.string.records_level_change_format, sessionA.startLevel, sessionA.endLevel),
                valueB = stringResource(R.string.records_level_change_format, sessionB.startLevel, sessionB.endLevel),
                deltaText = formatSignedDelta(
                    ((sessionA.endLevel - sessionA.startLevel) - (sessionB.endLevel - sessionB.startLevel)).toDouble(),
                    "%.0f%%"
                ),
                aIsBetter = (sessionA.endLevel - sessionA.startLevel) > (sessionB.endLevel - sessionB.startLevel),
                isTie = (sessionA.endLevel - sessionA.startLevel) == (sessionB.endLevel - sessionB.startLevel)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("close_compare_sheet_button")
            ) {
                Text(text = stringResource(R.string.compare_close))
            }
        }
    }
}

@Composable
private fun CompareHeaderPill(
    slotLabel: String,
    chargerLabel: String,
    timestamp: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = slotLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = chargerLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timestamp,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompareMetricRow(
    label: String,
    valueA: String,
    valueB: String,
    deltaText: String,
    aIsBetter: Boolean,
    isTie: Boolean
) {
    val extendedColors = LocalChargeLensColors.current
    val deltaColor = when {
        isTie -> MaterialTheme.colorScheme.onSurfaceVariant
        aIsBetter -> extendedColors.positiveDelta
        else -> extendedColors.negativeDelta
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = deltaColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = deltaColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = valueA,
                style = MaterialTheme.typography.titleSmall,
                color = if (!isTie && aIsBetter) extendedColors.positiveDelta else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (!isTie && aIsBetter) FontWeight.Bold else FontWeight.Medium
            )
            Text(
                text = valueB,
                style = MaterialTheme.typography.titleSmall,
                color = if (!isTie && !aIsBetter) extendedColors.positiveDelta else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (!isTie && !aIsBetter) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

private fun formatSignedDelta(delta: Double, pattern: String): String {
    val prefix = when {
        delta > 0.0 -> "+"
        delta < 0.0 -> "-"
        else -> ""
    }
    return prefix + String.format(Locale.US, pattern, abs(delta))
}
