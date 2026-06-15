package com.mnemosyne.core.domain.telemetry

import kotlinx.coroutines.flow.Flow

/**
 * Opt-in passive capture of device usage (screen time, app sessions, unlocks)
 * as a new data source feeding the same pipeline as manual entries. Off by
 * default; requires the special PACKAGE_USAGE_STATS permission granted by the
 * user in system settings. Collected data obeys the same export/wipe cycle as
 * every other table.
 */
data class DeviceUsageSettings(
    val enabled: Boolean = false,
    /** Last fully collected day (epoch day), watermark against double counting. */
    val lastCollectedEpochDay: Long? = null,
    /** Wall-clock time of the last collection pass, for the "última recolección" line. */
    val lastCollectedAtMillis: Long? = null,
)

interface DeviceUsageSettingsRepository {
    val settings: Flow<DeviceUsageSettings>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun recordCollectedDay(epochDay: Long)
}

/** Live state of the one-shot "collect now" job, surfaced to the UI as real feedback. */
enum class DeviceUsageCollectionStatus {
    /** Never requested, or finished and pruned long ago. */
    IDLE,

    /** Queued by WorkManager, waiting for a slot (doze/standby/MIUI can stretch this). */
    ENQUEUED,

    /** Actively reading usage and persisting metrics. */
    RUNNING,

    /** Last run completed (it may still have found no qualifying usage). */
    SUCCEEDED,

    /** Last run gave up after retries. */
    FAILED,
}

/** Schedules the periodic usage collection job (implemented with WorkManager). */
interface DeviceUsageScheduler {
    /** Idempotent daily schedule; the worker no-ops while capture is disabled. */
    fun schedulePeriodicCollection()

    /** One-shot collection, used right after the user enables the toggle. */
    fun requestImmediateCollection()

    /** Live status of the immediate collection job for UI feedback. */
    fun observeImmediateStatus(): Flow<DeviceUsageCollectionStatus>
}
