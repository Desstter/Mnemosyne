package com.mnemosyne.core.domain.agent

import kotlinx.coroutines.flow.Flow

/**
 * Opt-in proactive agent: lets Mnemosyne decide when to reach out (a freshly
 * supported hypothesis, a verified prediction, a notable anomaly or silence)
 * instead of waiting to be opened. Off by default; rate-limited by a watermark
 * so it nudges at most once per cycle and never repeats the same item.
 */
data class ProactiveAgentSettings(
    val enabled: Boolean = false,
    /** When the last notification was emitted; watermark against repeats/spam. */
    val lastNotifiedAt: Long? = null,
)

interface ProactiveAgentSettingsRepository {
    val settings: Flow<ProactiveAgentSettings>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun recordNotifiedAt(timestamp: Long)
}

/** Schedules the periodic proactive check (implemented with WorkManager). */
interface ProactiveAgentScheduler {
    /** Idempotent periodic schedule; the worker no-ops while the agent is disabled. */
    fun schedulePeriodicCheck()
}

/** A single thing the agent decided is worth interrupting the user for. */
data class ProactiveMessage(
    val title: String,
    val body: String,
)
