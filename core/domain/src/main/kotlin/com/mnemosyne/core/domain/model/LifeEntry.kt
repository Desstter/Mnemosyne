package com.mnemosyne.core.domain.model

/**
 * The atomic unit of Mnemosyne: a captured human experience.
 *
 * A LifeEntry never loses its original data. Derived knowledge (summary,
 * entities, events, relationships, insights) is always stored alongside it,
 * never instead of it.
 */
data class LifeEntry(
    val id: String,
    val userId: String,
    val kind: EntryKind,
    /** Moment the experience happened / was captured. */
    val capturedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    /** Original free text exactly as the user wrote or dictated it. */
    val rawText: String? = null,
    /** Derived, never replaces [rawText]. */
    val summary: String? = null,
    val processingState: ProcessingState = ProcessingState.RAW,
    val isDeleted: Boolean = false,
)

enum class EntryKind {
    AUDIO,
    TEXT,
    CHECK_IN,
    MIXED,
}

enum class ProcessingState {
    /** Captured, untouched. */
    RAW,
    /** Enrichment pipeline currently running. */
    PROCESSING,
    /** Entities, events and relationships extracted. */
    ENRICHED,
    FAILED,
}
