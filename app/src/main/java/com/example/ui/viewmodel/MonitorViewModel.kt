package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionEntity
import com.example.data.repository.ChargingRepository
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import com.example.model.PowerPoint
import com.example.model.UserPreferences
import com.example.service.ChargingMonitorService
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MonitorViewModel(
    private val repository: ChargingRepository
) : ViewModel() {

    val liveSnapshot: StateFlow<BatterySnapshot> = repository.liveSnapshot
    val recentPowerHistory: StateFlow<List<PowerPoint>> = repository.recentPowerHistory
    val activeSession: StateFlow<SessionEntity?> = repository.activeSession
    val userPreferences: StateFlow<UserPreferences> = repository.userPreferences
    val recentChargerLabels: StateFlow<List<String>> = repository.recentChargerLabels
    val notificationDegraded: StateFlow<Boolean> = repository.notificationDegraded

    fun startRecordingSession(
        context: Context,
        chargerLabel: String,
        hasNotificationPermission: Boolean
    ) {
        val currentSnapshot = liveSnapshot.value
        if (currentSnapshot.status != ChargeState.CHARGING) return

        repository.setNotificationDegraded(!hasNotificationPermission)

        viewModelScope.launch {
            val session = repository.startSession(chargerLabel, currentSnapshot)
            // Always run Foreground Service for active charging sessions so background/screen-off
            // sampling never drops samples (OS hides notification silently if permission denied).
            ChargingMonitorService.startSession(context.applicationContext, session.chargerLabel)
        }
    }

    fun renameActiveSession(context: Context, newLabel: String) {
        val current = activeSession.value ?: return
        viewModelScope.launch {
            repository.renameSessionLabel(current.id, newLabel)
            ChargingMonitorService.refreshChargerLabel(context.applicationContext, newLabel)
        }
    }

    fun stopRecordingSession(context: Context) {
        if (ChargingMonitorService.isRunning) {
            ChargingMonitorService.stopSession(context.applicationContext)
        } else {
            viewModelScope.launch {
                repository.stopActiveSession()
            }
        }
    }

    fun updateNotificationPermissionState(granted: Boolean) {
        repository.setNotificationDegraded(!granted)
    }
}
