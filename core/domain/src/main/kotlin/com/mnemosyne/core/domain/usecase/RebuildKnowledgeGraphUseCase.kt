package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.sync.EnrichmentScheduler
import javax.inject.Inject

/**
 * Re-derives the whole knowledge graph from the original entries: every
 * active experience goes back through the enrichment pipeline, whose
 * re-derivation replaces the entry's previous contribution (and GCs nodes
 * left without support). Useful after improving the comprehension engine —
 * old extraction mistakes disappear instead of haunting the graph forever.
 */
class RebuildKnowledgeGraphUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val enrichmentScheduler: EnrichmentScheduler,
) {
    /** Returns how many entries were re-enqueued. */
    suspend operator fun invoke(): Int {
        val entries = lifeEntryRepository.getAllActive()
        // Rebuilds run the higher-quality self-critique pass: this is the one
        // moment we re-derive everything, so it is worth the extra call. The
        // gateway's concurrency cap keeps the fan-out from tripping rate limits.
        entries.forEach { enrichmentScheduler.schedule(it.id, thorough = true) }
        return entries.size
    }
}
