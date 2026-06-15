package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.GraphConsolidator
import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.canonicalEntityKey
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import javax.inject.Inject

/**
 * Nightly graph hygiene: asks the [GraphConsolidator] for merge and
 * categorization proposals over the full entity inventory and applies only the
 * ones that survive validation. Merges go through
 * [EntityRepository.mergeEntities], so relationships, mentions and aliases all
 * follow the survivor and the operation is idempotent — the absorbed name
 * becomes an alias and stops existing as an entity. Conservative on purpose:
 * a wrong merge corrupts the graph, a missed one just waits one more night.
 */
class ConsolidateGraphUseCase @Inject constructor(
    private val entityRepository: EntityRepository,
    private val relationshipRepository: RelationshipRepository,
    private val consolidator: GraphConsolidator,
    private val timeProvider: TimeProvider,
) {

    data class Result(val merges: Int, val categorizations: Int)

    suspend operator fun invoke(): Result {
        val entities = entityRepository.getAll().filterNot { it.isArchived }
        if (entities.size < MIN_ENTITIES) return Result(0, 0)
        val proposals = consolidator.propose(entities)
        val byKey = entities.associateBy { it.canonicalKey }

        var merges = 0
        val absorbed = mutableSetOf<String>()
        for (merge in proposals.merges) {
            if (merges >= MAX_MERGES_PER_RUN) break
            // Cross-type merges (media "pornografía" → category "pornografía")
            // are legitimate but riskier, so they need more conviction.
            val sameType = merge.keepType == merge.absorbType
            val minConfidence = if (sameType) MIN_MERGE_CONFIDENCE else MIN_CROSS_TYPE_CONFIDENCE
            if (merge.confidence < minConfidence) continue
            val keep = byKey[canonicalEntityKey(merge.keepType, merge.keepName)] ?: continue
            val absorb = byKey[canonicalEntityKey(merge.absorbType, merge.absorbName)] ?: continue
            if (keep.id == absorb.id || keep.id in absorbed || absorb.id in absorbed) continue
            if (entityRepository.mergeEntities(absorb.id, keep.id, AliasSource.AI) != null) {
                absorbed += absorb.id
                merges++
            }
        }

        var categorizations = 0
        val now = timeProvider.nowMillis()
        for (proposal in proposals.categorizations) {
            if (categorizations >= MAX_CATEGORIES_PER_RUN) break
            if (proposal.confidence < MIN_CATEGORY_CONFIDENCE) continue
            if (proposal.entityType == EntityType.CATEGORY) continue
            val entity = byKey[canonicalEntityKey(proposal.entityType, proposal.entityName)] ?: continue
            if (entity.id in absorbed) continue
            if (proposal.categoryName.equals(entity.name, ignoreCase = true)) continue
            val category = entityRepository.upsertMention(
                name = proposal.categoryName,
                type = EntityType.CATEGORY,
                observedAt = now,
            )
            if (category.id == entity.id) continue
            relationshipRepository.upsertObservation(
                sourceEntityId = entity.id,
                targetEntityId = category.id,
                type = RelationType.IS_A,
                entryId = null,
                observedAt = now,
            )
            categorizations++
        }

        return Result(merges, categorizations)
    }

    private companion object {
        const val MIN_ENTITIES = 8
        const val MIN_MERGE_CONFIDENCE = 0.8f
        const val MIN_CROSS_TYPE_CONFIDENCE = 0.9f
        const val MIN_CATEGORY_CONFIDENCE = 0.7f
        const val MAX_MERGES_PER_RUN = 25
        const val MAX_CATEGORIES_PER_RUN = 40
    }
}
