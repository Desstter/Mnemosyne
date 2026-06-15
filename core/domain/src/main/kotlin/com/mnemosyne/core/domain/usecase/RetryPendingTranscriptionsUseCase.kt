package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.sync.EnrichmentScheduler
import javax.inject.Inject

/**
 * Re-enqueues enrichment for every voice note that never got a transcript —
 * typically right after the user configures a transcription provider, so the
 * whole audio backlog finally enters the knowledge graph.
 */
class RetryPendingTranscriptionsUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val enrichmentScheduler: EnrichmentScheduler,
) {
    /** Returns how many entries were re-enqueued. */
    suspend operator fun invoke(): Int {
        val pendingIds = lifeEntryRepository.getPendingTranscriptionIds()
        pendingIds.forEach(enrichmentScheduler::schedule)
        return pendingIds.size
    }
}
