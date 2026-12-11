package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionEntity
import com.example.data.repository.ChargingRepository
import com.example.domain.CsvExporter
import com.example.model.ChargerSummary
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class RecordsTab {
    SESSIONS,
    CHARGERS
}

class RecordsViewModel(
    private val repository: ChargingRepository
) : ViewModel() {

    val allSessions: StateFlow<List<SessionEntity>> = repository.allSessions
    val chargerSummaries: StateFlow<List<ChargerSummary>> = repository.chargerSummaries
    val recentChargerLabels: StateFlow<List<String>> = repository.recentChargerLabels
    val userPreferences: StateFlow<UserPreferences> = repository.userPreferences
    val activeSession: StateFlow<SessionEntity?> = repository.activeSession

    private val _selectedTab = MutableStateFlow(RecordsTab.SESSIONS)
    val selectedTab: StateFlow<RecordsTab> = _selectedTab.asStateFlow()

    private val _compareMode = MutableStateFlow(false)
    val compareMode: StateFlow<Boolean> = _compareMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<List<Long>>(emptyList())
    val selectedIds: StateFlow<List<Long>> = _selectedIds.asStateFlow()

    private val _showCompareSheet = MutableStateFlow(false)
    val showCompareSheet: StateFlow<Boolean> = _showCompareSheet.asStateFlow()

    fun selectTab(tab: RecordsTab) {
        _selectedTab.value = tab
        if (tab != RecordsTab.SESSIONS) {
            exitCompareMode()
        }
    }

    fun toggleCompareMode() {
        if (_compareMode.value) {
            exitCompareMode()
        } else {
            _selectedTab.value = RecordsTab.SESSIONS
            _compareMode.value = true
            _selectedIds.value = emptyList()
        }
    }

    fun exitCompareMode() {
        _compareMode.value = false
        _selectedIds.value = emptyList()
        _showCompareSheet.value = false
    }

    fun toggleSessionSelection(sessionId: Long) {
        val current = _selectedIds.value
        _selectedIds.value = when {
            sessionId in current -> current - sessionId
            current.size < 2 -> current + sessionId
            else -> listOf(current[1], sessionId)
        }
    }

    fun openCompareSheet() {
        if (_selectedIds.value.size == 2) {
            _showCompareSheet.value = true
        }
    }

    fun dismissCompareSheet() {
        _showCompareSheet.value = false
    }

    fun getSelectedPair(): Pair<SessionEntity, SessionEntity>? {
        val ids = _selectedIds.value
        if (ids.size != 2) return null
        val map = allSessions.value.associateBy { it.id }
        val first = map[ids[0]] ?: return null
        val second = map[ids[1]] ?: return null
        return first to second
    }

    fun renameSession(sessionId: Long, newLabel: String) {
        viewModelScope.launch {
            repository.renameSessionLabel(sessionId, newLabel)
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            _selectedIds.value = _selectedIds.value - sessionId
            repository.deleteSession(sessionId)
        }
    }

    fun clearAllSessions() {
        viewModelScope.launch {
            exitCompareMode()
            repository.clearAllSessions()
        }
    }

    fun buildExportCsv(): String {
        return CsvExporter.buildSessionsCsv(allSessions.value)
    }
}
