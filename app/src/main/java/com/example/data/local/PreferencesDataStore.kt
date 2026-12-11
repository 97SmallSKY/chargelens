package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.TemperatureUnit
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.chargeLensDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chargelens_preferences"
)

class PreferencesDataStore(private val context: Context) {

    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val BACKGROUND_GUARD_ENABLED = booleanPreferencesKey("background_guard_enabled")
        val SAMPLING_INTERVAL_SEC = intPreferencesKey("sampling_interval_sec")
        val TEMPERATURE_UNIT = stringPreferencesKey("temperature_unit")
        val MANUAL_CAPACITY_MAH = intPreferencesKey("manual_capacity_mah")
    }

    val preferencesFlow: Flow<UserPreferences> = context.chargeLensDataStore.data.map { prefs ->
        val rawInterval = prefs[Keys.SAMPLING_INTERVAL_SEC] ?: 3
        val validInterval = if (rawInterval in listOf(3, 5, 10)) rawInterval else 3
        val unitName = prefs[Keys.TEMPERATURE_UNIT]
        val tempUnit = runCatching {
            if (unitName != null) TemperatureUnit.valueOf(unitName) else TemperatureUnit.CELSIUS
        }.getOrDefault(TemperatureUnit.CELSIUS)
        val manualCap = prefs[Keys.MANUAL_CAPACITY_MAH]?.takeIf { it in 1_000..15_000 }

        UserPreferences(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            backgroundGuardEnabled = prefs[Keys.BACKGROUND_GUARD_ENABLED] ?: true,
            samplingIntervalSec = validInterval,
            temperatureUnit = tempUnit,
            manualCapacityMah = manualCap
        )
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.chargeLensDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setBackgroundGuardEnabled(enabled: Boolean) {
        context.chargeLensDataStore.edit { it[Keys.BACKGROUND_GUARD_ENABLED] = enabled }
    }

    suspend fun setSamplingIntervalSec(seconds: Int) {
        val safeSec = seconds.coerceAtLeast(3)
        context.chargeLensDataStore.edit { it[Keys.SAMPLING_INTERVAL_SEC] = safeSec }
    }

    suspend fun setTemperatureUnit(unit: TemperatureUnit) {
        context.chargeLensDataStore.edit { it[Keys.TEMPERATURE_UNIT] = unit.name }
    }

    suspend fun setManualCapacityMah(capacityMah: Int?) {
        context.chargeLensDataStore.edit { prefs ->
            if (capacityMah == null) {
                prefs.remove(Keys.MANUAL_CAPACITY_MAH)
            } else {
                prefs[Keys.MANUAL_CAPACITY_MAH] = capacityMah.coerceIn(1_000, 15_000)
            }
        }
    }
}
