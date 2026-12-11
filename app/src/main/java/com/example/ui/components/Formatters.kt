package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.domain.BatteryMetricsCalculator
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import com.example.model.TemperatureUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun formatTemperature(tempC: Float, unit: TemperatureUnit): String {
    return when (unit) {
        TemperatureUnit.CELSIUS -> stringResource(R.string.monitor_temp_c_format, tempC)
        TemperatureUnit.FAHRENHEIT -> stringResource(
            R.string.monitor_temp_f_format,
            BatteryMetricsCalculator.celsiusToFahrenheit(tempC)
        )
    }
}

@Composable
fun formatChargeState(status: ChargeState): String = when (status) {
    ChargeState.CHARGING -> stringResource(R.string.status_charging)
    ChargeState.DISCHARGING -> stringResource(R.string.status_discharging)
    ChargeState.FULL -> stringResource(R.string.status_full)
    ChargeState.NOT_CHARGING -> stringResource(R.string.status_not_charging)
    ChargeState.UNKNOWN -> stringResource(R.string.status_unknown)
}

@Composable
fun formatEtaText(snapshot: BatterySnapshot): String {
    return when {
        snapshot.status == ChargeState.FULL || snapshot.levelPercent >= 100 ->
            stringResource(R.string.monitor_eta_full)
        snapshot.status != ChargeState.CHARGING ->
            stringResource(R.string.monitor_eta_not_charging)
        snapshot.estimatedMinutesToFull == null ->
            stringResource(R.string.monitor_eta_unavailable)
        snapshot.estimatedMinutesToFull <= 0 ->
            stringResource(R.string.monitor_eta_less_than_min)
        else -> formatDurationMinutes(snapshot.estimatedMinutesToFull)
    }
}

@Composable
fun formatDurationMinutes(totalMinutes: Int): String {
    val safeMinutes = totalMinutes.coerceAtLeast(0)
    if (safeMinutes == 0) return stringResource(R.string.monitor_eta_less_than_min)
    val hours = safeMinutes / 60
    val mins = safeMinutes % 60
    return if (hours > 0) {
        stringResource(R.string.monitor_eta_hours_mins, hours, mins)
    } else {
        stringResource(R.string.monitor_eta_mins_only, mins)
    }
}

fun formatTimestampShort(timestampMs: Long): String {
    val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    return formatter.format(Date(timestampMs))
}
