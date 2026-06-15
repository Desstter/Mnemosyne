package com.mnemosyne.sync.telemetry

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettings
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Device-usage capture preferences. Off by default, like every network/sensor opt-in. */
@Singleton
class DataStoreDeviceUsageSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : DeviceUsageSettingsRepository {

    override val settings: Flow<DeviceUsageSettings> = dataStore.data.map { preferences ->
        DeviceUsageSettings(
            enabled = preferences[KEY_ENABLED] ?: false,
            lastCollectedEpochDay = preferences[KEY_LAST_COLLECTED_DAY],
            lastCollectedAtMillis = preferences[KEY_LAST_COLLECTED_AT],
        )
    }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    override suspend fun recordCollectedDay(epochDay: Long) {
        dataStore.edit {
            it[KEY_LAST_COLLECTED_DAY] = epochDay
            it[KEY_LAST_COLLECTED_AT] = System.currentTimeMillis()
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("device_usage_enabled")
        val KEY_LAST_COLLECTED_DAY = longPreferencesKey("device_usage_last_collected_day")
        val KEY_LAST_COLLECTED_AT = longPreferencesKey("device_usage_last_collected_at")
    }
}
