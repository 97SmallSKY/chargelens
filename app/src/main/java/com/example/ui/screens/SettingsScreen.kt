package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.TemperatureUnit
import com.example.ui.theme.LocalChargeLensColors
import com.example.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val systemCapacity = viewModel.systemCapacity
    val extendedColors = LocalChargeLensColors.current

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    var showCapacityDialog by remember { mutableStateOf(false) }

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
            item(key = "title") {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Section 1: Monitoring & Notifications
            item(key = "section_monitoring") {
                SettingsSectionCard(title = stringResource(R.string.settings_section_monitoring)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_guard_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_guard_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = prefs.backgroundGuardEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setBackgroundGuardEnabled(context, enabled)
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.testTag("settings_background_guard_switch")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 14.dp),
                        color = extendedColors.cardBorder
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_battery_opt_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_battery_opt_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val unavailableMsg = stringResource(R.string.settings_battery_opt_unavailable)
                        OutlinedButton(
                            onClick = {
                                val opened = runCatching {
                                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    context.startActivity(intent)
                                    true
                                }.getOrDefault(false)
                                if (!opened) {
                                    Toast.makeText(context, unavailableMsg, Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.testTag("open_battery_opt_settings_button")
                        ) {
                            Text(text = stringResource(R.string.settings_battery_opt_btn))
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 14.dp),
                        color = extendedColors.cardBorder
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_notif_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_notif_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = prefs.notificationsEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setNotificationsEnabled(enabled)
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.testTag("settings_notifications_switch")
                        )
                    }

                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extendedColors.thermalWarningContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_notif_permission_missing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extendedColors.onThermalWarningContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    modifier = Modifier.testTag("request_notif_permission_button")
                                ) {
                                    Text(text = stringResource(R.string.settings_notif_request_btn))
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 14.dp),
                        color = extendedColors.cardBorder
                    )

                    Text(
                        text = stringResource(R.string.settings_interval_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_interval_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val intervals = listOf(
                        3 to stringResource(R.string.settings_interval_3s),
                        5 to stringResource(R.string.settings_interval_5s),
                        10 to stringResource(R.string.settings_interval_10s)
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        intervals.forEachIndexed { idx, (sec, label) ->
                            SegmentedButton(
                                selected = prefs.samplingIntervalSec == sec,
                                onClick = { viewModel.setSamplingIntervalSec(sec) },
                                shape = SegmentedButtonDefaults.itemShape(idx, intervals.size),
                                modifier = Modifier.testTag("interval_option_${sec}s")
                            ) {
                                Text(text = label)
                            }
                        }
                    }
                }
            }

            // Section 2: Units & Rated Battery Capacity Calibration
            item(key = "section_units") {
                SettingsSectionCard(title = stringResource(R.string.settings_section_units)) {
                    Text(
                        text = stringResource(R.string.settings_temp_unit_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_temp_unit_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = prefs.temperatureUnit == TemperatureUnit.CELSIUS,
                            onClick = { viewModel.setTemperatureUnit(TemperatureUnit.CELSIUS) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.testTag("temp_unit_celsius")
                        ) {
                            Text(text = stringResource(R.string.settings_temp_celsius))
                        }
                        SegmentedButton(
                            selected = prefs.temperatureUnit == TemperatureUnit.FAHRENHEIT,
                            onClick = { viewModel.setTemperatureUnit(TemperatureUnit.FAHRENHEIT) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.testTag("temp_unit_fahrenheit")
                        ) {
                            Text(text = stringResource(R.string.settings_temp_fahrenheit))
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 14.dp),
                        color = extendedColors.cardBorder
                    )

                    Text(
                        text = stringResource(R.string.settings_capacity_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_capacity_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val effectiveMah = prefs.manualCapacityMah ?: systemCapacity.capacityMah
                    val sourceLabel = when {
                        prefs.manualCapacityMah != null ->
                            stringResource(R.string.settings_capacity_source_manual)
                        systemCapacity.isSystemDetected ->
                            stringResource(R.string.settings_capacity_source_system)
                        else ->
                            stringResource(R.string.settings_capacity_source_default)
                    }

                    Text(
                        text = stringResource(
                            R.string.settings_capacity_current_format,
                            effectiveMah,
                            sourceLabel
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = extendedColors.chargingAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showCapacityDialog = true },
                            modifier = Modifier.testTag("calibrate_capacity_button")
                        ) {
                            Text(text = stringResource(R.string.settings_capacity_edit_btn))
                        }
                        if (prefs.manualCapacityMah != null) {
                            TextButton(
                                onClick = { viewModel.setManualCapacityMah(null) },
                                modifier = Modifier.testTag("reset_capacity_button")
                            ) {
                                Text(text = stringResource(R.string.settings_capacity_reset_btn))
                            }
                        }
                    }
                }
            }

            // Section 3: Appearance (Follow System Dark Mode)
            item(key = "section_appearance") {
                SettingsSectionCard(title = stringResource(R.string.settings_section_appearance)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_dark_mode_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_dark_mode_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.settings_dark_mode_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Section 4: How to improve measurement accuracy
            item(key = "section_accuracy") {
                SettingsSectionCard(title = stringResource(R.string.settings_section_accuracy)) {
                    AccuracyTipBlock(
                        title = stringResource(R.string.settings_accuracy_tip_1_title),
                        body = stringResource(R.string.settings_accuracy_tip_1_body)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = extendedColors.cardBorder
                    )
                    AccuracyTipBlock(
                        title = stringResource(R.string.settings_accuracy_tip_2_title),
                        body = stringResource(R.string.settings_accuracy_tip_2_body)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = extendedColors.cardBorder
                    )
                    AccuracyTipBlock(
                        title = stringResource(R.string.settings_accuracy_tip_3_title),
                        body = stringResource(R.string.settings_accuracy_tip_3_body)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = extendedColors.cardBorder
                    )
                    AccuracyTipBlock(
                        title = stringResource(R.string.settings_accuracy_tip_4_title),
                        body = stringResource(R.string.settings_accuracy_tip_4_body)
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showCapacityDialog) {
        CapacityCalibrationDialog(
            initialMah = prefs.manualCapacityMah ?: systemCapacity.capacityMah,
            onDismiss = { showCapacityDialog = false },
            onSave = { value ->
                viewModel.setManualCapacityMah(value)
                showCapacityDialog = false
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val extendedColors = LocalChargeLensColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = extendedColors.chargingAccent,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extendedColors.cardBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun AccuracyTipBlock(
    title: String,
    body: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CapacityCalibrationDialog(
    initialMah: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var input by remember { mutableStateOf(initialMah.toString()) }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_capacity_dialog_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { raw ->
                    input = raw.filter { it.isDigit() }
                    isError = false
                },
                singleLine = true,
                isError = isError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = { Text(text = stringResource(R.string.settings_capacity_dialog_hint)) },
                supportingText = if (isError) {
                    { Text(text = stringResource(R.string.settings_capacity_dialog_error)) }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capacity_input_field")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = input.toIntOrNull()
                    if (parsed == null || parsed !in 1_000..15_000) {
                        isError = true
                    } else {
                        onSave(parsed)
                    }
                },
                modifier = Modifier.testTag("save_capacity_button")
            ) {
                Text(text = stringResource(R.string.settings_capacity_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    )
}
