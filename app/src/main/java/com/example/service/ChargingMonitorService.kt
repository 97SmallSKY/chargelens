package com.example.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.ChargeLensApplication
import com.example.R
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Event-driven foreground service for continuous background charging telemetry.
 *
 * Hard constraints enforced:
 * - Strictly listens to ACTION_BATTERY_CHANGED BroadcastReceiver (zero while(true) polling,
 *   zero PARTIAL_WAKE_LOCK, zero AlarmManager).
 * - Throttles sample processing to >= max(3s, userSamplingIntervalSec).
 * - Throttles notification updates to >= 10s AND skips updates when values are unchanged.
 * - Delegates 30s Room persistence batching to ChargingRepository, flushing completely when a
 *   charging cycle ends so no session or boundary sample is ever lost.
 * - Supports Background Guard mode (enabled by default): stays in ultra-low-overhead standby
 *   when unplugged and automatically starts recording the instant a charger is plugged in,
 *   finalizing and saving each session automatically upon unplug or full charge.
 * - When Background Guard is disabled in Settings, starts only during CHARGING and calls
 *   stopSelf() automatically on DISCHARGING or FULL.
 */
class ChargingMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var receiverRegistered = false
    private var lastSampledMs: Long = 0L
    private var lastChargeState: ChargeState = ChargeState.UNKNOWN
    private var activeChargerLabel: String = ""
    private var guardModeActive: Boolean = false
    private var userManuallyStoppedCurrentCharge: Boolean = false

    private val app: ChargeLensApplication
        get() = application as ChargeLensApplication

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            handleBatteryBroadcast(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = app.repository.userPreferences.value
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                finalizeAndStopService()
                return START_NOT_STICKY
            }
            ACTION_STOP_SESSION -> {
                userManuallyStoppedCurrentCharge = true
                if (prefs.backgroundGuardEnabled) {
                    finalizeSessionOnlyAndReturnToStandby()
                    return START_STICKY
                } else {
                    finalizeAndStopService()
                    return START_NOT_STICKY
                }
            }
            ACTION_START_GUARD -> {
                guardModeActive = true
                startForegroundMonitoring(
                    chargerLabel = app.repository.activeSession.value?.chargerLabel.orEmpty(),
                    allowStandby = true
                )
                return START_STICKY
            }
            ACTION_START_SESSION -> {
                userManuallyStoppedCurrentCharge = false
                guardModeActive = prefs.backgroundGuardEnabled
                val chargerLabel = intent.getStringExtra(EXTRA_CHARGER_LABEL).orEmpty().ifBlank {
                    app.repository.activeSession.value?.chargerLabel.orEmpty()
                }
                startForegroundMonitoring(
                    chargerLabel = chargerLabel,
                    allowStandby = guardModeActive
                )
                return if (guardModeActive) START_STICKY else START_NOT_STICKY
            }
            ACTION_REFRESH_LABEL -> {
                val updatedLabel = intent.getStringExtra(EXTRA_CHARGER_LABEL).orEmpty()
                if (updatedLabel.isNotBlank()) {
                    activeChargerLabel = updatedLabel
                    val snap = app.repository.liveSnapshot.value
                    app.notificationHelper.updateIfThrottledAndChanged(
                        chargerLabel = activeChargerLabel,
                        snapshot = snap,
                        tempUnit = prefs.temperatureUnit,
                        forceOnStateTransition = true
                    )
                }
                return if (guardModeActive) START_STICKY else START_NOT_STICKY
            }
            else -> {
                // Service restarted by OS under START_STICKY
                if (prefs.backgroundGuardEnabled) {
                    guardModeActive = true
                    startForegroundMonitoring(chargerLabel = "", allowStandby = true)
                    return START_STICKY
                }
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundMonitoring(chargerLabel: String, allowStandby: Boolean) {
        val stickyIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val effectiveCapacity = app.repository.getEffectiveCapacityMah()
        val initialSnapshot = stickyIntent?.let {
            app.telemetryParser.parse(it, effectiveCapacity)
        } ?: BatterySnapshot()

        // If not in continuous guard mode and not charging, obey strict stopSelf()
        if (!allowStandby && initialSnapshot.status != ChargeState.CHARGING) {
            serviceScope.launch {
                app.repository.stopActiveSession()
            }
            stopSelf()
            return
        }

        activeChargerLabel = chargerLabel.ifBlank {
            app.repository.activeSession.value?.chargerLabel.orEmpty()
        }
        lastChargeState = initialSnapshot.status

        val prefs = app.repository.userPreferences.value
        val notifHelper = app.notificationHelper
        notifHelper.resetThrottleState()

        val initialPayload = notifHelper.buildPayload(
            chargerLabel = activeChargerLabel,
            snapshot = initialSnapshot,
            tempUnit = prefs.temperatureUnit
        )
        val notification = notifHelper.buildNotification(initialPayload)
        notifHelper.markInitialPosted(initialPayload, initialSnapshot.timestampMs)

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            BatteryNotificationHelper.NOTIFICATION_ID,
            notification,
            foregroundType
        )

        isRunning = true
        lastSampledMs = initialSnapshot.timestampMs
        app.repository.publishLiveSnapshot(initialSnapshot)

        // If guard started while device is already charging and no session exists, auto-start one
        if (
            allowStandby &&
            initialSnapshot.status == ChargeState.CHARGING &&
            app.repository.activeSession.value == null &&
            !userManuallyStoppedCurrentCharge
        ) {
            val defaultLabel = getString(R.string.auto_session_default_label)
            activeChargerLabel = defaultLabel
            serviceScope.launch {
                app.repository.startSession(defaultLabel, initialSnapshot)
            }
        }

        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    private fun handleBatteryBroadcast(intent: Intent) {
        val nowMs = System.currentTimeMillis()
        val prefs = app.repository.userPreferences.value
        guardModeActive = prefs.backgroundGuardEnabled
        val effectiveCapacity = app.repository.getEffectiveCapacityMah()
        val snapshot = app.telemetryParser.parse(intent, effectiveCapacity, nowMs)
        val stateChanged = snapshot.status != lastChargeState
        lastChargeState = snapshot.status

        // Reset manual-stop latch once unplugged so the next plug-in is always auto-recorded
        if (snapshot.status == ChargeState.DISCHARGING || snapshot.status == ChargeState.NOT_CHARGING) {
            userManuallyStoppedCurrentCharge = false
        }

        // Handle transition out of CHARGING (DISCHARGING or FULL)
        if (snapshot.status == ChargeState.DISCHARGING || snapshot.status == ChargeState.FULL) {
            app.repository.publishLiveSnapshot(snapshot)
            val hadActiveSession = app.repository.activeSession.value != null
            if (hadActiveSession) {
                serviceScope.launch {
                    app.repository.stopActiveSession(endTimeMs = nowMs, finalSnapshot = snapshot)
                }
            }

            if (!guardModeActive) {
                finalizeAndStopService(finalSnapshotTimestamp = nowMs, finalSnapshot = null)
                return
            }

            // Stay in ultra-low-overhead standby waiting for next plug-in
            if (prefs.notificationsEnabled) {
                app.notificationHelper.updateIfThrottledAndChanged(
                    chargerLabel = "",
                    snapshot = snapshot,
                    tempUnit = prefs.temperatureUnit,
                    nowMs = nowMs,
                    forceOnStateTransition = stateChanged || hadActiveSession
                )
            }
            return
        }

        // Auto-start session when CHARGING is detected in background guard mode so zero charges are missed
        if (
            snapshot.status == ChargeState.CHARGING &&
            guardModeActive &&
            app.repository.activeSession.value == null &&
            !userManuallyStoppedCurrentCharge
        ) {
            val defaultLabel = getString(R.string.auto_session_default_label)
            activeChargerLabel = defaultLabel
            lastSampledMs = nowMs
            app.repository.publishLiveSnapshot(snapshot)
            serviceScope.launch {
                app.repository.startSession(defaultLabel, snapshot)
            }
            if (prefs.notificationsEnabled) {
                app.notificationHelper.updateIfThrottledAndChanged(
                    chargerLabel = defaultLabel,
                    snapshot = snapshot,
                    tempUnit = prefs.temperatureUnit,
                    nowMs = nowMs,
                    forceOnStateTransition = true
                )
            }
            return
        }

        // Hard constraint #7: Service sampling throttle >= 3 seconds (respecting 3/5/10s setting)
        val minIntervalMs = (prefs.samplingIntervalSec.coerceAtLeast(3)) * 1000L
        if (!stateChanged && nowMs - lastSampledMs < minIntervalMs) return
        lastSampledMs = nowMs

        app.repository.publishLiveSnapshot(snapshot)

        val currentLabel = app.repository.activeSession.value?.chargerLabel ?: activeChargerLabel
        if (prefs.notificationsEnabled) {
            app.notificationHelper.updateIfThrottledAndChanged(
                chargerLabel = currentLabel,
                snapshot = snapshot,
                tempUnit = prefs.temperatureUnit,
                nowMs = nowMs,
                forceOnStateTransition = stateChanged
            )
        }

        if (snapshot.status == ChargeState.CHARGING && app.repository.activeSession.value != null) {
            serviceScope.launch {
                app.repository.appendSampleToActiveSession(snapshot)
            }
        }
    }

    private fun finalizeSessionOnlyAndReturnToStandby() {
        val nowMs = System.currentTimeMillis()
        val snap = app.repository.liveSnapshot.value
        serviceScope.launch {
            app.repository.stopActiveSession(endTimeMs = nowMs, finalSnapshot = snap)
        }
        val prefs = app.repository.userPreferences.value
        if (prefs.notificationsEnabled) {
            app.notificationHelper.updateIfThrottledAndChanged(
                chargerLabel = "",
                snapshot = snap.copy(status = ChargeState.NOT_CHARGING),
                tempUnit = prefs.temperatureUnit,
                nowMs = nowMs,
                forceOnStateTransition = true
            )
        }
    }

    private fun finalizeAndStopService(
        finalSnapshotTimestamp: Long = System.currentTimeMillis(),
        finalSnapshot: BatterySnapshot? = null
    ) {
        unregisterBatteryReceiver()
        isRunning = false
        guardModeActive = false
        serviceScope.launch {
            app.repository.stopActiveSession(finalSnapshotTimestamp, finalSnapshot)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        app.notificationHelper.cancel()
        stopSelf()
    }

    private fun unregisterBatteryReceiver() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(batteryReceiver) }
            receiverRegistered = false
        }
    }

    override fun onDestroy() {
        unregisterBatteryReceiver()
        isRunning = false
        app.notificationHelper.resetThrottleState()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_GUARD = "com.example.chargelens.action.START_GUARD"
        const val ACTION_START_SESSION = "com.example.chargelens.action.START_SESSION"
        const val ACTION_STOP_SESSION = "com.example.chargelens.action.STOP_SESSION"
        const val ACTION_STOP_SERVICE = "com.example.chargelens.action.STOP_SERVICE"
        const val ACTION_REFRESH_LABEL = "com.example.chargelens.action.REFRESH_LABEL"
        const val EXTRA_CHARGER_LABEL = "extra_charger_label"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun startBackgroundGuard(context: Context) {
            val intent = Intent(context, ChargingMonitorService::class.java).apply {
                action = ACTION_START_GUARD
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun startSession(context: Context, chargerLabel: String) {
            val intent = Intent(context, ChargingMonitorService::class.java).apply {
                action = ACTION_START_SESSION
                putExtra(EXTRA_CHARGER_LABEL, chargerLabel)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopSession(context: Context) {
            if (!isRunning) return
            val intent = Intent(context, ChargingMonitorService::class.java).apply {
                action = ACTION_STOP_SESSION
            }
            runCatching { context.startService(intent) }
        }

        fun stopService(context: Context) {
            if (!isRunning) return
            val intent = Intent(context, ChargingMonitorService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            runCatching { context.startService(intent) }
        }

        fun refreshChargerLabel(context: Context, newLabel: String) {
            if (!isRunning) return
            val intent = Intent(context, ChargingMonitorService::class.java).apply {
                action = ACTION_REFRESH_LABEL
                putExtra(EXTRA_CHARGER_LABEL, newLabel)
            }
            runCatching { context.startService(intent) }
        }
    }
}
