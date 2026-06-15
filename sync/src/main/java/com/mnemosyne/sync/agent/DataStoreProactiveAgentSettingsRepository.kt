package com.mnemosyne.sync.agent

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.mnemosyne.core.domain.agent.ProactiveAgentSettings
import com.mnemosyne.core.domain.agent.ProactiveAgentSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Proactive-agent preferences. Off by default, like every other opt-in. */
@Singleton
class DataStoreProactiveAgentSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ProactiveAgentSettingsRepository {

    override val settings: Flow<ProactiveAgentSettings> = dataStore.data.map { preferences ->
        ProactiveAgentSettings(
            enabled = preferences[KEY_ENABLED] ?: false,
            lastNotifiedAt = preferences[KEY_LAST_NOTIFIED_AT],
        )
    }

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    override suspend fun recordNotifiedAt(timestamp: Long) {
        dataStore.edit { it[KEY_LAST_NOTIFIED_AT] = timestamp }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("proactive_agent_enabled")
        val KEY_LAST_NOTIFIED_AT = longPreferencesKey("proactive_agent_last_notified_at")
    }
}
