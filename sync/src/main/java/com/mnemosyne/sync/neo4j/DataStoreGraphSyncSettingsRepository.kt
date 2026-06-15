package com.mnemosyne.sync.neo4j

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mnemosyne.core.domain.sync.GraphSyncSettings
import com.mnemosyne.core.domain.sync.GraphSyncSettingsRepository
import com.mnemosyne.core.security.CryptoManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Neo4j sync preferences in app-private DataStore. The password never touches
 * disk in clear: it goes through [CryptoManager] (AES/GCM, Android Keystore).
 */
@Singleton
class DataStoreGraphSyncSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
) : GraphSyncSettingsRepository {

    override val settings: Flow<GraphSyncSettings> = dataStore.data.map { preferences ->
        GraphSyncSettings(
            enabled = preferences[KEY_ENABLED] ?: false,
            uri = preferences[KEY_URI].orEmpty(),
            database = preferences[KEY_DATABASE]?.ifBlank { null } ?: "neo4j",
            username = preferences[KEY_USERNAME].orEmpty(),
            password = preferences[KEY_PASSWORD]?.let { cipherText ->
                // A Keystore reset (new device, restored backup) invalidates
                // the ciphertext; the user just re-enters the password.
                runCatching { cryptoManager.decrypt(cipherText) }.getOrDefault("")
            }.orEmpty(),
            lastSyncedAt = preferences[KEY_LAST_SYNCED_AT],
        )
    }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    override suspend fun saveConnection(uri: String, database: String, username: String, password: String) {
        dataStore.edit { preferences ->
            preferences[KEY_URI] = uri.trim()
            preferences[KEY_DATABASE] = database.trim()
            preferences[KEY_USERNAME] = username.trim()
            preferences[KEY_PASSWORD] = cryptoManager.encrypt(password)
        }
    }

    override suspend fun recordSync(syncedAt: Long) {
        dataStore.edit { it[KEY_LAST_SYNCED_AT] = syncedAt }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("graph_sync_enabled")
        val KEY_URI = stringPreferencesKey("graph_sync_uri")
        val KEY_DATABASE = stringPreferencesKey("graph_sync_database")
        val KEY_USERNAME = stringPreferencesKey("graph_sync_username")
        val KEY_PASSWORD = stringPreferencesKey("graph_sync_password_encrypted")
        val KEY_LAST_SYNCED_AT = longPreferencesKey("graph_sync_last_synced_at")
    }
}
