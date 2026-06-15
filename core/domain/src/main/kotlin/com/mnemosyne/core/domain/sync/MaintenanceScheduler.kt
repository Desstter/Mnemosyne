package com.mnemosyne.core.domain.sync

/**
 * Schedules the recurring nightly digest (daily summaries, clustering,
 * patterns, embedding backfill). Implemented in the sync module with a
 * periodic WorkManager job.
 */
interface MaintenanceScheduler {
    fun scheduleNightlyDigest()
}
