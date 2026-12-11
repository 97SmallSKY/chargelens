package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.service.ChargingMonitorService
import com.example.service.InAppBatteryObserver
import com.example.ui.navigation.ChargeLensApp
import com.example.ui.theme.ChargeLensTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var inAppBatteryObserver: InAppBatteryObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ChargeLensApplication
        inAppBatteryObserver = InAppBatteryObserver(
            context = this,
            parser = app.telemetryParser,
            repository = app.repository,
            scope = lifecycleScope
        )

        setContent {
            ChargeLensTheme {
                ChargeLensApp(repository = app.repository)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        inAppBatteryObserver.start()

        val app = application as ChargeLensApplication
        lifecycleScope.launch {
            val prefs = app.preferencesDataStore.preferencesFlow.first()
            if (prefs.backgroundGuardEnabled && !ChargingMonitorService.isRunning) {
                ChargingMonitorService.startBackgroundGuard(applicationContext)
            }
        }
    }

    override fun onStop() {
        inAppBatteryObserver.stop()
        super.onStop()
    }
}
