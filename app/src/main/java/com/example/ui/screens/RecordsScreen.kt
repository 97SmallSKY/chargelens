package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SessionEntity
import com.example.model.ChargerSummary
import com.example.model.TemperatureUnit
import com.example.ui.components.ChargerLabelDialog
import com.example.ui.components.SessionCompareSheet
import com.example.ui.components.formatDurationMinutes
import com.example.ui.components.formatTemperature
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.LocalChargeLensColors
import com.example.ui.viewmodel.RecordsTab
import com.example.ui.viewmodel.RecordsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordsScreen(
    viewModel: RecordsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val sessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val summaries by viewModel.chargerSummaries.collectAsStateWithLifecycle()
    val recentLabels by viewModel.recentChargerLabels.collectAsStateWithLifecycle()
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val compareMode by viewModel.compareMode.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val showCompareSheet by viewModel.showCompareSheet.collectAsStateWithLifecycle()

    var pendingDeleteSession by remember { mutableStateOf<SessionEntity?>(null) }
    var pendingRenameSession by remember { mutableStateOf<SessionEntity?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    val exportSuccessMsg = stringResource(R.string.records_export_success)
    val exportEmptyMsg = stringResource(R.string.records_export_empty)

    // SAF zero-permission CSV export
    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val csv = viewModel.buildExportCsv()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("OutputStream unavailable")
                }
            }
            if (result.isSuccess) {
                snackbarHostState.showSnackbar(exportSuccessMsg)
            } else {
                val errText = context.getString(
                    R.string.records_export_failed,
                    result.exceptionOrNull()?.localizedMessage ?: ""
                )
                snackbarHostState.showSnackbar(errText)
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Top Header & Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.records_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (sessions.size >= 2) {
                        IconButton(
                            onClick = { viewModel.toggleCompareMode() },
                            modifier = Modifier.testTag("toggle_compare_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CompareArrows,
                                contentDescription = stringResource(R.string.records_action_compare),
                                tint = if (compareMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (sessions.isEmpty()) {
                                scope.launch { snackbarHostState.showSnackbar(exportEmptyMsg) }
                            } else {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                val fileName = context.getString(R.string.records_csv_default_filename, stamp)
                                createCsvLauncher.launch(fileName)
                            }
                        },
                        modifier = Modifier.testTag("export_csv_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = stringResource(R.string.records_action_export_csv),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (sessions.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearAllDialog = true },
                            modifier = Modifier.testTag("clear_all_sessions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.records_action_clear_all),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // View Mode Switcher: All Sessions vs Charger Aggregation
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                SegmentedButton(
                    selected = selectedTab == RecordsTab.SESSIONS,
                    onClick = { viewModel.selectTab(RecordsTab.SESSIONS) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("tab_all_sessions")
                ) {
                    Text(text = stringResource(R.string.records_tab_sessions))
                }
                SegmentedButton(
                    selected = selectedTab == RecordsTab.CHARGERS,
                    onClick = { viewModel.selectTab(RecordsTab.CHARGERS) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("tab_charger_summary")
                ) {
                    Text(text = stringResource(R.string.records_tab_chargers))
                }
            }

            // Compare Mode Action Banner
            AnimatedVisibility(visible = compareMode && selectedTab == RecordsTab.SESSIONS) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.records_compare_hint, selectedIds.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.openCompareSheet() },
                            enabled = selectedIds.size == 2,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_compare_sheet_button")
                        ) {
                            Text(
                                text = stringResource(R.string.records_compare_now),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (selectedTab) {
                RecordsTab.SESSIONS -> {
                    if (sessions.isEmpty()) {
                        EmptyRecordsPlaceholder(
                            title = stringResource(R.string.records_empty_title),
                            description = stringResource(R.string.records_empty_desc)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(sessions, key = { it.id }) { session ->
                                SessionRecordCard(
                                    session = session,
                                    isActive = activeSession?.id == session.id,
                                    tempUnit = prefs.temperatureUnit,
                                    compareMode = compareMode,
                                    isSelected = session.id in selectedIds,
                                    onToggleSelect = { viewModel.toggleSessionSelection(session.id) },
                                    onRenameClick = { pendingRenameSession = session },
                                    onDeleteClick = { pendingDeleteSession = session }
                                )
                            }
                        }
                    }
                }

                RecordsTab.CHARGERS -> {
                    if (summaries.isEmpty()) {
                        EmptyRecordsPlaceholder(
                            title = stringResource(R.string.records_charger_empty_title),
                            description = stringResource(R.string.records_charger_empty_desc)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(summaries, key = { it.chargerLabel }) { summary ->
                                ChargerSummaryCard(
                                    summary = summary,
                                    tempUnit = prefs.temperatureUnit
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    if (showCompareSheet) {
        val pair = viewModel.getSelectedPair()
        if (pair != null) {
            SessionCompareSheet(
                sessionA = pair.first,
                sessionB = pair.second,
                tempUnit = prefs.temperatureUnit,
                onDismiss = { viewModel.dismissCompareSheet() }
            )
        }
    }

    pendingRenameSession?.let { target ->
        ChargerLabelDialog(
            recentLabels = recentLabels,
            initialLabel = target.chargerLabel,
            titleRes = R.string.dialog_rename_title,
            confirmButtonRes = R.string.dialog_rename_confirm,
            onDismiss = { pendingRenameSession = null },
            onConfirm = { newLabel ->
                viewModel.renameSession(target.id, newLabel)
                pendingRenameSession = null
            }
        )
    }

    pendingDeleteSession?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSession = null },
            title = { Text(text = stringResource(R.string.records_confirm_delete_title)) },
            text = {
                Text(text = stringResource(R.string.records_confirm_delete_desc, target.chargerLabel))
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSession(target.id)
                        pendingDeleteSession = null
                    },
                    modifier = Modifier.testTag("confirm_delete_single_button")
                ) {
                    Text(text = stringResource(R.string.records_confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSession = null }) {
                    Text(text = stringResource(R.string.dialog_cancel))
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(text = stringResource(R.string.records_confirm_clear_title)) },
            text = { Text(text = stringResource(R.string.records_confirm_clear_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllSessions()
                        showClearAllDialog = false
                    },
                    modifier = Modifier.testTag("confirm_clear_all_button")
                ) {
                    Text(text = stringResource(R.string.records_confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(text = stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun SessionRecordCard(
    session: SessionEntity,
    isActive: Boolean,
    tempUnit: TemperatureUnit,
    compareMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val extendedColors = LocalChargeLensColors.current
    val durationMin = (((session.endTime ?: System.currentTimeMillis()) - session.startTime)
        .coerceAtLeast(0L) / 60_000L).toInt()

    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        extendedColors.cardBorder
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (compareMode) {
                    Modifier.clickable(onClick = onToggleSelect)
                } else {
                    Modifier
                }
            )
            .testTag("session_card_${session.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (compareMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelect() },
                            modifier = Modifier.testTag("compare_checkbox_${session.id}")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = session.chargerLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isActive) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = extendedColors.chargingAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.records_session_active_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extendedColors.chargingAccent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${formatTimestampShort(session.startTime)} · ${formatDurationMinutes(durationMin)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = stringResource(
                            R.string.records_level_change_format,
                            session.startLevel,
                            session.endLevel
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (!compareMode) {
                    IconButton(
                        onClick = onRenameClick,
                        modifier = Modifier.testTag("rename_session_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.records_rename_single_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.testTag("delete_session_${session.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.records_delete_single_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_avg_power),
                    value = stringResource(R.string.records_power_w_format, session.avgPowerMw / 1000.0),
                    highlight = true,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_peak_power),
                    value = stringResource(R.string.records_power_w_format, session.peakPowerMw / 1000.0),
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_energy),
                    value = stringResource(R.string.records_energy_wh_format, session.energyWh),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_avg_temp),
                    value = formatTemperature(session.avgTempC, tempUnit),
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_max_temp),
                    value = formatTemperature(session.maxTempC, tempUnit),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ChargerSummaryCard(
    summary: ChargerSummary,
    tempUnit: TemperatureUnit
) {
    val extendedColors = LocalChargeLensColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extendedColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = stringResource(R.string.cd_charger_icon),
                        tint = extendedColors.chargingAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = summary.chargerLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.records_session_count_format, summary.sessionCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_avg_power),
                    value = stringResource(R.string.records_power_w_format, summary.avgPowerW),
                    highlight = true,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_peak_power),
                    value = stringResource(R.string.records_power_w_format, summary.peakPowerW),
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_energy),
                    value = stringResource(R.string.records_energy_wh_format, summary.avgEnergyWh),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_avg_temp),
                    value = formatTemperature(summary.avgTempC, tempUnit),
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCell(
                    label = stringResource(R.string.records_metric_max_temp),
                    value = formatTemperature(summary.maxTempC, tempUnit),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MetricMiniCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val extendedColors = LocalChargeLensColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlight) extendedColors.chargingAccent else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyRecordsPlaceholder(
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
