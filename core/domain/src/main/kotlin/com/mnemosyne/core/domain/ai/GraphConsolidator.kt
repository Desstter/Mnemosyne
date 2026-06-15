package com.mnemosyne.core.domain.ai

import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity

/**
 * Reviews the whole entity inventory and proposes how to tidy it: duplicates
 * to merge ("triste" → "tristeza", media "pornografía" → category
 * "pornografía") and orphan entities that deserve an is_a category. Proposals
 * only — [com.mnemosyne.core.domain.usecase.ConsolidateGraphUseCase] validates
 * and applies them, so a hallucinated proposal can be rejected before it
 * touches the graph.
 */
fun interface GraphConsolidator {
    suspend fun propose(entities: List<KnowledgeEntity>): GraphConsolidation
}

data class GraphConsolidation(
    val merges: List<MergeProposal> = emptyList(),
    val categorizations: List<CategorizationProposal> = emptyList(),
)

/** Absorb [absorbName] into [keepName]; the kept entity is the canonical form. */
data class MergeProposal(
    val keepName: String,
    val keepType: EntityType,
    val absorbName: String,
    val absorbType: EntityType,
    val confidence: Float,
)

/** Hang [entityName] from [categoryName] via an is_a edge. */
data class CategorizationProposal(
    val entityName: String,
    val entityType: EntityType,
    val categoryName: String,
    val confidence: Float,
)
