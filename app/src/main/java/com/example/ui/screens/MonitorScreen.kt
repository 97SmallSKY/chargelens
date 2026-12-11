package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ChargeState
import com.example.ui.components.BatteryPowerGauge
import com.example.ui.components.ChargerLabelDialog
import com.example.ui.components.PowerTrendChart
import com.example.ui.components.formatEtaText
import com.example.ui.components.formatTemperature
import com.example.ui.theme.LocalChargeLensColors
import com.example.ui.viewmodel.MonitorViewModel

@Composable
fun MonitorScreen(
    viewModel: MonitorViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snapshot by viewModel.liveSnapshot.collectAsStateWithLifecycle()
    val powerHistory by viewModel.recentPowerHistory.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val recentLabels by viewModel.recentChargerLabels.collectAsStateWithLifecycle()
    val notificationDegraded by viewModel.notificationDegraded.collectAsStateWithLifecycle()

    val extendedColors = LocalChargeLensColors.current
    var showLabelDialog by remember { mutableStateOf(false) }
    var showRenameActiveDialog by remember { mutableStateOf(false) }

    val checkNotificationPermission: () -> Boolean = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.updateNotificationPermissionState(granted)
        showLabelDialog = true
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.monitor_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.monitor_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (prefs.backgroundGuardEnabled) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extendedColors.chargingAccent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = stringResource(R.string.monitor_guard_active_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extendedColors.chargingAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, extendedColors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = extendedColors.chargingAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${prefs.samplingIntervalSec}s",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Active Recording Banner
            item(key = "recording_banner") {
                AnimatedVisibility(visible = activeSession != null) {
                    activeSession?.let { session ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FiberManualRecord,
                                    contentDescription = null,
                                    tint = extendedColors.chargingAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(
                                            R.string.monitor_recording_banner,
                                            session.chargerLabel
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.monitor_recording_samples_format,
                                            session.sampleCount,
                                            session.energyWh
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                TextButton(
                                    onClick = { showRenameActiveDialog = true },
                                    modifier = Modifier.testTag("rename_active_session_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.records_rename_single_cd),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.monitor_rename_label_btn),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Graceful degradation notice when POST_NOTIFICATIONS is denied
            item(key = "degraded_notice") {
                AnimatedVisibility(visible = notificationDegraded && activeSession != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = extendedColors.thermalWarningContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.cd_info_icon),
                                tint = extendedColors.thermalWarning,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.monitor_notification_degraded_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = extendedColors.onThermalWarningContainer
                            )
                        }
                    }
                }
            }

            // Hero Circular Power Gauge
            item(key = "power_gauge") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BatteryPowerGauge(snapshot = snapshot)

                    if (snapshot.status == ChargeState.DISCHARGING) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.monitor_power_direction_discharge),
                            style = MaterialTheme.typography.bodySmall,
                            color = extendedColors.dischargingAccent
                        )
                    }
                }
            }

            // Primary Start/Stop Session CTA
            item(key = "session_cta") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (activeSession == null) {
                        val canStart = snapshot.status == ChargeState.CHARGING
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    prefs.notificationsEnabled &&
                                    !checkNotificationPermission()
                                ) {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                } else {
                                    showLabelDialog = true
                                }
                            },
                            enabled = canStart,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("start_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.monitor_start_session),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        if (!canStart) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.monitor_plug_in_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopRecordingSession(context) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("stop_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.monitor_stop_session),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // ETA Card with "估算值" annotation
            item(key = "eta_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extendedColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = extendedColors.chargingAccentSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.monitor_eta_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = extendedColors.thermalWarningContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.monitor_eta_estimated_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extendedColors.onThermalWarningContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatEtaText(snapshot),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 3-column Precision Metric Cards: Current, Voltage, Temperature
            item(key = "telemetry_grid") {
                val currentDisplay = if (snapshot.isApproximate) {
                    stringResource(R.string.monitor_current_approx_ma, snapshot.currentMa)
                } else {
                    stringResource(R.string.monitor_current_unit_ma, snapshot.currentMa)
                }
                val voltageDisplay = stringResource(R.string.monitor_voltage_unit_mv, snapshot.voltageMv)
                val tempDisplay = formatTemperature(snapshot.temperatureC, prefs.temperatureUnit)
                val tempAccent = when {
                    snapshot.temperatureC >= 44f -> extendedColors.dischargingAccent
                    snapshot.temperatureC >= 40f -> extendedColors.thermalWarning
                    else -> extendedColors.chargingAccent
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryTile(
                        label = stringResource(R.string.monitor_current_label),
                        value = currentDisplay,
                        icon = Icons.Outlined.Speed,
                        accentColor = extendedColors.chargingAccent,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = stringResource(R.string.monitor_voltage_label),
                        value = voltageDisplay,
                        icon = Icons.Outlined.ElectricBolt,
                        accentColor = extendedColors.chargingAccentSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = stringResource(R.string.monitor_temp_label),
                        value = tempDisplay,
                        icon = Icons.Outlined.DeviceThermostat,
                        accentColor = tempAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Charge Counter Status Row
            item(key = "charge_counter_row") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extendedColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.monitor_charge_counter_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (snapshot.chargeCounterAvailable) {
                                stringResource(
                                    R.string.monitor_mah_format,
                                    snapshot.chargeCounterUah / 1000
                                )
                            } else {
                                stringResource(R.string.monitor_charge_counter_unavailable)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 10-minute Hand-drawn Canvas Power Chart
            item(key = "power_chart") {
                PowerTrendChart(
                    points = powerHistory,
                    isCharging = snapshot.status == ChargeState.CHARGING || snapshot.status == ChargeState.FULL
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showLabelDialog) {
        ChargerLabelDialog(
            recentLabels = recentLabels,
            onDismiss = { showLabelDialog = false },
            onConfirm = { label ->
                showLabelDialog = false
                viewModel.startRecordingSession(
                    context = context,
                    chargerLabel = label,
                    hasNotificationPermission = checkNotificationPermission()
                )
            }
        )
    }

    if (showRenameActiveDialog) {
        activeSession?.let { current ->
            ChargerLabelDialog(
                recentLabels = recentLabels,
                initialLabel = current.chargerLabel,
                titleRes = R.string.dialog_rename_title,
                confirmButtonRes = R.string.dialog_rename_confirm,
                onDismiss = { showRenameActiveDialog = false },
                onConfirm = { newLabel ->
                    showRenameActiveDialog = false
                    viewModel.renameActiveSession(context, newLabel)
                }
            )
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalChargeLensColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
