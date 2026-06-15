package com.mnemosyne.core.domain.ai

/**
 * Orchestrates the full processing of a captured entry:
 * transcription -> extraction -> persistence of derived knowledge.
 * Executed in background by the sync module.
 */
interface EnrichmentPipeline {
    /**
     * [thorough] enables the extra self-critique comprehension pass, used by
     * full graph rebuilds (off the capture hot path) for maximum quality.
     */
    suspend fun enrich(entryId: String, thorough: Boolean = false)
}
