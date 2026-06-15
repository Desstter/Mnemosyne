package com.mnemosyne.core.domain.sync

/**
 * Schedules background enrichment of a captured entry. Implemented in the
 * sync module with WorkManager so capture never blocks on processing.
 */
interface EnrichmentScheduler {
    /**
     * [thorough] requests the higher-quality (self-critique) comprehension
     * pass; used by full graph rebuilds, where the extra cost is worth it.
     */
    fun schedule(entryId: String, thorough: Boolean = false)
}
