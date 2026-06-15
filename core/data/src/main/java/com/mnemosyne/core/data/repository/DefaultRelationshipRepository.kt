package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.database.dao.RelationshipDao
import com.mnemosyne.core.database.entity.RelationshipEntity
import com.mnemosyne.core.database.entity.RelationshipObservationEntity
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.Relationship
import com.mnemosyne.core.domain.repository.RelationshipRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultRelationshipRepository @Inject constructor(
    private val relationshipDao: RelationshipDao,
    private val idGenerator: IdGenerator,
) : RelationshipRepository {

    override suspend fun upsertObservation(
        sourceEntityId: String,
        targetEntityId: String,
        type: RelationType,
        entryId: String?,
        observedAt: Long,
        properties: Map<String, String>,
    ): Relationship {
        val existing = relationshipDao.getByTriple(sourceEntityId, targetEntityId, type.value)
        if (existing == null) {
            val created = RelationshipEntity(
                id = idGenerator.newId(),
                sourceEntityId = sourceEntityId,
                targetEntityId = targetEntityId,
                type = type.value,
                entryId = entryId,
                strength = INITIAL_STRENGTH,
                observationCount = 1,
                firstObservedAt = observedAt,
                lastObservedAt = observedAt,
                properties = properties,
            )
            relationshipDao.insert(created)
            val stored = relationshipDao.getByTriple(sourceEntityId, targetEntityId, type.value) ?: created
            recordProvenance(stored.id, entryId, observedAt)
            return stored.toDomain()
        }
        val updated = existing.copy(
            strength = (existing.strength + STRENGTH_STEP).coerceAtMost(1f),
            observationCount = existing.observationCount + 1,
            lastObservedAt = maxOf(existing.lastObservedAt, observedAt),
            entryId = entryId ?: existing.entryId,
            // Latest observation refreshes the evidence quote; older keys survive.
            properties = if (properties.isEmpty()) existing.properties else existing.properties + properties,
        )
        relationshipDao.update(updated)
        recordProvenance(updated.id, entryId, observedAt)
        return updated.toDomain()
    }

    /** Remembers which entry supports the edge so deleting the entry can subtract it. */
    private suspend fun recordProvenance(relationshipId: String, entryId: String?, observedAt: Long) {
        if (entryId == null) return
        relationshipDao.insertObservation(
            RelationshipObservationEntity(
                relationshipId = relationshipId,
                entryId = entryId,
                observedAt = observedAt,
            ),
        )
    }

    override suspend fun getForEntity(entityId: String): List<Relationship> =
        relationshipDao.getForEntity(entityId).map { it.toDomain() }

    override suspend fun getForEntry(entryId: String): List<Relationship> =
        relationshipDao.getForEntry(entryId).map { it.toDomain() }

    override suspend fun getAll(): List<Relationship> =
        relationshipDao.getAll().map { it.toDomain() }

    private companion object {
        const val INITIAL_STRENGTH = 0.2f
        const val STRENGTH_STEP = 0.1f
    }
}
