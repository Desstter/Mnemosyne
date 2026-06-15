package com.mnemosyne.core.data.llm

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mnemosyne.core.domain.ai.LlmProvider
import com.mnemosyne.core.domain.ai.LlmSettings
import com.mnemosyne.core.domain.ai.LlmSettingsRepository
import com.mnemosyne.core.security.CryptoManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Cloud-AI preferences in app-private DataStore, same pattern as the Neo4j
 * connection: the API key never touches disk in clear, it goes through
 * [CryptoManager] (AES/GCM, Android Keystore). Disabled by default.
 */
@Singleton
class DataStoreLlmSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
) : LlmSettingsRepository {

    override val settings: Flow<LlmSettings> = dataStore.data.map { preferences ->
        LlmSettings(
            enabled = preferences[KEY_ENABLED] ?: false,
            provider = preferences[KEY_PROVIDER]
                ?.let { stored -> LlmProvider.entries.firstOrNull { it.name == stored } }
                ?: LlmProvider.GEMINI,
            model = preferences[KEY_MODEL].orEmpty(),
            apiKey = preferences[KEY_API_KEY]?.let { cipherText ->
                // A Keystore reset (new device, restored backup) invalidates
                // the ciphertext; the user just re-enters the key.
                runCatching { cryptoManager.decrypt(cipherText) }.getOrDefault("")
            }.orEmpty(),
        )
    }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    override suspend fun saveConfiguration(provider: LlmProvider, model: String, apiKey: String) {
        dataStore.edit { preferences ->
            preferences[KEY_PROVIDER] = provider.name
            preferences[KEY_MODEL] = model.trim()
            preferences[KEY_API_KEY] = cryptoManager.encrypt(apiKey.trim())
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("llm_enabled")
        val KEY_PROVIDER = stringPreferencesKey("llm_provider")
        val KEY_MODEL = stringPreferencesKey("llm_model")
        val KEY_API_KEY = stringPreferencesKey("llm_api_key_encrypted")
    }
}
