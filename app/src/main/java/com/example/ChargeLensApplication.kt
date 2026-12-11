package com.example

import android.app.Application
import android.content.Context
import android.os.BatteryManager
import com.example.data.local.ChargeLensDatabase
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.ChargingRepository
import com.example.domain.BatteryCapacityDetector
import com.example.domain.BatteryTelemetryParser
import com.example.service.BatteryNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChargeLensApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: ChargeLensDatabase
        private set

    lateinit var preferencesDataStore: PreferencesDataStore
        private set

    lateinit var telemetryParser: BatteryTelemetryParser
        private set

    lateinit var notificationHelper: BatteryNotificationHelper
        private set

    lateinit var repository: ChargingRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = ChargeLensDatabase.getInstance(this)
        preferencesDataStore = PreferencesDataStore(this)

        val batteryManager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        telemetryParser = BatteryTelemetryParser(batteryManager)
        notificationHelper = BatteryNotificationHelper(this).apply { ensureChannel() }

        val detectedCapacity = BatteryCapacityDetector.detect(this)
        repository = ChargingRepository(
            dao = database.chargeSessionDao(),
            preferencesDataStore = preferencesDataStore,
            systemCapacity = detectedCapacity
        )

        appScope.launch {
            repository.recoverOrphanedSession()
        }
    }
}
