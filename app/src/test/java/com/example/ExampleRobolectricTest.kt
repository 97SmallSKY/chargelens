package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.BatterySnapshot
import com.example.model.ChargeState
import com.example.model.TemperatureUnit
import com.example.service.BatteryNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun readAppName_matchesChargeLens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ChargeLens", appName)
    }

    @Test
    fun notificationHelper_createsLowImportanceSilentChannelAndThreeLinePayload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = BatteryNotificationHelper(context)
        helper.ensureChannel()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = manager.getNotificationChannel(BatteryNotificationHelper.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)

        val snapshot = BatterySnapshot(
            status = ChargeState.CHARGING,
            levelPercent = 45,
            normalizedCurrentUa = 3_500_000L,
            voltageMv = 4_200,
            powerMw = 14_700L,
            temperatureC = 36.2f,
            estimatedMinutesToFull = 75
        )
        val payload = helper.buildPayload("65W 原装", snapshot, TemperatureUnit.CELSIUS)
        assertTrue(payload.linePowerCurrent.contains("14.7 W"))
        assertTrue(payload.linePowerCurrent.contains("3500 mA"))
        assertTrue(payload.lineEta.contains("1 小时 15 分"))
        assertTrue(payload.lineTemp.contains("36.2 °C"))
    }
}
