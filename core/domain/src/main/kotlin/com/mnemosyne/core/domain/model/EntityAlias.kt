package com.mnemosyne.core.domain.model

/**
 * An alternative name for a [KnowledgeEntity] ("Mari" → "Marilyn"). Mentions
 * whose canonical key matches an alias resolve to the canonical entity, so the
 * graph accumulates on a single node per real-world thing.
 */
data class EntityAlias(
    val id: String,
    /** Canonical entity this alias resolves to. */
    val entityId: String,
    /** Alias as written, e.g. "Mari". */
    val alias: String,
    /** Normalized dedup key, same format as [KnowledgeEntity.canonicalKey]. */
    val aliasKey: String,
    val source: AliasSource,
    val createdAt: Long,
)

enum class AliasSource { MANUAL, HEURISTIC, AI }
