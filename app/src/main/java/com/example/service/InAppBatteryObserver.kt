package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.example.data.repository.ChargingRepository
import com.example.domain.BatteryTelemetryParser
import com.example.model.ChargeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Foreground-activity BroadcastReceiver observer for live UI display while no
 * ChargingMonitorService is active (and for graceful in-app-only recording when
 * POST_NOTIFICATIONS is denied or disabled by the user).
 *
 * Strictly event-driven via ACTION_BATTERY_CHANGED sticky broadcast — zero polling.
 */
class InAppBatteryObserver(
    private val context: Context,
    private val parser: BatteryTelemetryParser,
    private val repository: ChargingRepository,
    private val scope: CoroutineScope
) {
    private var registered = false
    private var lastSampledMs: Long = 0L

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            // Avoid double sampling when ChargingMonitorService is actively handling broadcasts
            if (ChargingMonitorService.isRunning) return
            processBroadcast(intent)
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        registered = true
        sticky?.let { processBroadcast(it, forceImmediate = true) }
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    private fun processBroadcast(intent: Intent, forceImmediate: Boolean = false) {
        val nowMs = System.currentTimeMillis()
        val prefs = repository.userPreferences.value
        val minIntervalMs = (prefs.samplingIntervalSec.coerceAtLeast(3)) * 1000L

        val snapshot = parser.parse(
            intent = intent,
            effectiveCapacityMah = repository.getEffectiveCapacityMah(),
            nowMs = nowMs
        )

        // If an in-app degraded session is active and device stops charging, finalize immediately
        if (
            repository.activeSession.value != null &&
            (snapshot.status == ChargeState.DISCHARGING || snapshot.status == ChargeState.FULL)
        ) {
            repository.publishLiveSnapshot(snapshot)
            scope.launch {
                repository.stopActiveSession(nowMs)
            }
            return
        }

        if (!forceImmediate && nowMs - lastSampledMs < minIntervalMs) return
        lastSampledMs = nowMs

        repository.publishLiveSnapshot(snapshot)

        if (repository.activeSession.value != null && snapshot.status == ChargeState.CHARGING) {
            scope.launch {
                repository.appendSampleToActiveSession(snapshot)
            }
        }
    }
}
