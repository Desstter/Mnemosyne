package com.mnemosyne.core.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class SecuritySettings(
    val biometricLockEnabled: Boolean = false,
)

/**
 * App-level security preferences. Backed by DataStore in app-private storage;
 * sensitive string values would go through [CryptoManager] before persisting.
 */
@Singleton
class SecuritySettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<SecuritySettings> = dataStore.data.map { preferences ->
        SecuritySettings(
            biometricLockEnabled = preferences[KEY_BIOMETRIC_LOCK] ?: false,
        )
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_BIOMETRIC_LOCK] = enabled
        }
    }

    private companion object {
        val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
    }
}
