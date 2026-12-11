package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ChargingRepository
import com.example.model.DetectedCapacity
import com.example.model.TemperatureUnit
import com.example.model.UserPreferences
import com.example.service.ChargingMonitorService
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: ChargingRepository
) : ViewModel() {

    val userPreferences: StateFlow<UserPreferences> = repository.userPreferences
    val systemCapacity: DetectedCapacity = repository.systemCapacity

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
        }
    }

    fun setBackgroundGuardEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            repository.setBackgroundGuardEnabled(enabled)
            if (enabled) {
                ChargingMonitorService.startBackgroundGuard(context.applicationContext)
            } else if (repository.activeSession.value == null) {
                ChargingMonitorService.stopService(context.applicationContext)
            }
        }
    }

    fun setSamplingIntervalSec(seconds: Int) {
        viewModelScope.launch {
            repository.setSamplingIntervalSec(seconds)
        }
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        viewModelScope.launch {
            repository.setTemperatureUnit(unit)
        }
    }

    fun setManualCapacityMah(capacityMah: Int?) {
        viewModelScope.launch {
            repository.setManualCapacityMah(capacityMah)
        }
    }
}

class ChargeLensViewModelFactory(
    private val repository: ChargingRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(MonitorViewModel::class.java) ->
            MonitorViewModel(repository) as T
        modelClass.isAssignableFrom(RecordsViewModel::class.java) ->
            RecordsViewModel(repository) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(repository) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
