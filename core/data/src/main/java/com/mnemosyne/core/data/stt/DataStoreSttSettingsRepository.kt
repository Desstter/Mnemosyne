package com.mnemosyne.core.data.stt

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mnemosyne.core.domain.ai.SttProvider
import com.mnemosyne.core.domain.ai.SttSettings
import com.mnemosyne.core.domain.ai.SttSettingsRepository
import com.mnemosyne.core.security.CryptoManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Transcription preferences, same pattern as the LLM settings: app-private
 * DataStore, API key encrypted through [CryptoManager] (AES/GCM, Android
 * Keystore). Disabled by default — audio never leaves the device until the
 * user opts in.
 */
@Singleton
class DataStoreSttSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
) : SttSettingsRepository {

    override val settings: Flow<SttSettings> = dataStore.data.map { preferences ->
        SttSettings(
            enabled = preferences[KEY_ENABLED] ?: false,
            provider = preferences[KEY_PROVIDER]
                ?.let { stored -> SttProvider.entries.firstOrNull { it.name == stored } }
                ?: SttProvider.GROQ,
            model = preferences[KEY_MODEL].orEmpty(),
            apiKey = preferences[KEY_API_KEY]?.let { cipherText ->
                runCatching { cryptoManager.decrypt(cipherText) }.getOrDefault("")
            }.orEmpty(),
        )
    }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    override suspend fun saveConfiguration(provider: SttProvider, model: String, apiKey: String) {
        dataStore.edit { preferences ->
            preferences[KEY_PROVIDER] = provider.name
            preferences[KEY_MODEL] = model.trim()
            preferences[KEY_API_KEY] = cryptoManager.encrypt(apiKey.trim())
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("stt_enabled")
        val KEY_PROVIDER = stringPreferencesKey("stt_provider")
        val KEY_MODEL = stringPreferencesKey("stt_model")
        val KEY_API_KEY = stringPreferencesKey("stt_api_key_encrypted")
    }
}
