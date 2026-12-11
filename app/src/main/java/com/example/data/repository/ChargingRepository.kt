package com.example.data.repository

import com.example.data.local.ChargeSessionDao
import com.example.data.local.PreferencesDataStore
import com.example.data.local.SampleEntity
import com.example.data.local.SessionEntity
import com.example.domain.BatteryMetricsCalculator
import com.example.domain.EnergySamplePoint
import com.example.model.BatterySnapshot
import com.example.model.ChargerSummary
import com.example.model.DetectedCapacity
import com.example.model.PowerPoint
import com.example.model.TemperatureUnit
import com.example.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max
import kotlin.math.roundToLong

class ChargingRepository(
    private val dao: ChargeSessionDao,
    private val preferencesDataStore: PreferencesDataStore,
    val systemCapacity: DetectedCapacity
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionMutex = Mutex()

    private val _liveSnapshot = MutableStateFlow(BatterySnapshot())
    val liveSnapshot: StateFlow<BatterySnapshot> = _liveSnapshot.asStateFlow()

    private val _recentPowerHistory = MutableStateFlow<List<PowerPoint>>(emptyList())
    val recentPowerHistory: StateFlow<List<PowerPoint>> = _recentPowerHistory.asStateFlow()

    private val _activeSession = MutableStateFlow<SessionEntity?>(null)
    val activeSession: StateFlow<SessionEntity?> = _activeSession.asStateFlow()

    private val _notificationDegraded = MutableStateFlow(false)
    val notificationDegraded: StateFlow<Boolean> = _notificationDegraded.asStateFlow()

    val userPreferences: StateFlow<UserPreferences> = preferencesDataStore.preferencesFlow
        .stateIn(
            scope = repoScope,
            started = SharingStarted.Eagerly,
            initialValue = UserPreferences()
        )

    val allSessions: StateFlow<List<SessionEntity>> = dao.observeAllSessions()
        .stateIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val recentChargerLabels: StateFlow<List<String>> = dao.observeRecentChargerLabels()
        .stateIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val chargerSummaries: StateFlow<List<ChargerSummary>> = dao.observeAllSessions()
        .map { sessions -> computeChargerSummaries(sessions) }
        .stateIn(
            scope = repoScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    // Active recording state (guarded by sessionMutex)
    private val pendingSamples = mutableListOf<SampleEntity>()
    private var lastDbFlushMs: Long = 0L
    private var lastSamplePoint: EnergySamplePoint? = null
    private var cumulativePowerMwSum: Double = 0.0
    private var cumulativeTempSum: Double = 0.0
    private var cumulativeEnergyWh: Double = 0.0
    private var peakPowerMw: Long = 0L
    private var maxTempC: Float = 0f
    private var totalSampleCount: Int = 0

    fun getEffectiveCapacityMah(): Int {
        return userPreferences.value.manualCapacityMah ?: systemCapacity.capacityMah
    }

    fun setNotificationDegraded(degraded: Boolean) {
        _notificationDegraded.value = degraded
    }

    /**
     * Updates live telemetry state and maintains the 10-minute rolling power chart buffer.
     */
    fun publishLiveSnapshot(snapshot: BatterySnapshot) {
        _liveSnapshot.value = snapshot
        val cutoffMs = snapshot.timestampMs - TEN_MINUTES_MS
        val updated = (_recentPowerHistory.value.filter { it.timestampMs >= cutoffMs } +
            PowerPoint(timestampMs = snapshot.timestampMs, powerW = snapshot.powerW))
            .takeLast(MAX_CHART_POINTS)
        _recentPowerHistory.value = updated
    }

    /**
     * Starts a new user-initiated charging session and writes the initial row + sample.
     */
    suspend fun startSession(chargerLabel: String, initialSnapshot: BatterySnapshot): SessionEntity {
        return sessionMutex.withLock {
            // Finalize any stale open session first
            finalizeActiveSessionLocked(initialSnapshot.timestampMs)

            val trimmedLabel = chargerLabel.trim()
            val startTime = initialSnapshot.timestampMs
            val draft = SessionEntity(
                chargerLabel = trimmedLabel,
                startTime = startTime,
                endTime = null,
                startLevel = initialSnapshot.levelPercent,
                endLevel = initialSnapshot.levelPercent,
                avgPowerMw = initialSnapshot.powerMw,
                peakPowerMw = initialSnapshot.powerMw,
                energyWh = 0.0,
                avgTempC = initialSnapshot.temperatureC,
                maxTempC = initialSnapshot.temperatureC,
                sampleCount = 1
            )
            val insertedId = dao.insertSession(draft)
            val created = draft.copy(id = insertedId)

            pendingSamples.clear()
            cumulativePowerMwSum = initialSnapshot.powerMw.toDouble()
            cumulativeTempSum = initialSnapshot.temperatureC.toDouble()
            cumulativeEnergyWh = 0.0
            peakPowerMw = initialSnapshot.powerMw
            maxTempC = initialSnapshot.temperatureC
            totalSampleCount = 1
            lastSamplePoint = EnergySamplePoint(startTime, initialSnapshot.powerMw)
            lastDbFlushMs = startTime

            val firstSample = snapshotToSample(insertedId, initialSnapshot)
            dao.insertSamples(listOf(firstSample))

            _activeSession.value = created
            created
        }
    }

    /**
     * Appends a sample to the active session in memory, updating running trapezoidal Wh
     * and averages immediately, while throttling Room SQLite persistence to >= 30 seconds.
     */
    suspend fun appendSampleToActiveSession(snapshot: BatterySnapshot) {
        sessionMutex.withLock {
            appendSampleLocked(snapshot, forceFlush = false)
        }
    }

    private suspend fun appendSampleLocked(snapshot: BatterySnapshot, forceFlush: Boolean) {
        val current = _activeSession.value ?: return
        val currPoint = EnergySamplePoint(snapshot.timestampMs, snapshot.powerMw)

        lastSamplePoint?.let { prev ->
            cumulativeEnergyWh += BatteryMetricsCalculator.integrateEnergyWh(listOf(prev, currPoint))
        }
        lastSamplePoint = currPoint

        totalSampleCount += 1
        cumulativePowerMwSum += snapshot.powerMw.toDouble()
        cumulativeTempSum += snapshot.temperatureC.toDouble()
        peakPowerMw = max(peakPowerMw, snapshot.powerMw)
        maxTempC = max(maxTempC, snapshot.temperatureC)

        val updatedSession = current.copy(
            endLevel = snapshot.levelPercent,
            avgPowerMw = (cumulativePowerMwSum / totalSampleCount).roundToLong(),
            peakPowerMw = peakPowerMw,
            energyWh = cumulativeEnergyWh,
            avgTempC = (cumulativeTempSum / totalSampleCount).toFloat(),
            maxTempC = maxTempC,
            sampleCount = totalSampleCount
        )
        _activeSession.value = updatedSession
        pendingSamples.add(snapshotToSample(current.id, snapshot))

        // Hard constraint #7: write to database at >= 30 second intervals
        if (forceFlush || snapshot.timestampMs - lastDbFlushMs >= DB_WRITE_INTERVAL_MS) {
            flushPendingLocked(updatedSession, snapshot.timestampMs)
        }
    }

    /**
     * Stops the active session, optionally recording one final boundary sample,
     * flushes all buffered samples to Room, and marks endTime.
     */
    suspend fun stopActiveSession(
        endTimeMs: Long = System.currentTimeMillis(),
        finalSnapshot: BatterySnapshot? = null
    ): SessionEntity? {
        return sessionMutex.withLock {
            if (finalSnapshot != null && _activeSession.value != null) {
                appendSampleLocked(finalSnapshot, forceFlush = false)
            }
            finalizeActiveSessionLocked(endTimeMs)
        }
    }

    suspend fun renameSessionLabel(sessionId: Long, newLabel: String) {
        val trimmed = newLabel.trim()
        if (trimmed.isEmpty()) return
        sessionMutex.withLock {
            dao.updateChargerLabel(sessionId, trimmed)
            val current = _activeSession.value
            if (current != null && current.id == sessionId) {
                _activeSession.value = current.copy(chargerLabel = trimmed)
            }
        }
    }

    /**
     * Cleans up any session left open from an unexpected process death on previous run.
     */
    suspend fun recoverOrphanedSession() {
        sessionMutex.withLock {
            if (_activeSession.value != null) return
            val open = dao.getOpenSession() ?: return
            val samples = dao.getSamplesForSession(open.id)
            val endMs = samples.lastOrNull()?.timestamp ?: open.startTime
            val closed = open.copy(endTime = endMs)
            dao.updateSession(closed)
        }
    }

    private suspend fun finalizeActiveSessionLocked(endTimeMs: Long): SessionEntity? {
        val current = _activeSession.value ?: return null
        val closed = current.copy(endTime = max(endTimeMs, current.startTime))
        flushPendingLocked(closed, endTimeMs)
        _activeSession.value = null
        lastSamplePoint = null
        return closed
    }

    private suspend fun flushPendingLocked(session: SessionEntity, nowMs: Long) {
        if (pendingSamples.isNotEmpty()) {
            dao.insertSamples(pendingSamples.toList())
            pendingSamples.clear()
        }
        dao.updateSession(session)
        lastDbFlushMs = nowMs
    }

    suspend fun deleteSession(sessionId: Long) {
        sessionMutex.withLock {
            if (_activeSession.value?.id == sessionId) {
                _activeSession.value = null
                pendingSamples.clear()
                lastSamplePoint = null
            }
            dao.deleteSessionById(sessionId)
        }
    }

    suspend fun clearAllSessions() {
        sessionMutex.withLock {
            _activeSession.value = null
            pendingSamples.clear()
            lastSamplePoint = null
            dao.deleteAllSessions()
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) =
        preferencesDataStore.setNotificationsEnabled(enabled)

    suspend fun setBackgroundGuardEnabled(enabled: Boolean) =
        preferencesDataStore.setBackgroundGuardEnabled(enabled)

    suspend fun setSamplingIntervalSec(seconds: Int) =
        preferencesDataStore.setSamplingIntervalSec(seconds)

    suspend fun setTemperatureUnit(unit: TemperatureUnit) =
        preferencesDataStore.setTemperatureUnit(unit)

    suspend fun setManualCapacityMah(capacityMah: Int?) =
        preferencesDataStore.setManualCapacityMah(capacityMah)

    private fun snapshotToSample(sessionId: Long, snapshot: BatterySnapshot): SampleEntity {
        return SampleEntity(
            sessionId = sessionId,
            timestamp = snapshot.timestampMs,
            currentUa = snapshot.normalizedCurrentUa,
            voltageMv = snapshot.voltageMv,
            powerMw = snapshot.powerMw,
            tempC = snapshot.temperatureC,
            level = snapshot.levelPercent,
            chargeCounterUah = snapshot.chargeCounterUah
        )
    }

    companion object {
        const val DB_WRITE_INTERVAL_MS = 30_000L
        const val TEN_MINUTES_MS = 10 * 60 * 1000L
        private const val MAX_CHART_POINTS = 240

        fun computeChargerSummaries(sessions: List<SessionEntity>): List<ChargerSummary> {
            return sessions
                .groupBy { it.chargerLabel.trim() }
                .map { (label, group) ->
                    ChargerSummary(
                        chargerLabel = label,
                        sessionCount = group.size,
                        avgPowerMw = group.map { it.avgPowerMw }.average().roundToLong(),
                        peakPowerMw = group.maxOf { it.peakPowerMw },
                        avgEnergyWh = group.map { it.energyWh }.average(),
                        avgTempC = group.map { it.avgTempC.toDouble() }.average().toFloat(),
                        maxTempC = group.maxOf { it.maxTempC },
                        lastUsedTime = group.maxOf { it.startTime }
                    )
                }
                .sortedByDescending { it.lastUsedTime }
        }
    }
}
