package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.BatteryMetricsCalculator
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import com.example.model.TemperatureUnit

data class NotificationPayload(
    val title: String,
    val linePowerCurrent: String,
    val lineEta: String,
    val lineTemp: String
) {
    val bigText: String
        get() = "$linePowerCurrent\n$lineEta\n$lineTemp"
}

class BatteryNotificationHelper(private val context: Context) {

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Volatile
    private var lastPublishedPayload: NotificationPayload? = null

    @Volatile
    private var lastUpdateTimestampMs: Long = 0L

    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildPayload(
        chargerLabel: String,
        snapshot: BatterySnapshot,
        tempUnit: TemperatureUnit
    ): NotificationPayload {
        val tempFormatted = formatTemperature(snapshot.temperatureC, tempUnit)

        if (snapshot.status != ChargeState.CHARGING) {
            val statusLabel = when (snapshot.status) {
                ChargeState.FULL -> context.getString(R.string.status_full)
                ChargeState.DISCHARGING -> context.getString(R.string.status_discharging)
                ChargeState.NOT_CHARGING -> context.getString(R.string.status_not_charging)
                else -> context.getString(R.string.status_unknown)
            }
            return NotificationPayload(
                title = context.getString(R.string.notif_standby_title),
                linePowerCurrent = context.getString(
                    R.string.notif_standby_line1,
                    snapshot.levelPercent,
                    statusLabel
                ),
                lineEta = context.getString(R.string.notif_standby_line2),
                lineTemp = context.getString(R.string.notif_standby_line3, tempFormatted)
            )
        }

        val currentText = if (snapshot.isApproximate) {
            context.getString(R.string.monitor_current_approx_ma, snapshot.currentMa)
        } else {
            context.getString(R.string.monitor_current_unit_ma, snapshot.currentMa)
        }
        val powerLine = context.getString(
            R.string.notif_line_power_current,
            snapshot.powerW,
            currentText
        )
        val etaLine = context.getString(R.string.notif_line_eta, formatEta(snapshot))
        val tempLine = context.getString(R.string.notif_line_temp, tempFormatted)
        val effectiveLabel = chargerLabel.ifBlank {
            context.getString(R.string.auto_session_default_label)
        }
        val title = context.getString(R.string.notif_title_format, effectiveLabel)

        return NotificationPayload(
            title = title,
            linePowerCurrent = powerLine,
            lineEta = etaLine,
            lineTemp = tempLine
        )
    }

    fun buildNotification(payload: NotificationPayload): Notification {
        ensureChannel()
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_chargelens)
            .setContentTitle(payload.title)
            .setContentText(payload.linePowerCurrent)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.bigText))
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun markInitialPosted(payload: NotificationPayload, nowMs: Long) {
        lastPublishedPayload = payload
        lastUpdateTimestampMs = nowMs
    }

    /**
     * Updates the ongoing notification ONLY if >= 10 seconds have elapsed (or forced on
     * state transition) AND the formatted metric lines have actually changed.
     */
    fun updateIfThrottledAndChanged(
        chargerLabel: String,
        snapshot: BatterySnapshot,
        tempUnit: TemperatureUnit,
        nowMs: Long = System.currentTimeMillis(),
        forceOnStateTransition: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission()) return false
        if (!forceOnStateTransition && nowMs - lastUpdateTimestampMs < NOTIFICATION_UPDATE_INTERVAL_MS) {
            return false
        }

        val payload = buildPayload(chargerLabel, snapshot, tempUnit)
        if (payload == lastPublishedPayload) return false

        notificationManager.notify(NOTIFICATION_ID, buildNotification(payload))
        lastPublishedPayload = payload
        lastUpdateTimestampMs = nowMs
        return true
    }

    fun resetThrottleState() {
        lastPublishedPayload = null
        lastUpdateTimestampMs = 0L
    }

    fun cancel() {
        notificationManager.cancel(NOTIFICATION_ID)
        resetThrottleState()
    }

    private fun formatTemperature(tempC: Float, tempUnit: TemperatureUnit): String {
        return when (tempUnit) {
            TemperatureUnit.CELSIUS ->
                context.getString(R.string.monitor_temp_c_format, tempC)
            TemperatureUnit.FAHRENHEIT ->
                context.getString(
                    R.string.monitor_temp_f_format,
                    BatteryMetricsCalculator.celsiusToFahrenheit(tempC)
                )
        }
    }

    private fun formatEta(snapshot: BatterySnapshot): String {
        if (snapshot.status == ChargeState.FULL || snapshot.levelPercent >= 100) {
            return context.getString(R.string.monitor_eta_full)
        }
        val minutes = snapshot.estimatedMinutesToFull
            ?: return context.getString(R.string.monitor_eta_unavailable)
        if (minutes <= 0) return context.getString(R.string.monitor_eta_less_than_min)
        val hours = minutes / 60
        val remMins = minutes % 60
        return if (hours > 0) {
            context.getString(R.string.monitor_eta_hours_mins, hours, remMins)
        } else {
            context.getString(R.string.monitor_eta_mins_only, remMins)
        }
    }

    companion object {
        const val CHANNEL_ID = "chargelens_monitor_channel"
        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_UPDATE_INTERVAL_MS = 10_000L
    }
}
