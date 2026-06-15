package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.database.dao.EntityAliasDao
import com.mnemosyne.core.database.dao.EntityDao
import com.mnemosyne.core.database.dao.RelationshipDao
import com.mnemosyne.core.database.entity.EntityAliasEntity
import com.mnemosyne.core.database.entity.KnowledgeEntityEntity
import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.EntityAlias
import com.mnemosyne.core.domain.model.EntityMentionCount
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.canonicalEntityKey
import com.mnemosyne.core.domain.repository.EntityRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultEntityRepository @Inject constructor(
    private val entityDao: EntityDao,
    private val entityAliasDao: EntityAliasDao,
    private val relationshipDao: RelationshipDao,
    private val idGenerator: IdGenerator,
    private val timeProvider: TimeProvider,
) : EntityRepository {

    override fun observeAll(): Flow<List<KnowledgeEntity>> =
        entityDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeByType(type: EntityType): Flow<List<KnowledgeEntity>> =
        entityDao.observeByType(type.value).map { list -> list.map { it.toDomain() } }

    override suspend fun getAll(): List<KnowledgeEntity> =
        entityDao.getAll().map { it.toDomain() }

    override suspend fun getById(id: String): KnowledgeEntity? =
        entityDao.getById(id)?.toDomain()

    override suspend fun upsertMention(
        name: String,
        type: EntityType,
        observedAt: Long,
        properties: Map<String, String>,
    ): KnowledgeEntity {
        val key = canonicalEntityKey(type, name)
        // Alias resolution first: a mention of "Mari" accumulates on "Marilyn".
        val resolved = entityAliasDao.getByAliasKey(key)?.let { entityDao.getById(it.entityId) }
        val existing = resolved ?: entityDao.getByCanonicalKey(key)
        if (existing == null) {
            val created = KnowledgeEntityEntity(
                id = idGenerator.newId(),
                type = type.value,
                name = name.trim(),
                canonicalKey = key,
                firstSeenAt = observedAt,
                lastSeenAt = observedAt,
                mentionCount = 1,
                properties = properties,
            )
            entityDao.insert(created)
            // IGNORE conflict strategy: re-read in case another writer won the race.
            return (entityDao.getByCanonicalKey(key) ?: created).toDomain()
        }
        val updated = existing.copy(
            firstSeenAt = minOf(existing.firstSeenAt, observedAt),
            lastSeenAt = maxOf(existing.lastSeenAt, observedAt),
            mentionCount = existing.mentionCount + 1,
            properties = existing.properties + properties,
        )
        entityDao.update(updated)
        return updated.toDomain()
    }

    override suspend fun topMentioned(type: EntityType?, since: Long?, limit: Int): List<EntityMentionCount> =
        entityDao.topMentioned(type?.value, since, limit).map { it.toDomain() }

    override suspend fun mentionTimestamps(types: List<EntityType>): Map<String, List<Long>> =
        entityDao.mentionTimestamps(types.map { it.value })
            .groupBy({ it.entityId }, { it.capturedAt })

    // region Aliases

    override suspend fun getAliases(entityId: String): List<EntityAlias> =
        entityAliasDao.getForEntity(entityId).map { it.toDomain() }

    override suspend fun addAlias(entityId: String, alias: String, source: AliasSource): EntityAlias? {
        val entity = entityDao.getById(entityId) ?: return null
        val aliasKey = canonicalEntityKey(EntityType(entity.type), alias)
        if (aliasKey == entity.canonicalKey) return null
        // The alias key must not collide with another canonical entity or alias.
        if (entityDao.getByCanonicalKey(aliasKey) != null) return null
        val row = EntityAliasEntity(
            id = idGenerator.newId(),
            entityId = entityId,
            alias = alias.trim(),
            aliasKey = aliasKey,
            source = source.name,
            createdAt = timeProvider.nowMillis(),
        )
        val inserted = entityAliasDao.insert(row) != -1L
        return if (inserted) row.toDomain() else null
    }

    override suspend fun removeAlias(aliasId: String) {
        entityAliasDao.deleteById(aliasId)
    }

    override suspend fun mergeEntities(
        sourceEntityId: String,
        targetEntityId: String,
        source: AliasSource,
    ): KnowledgeEntity? {
        if (sourceEntityId == targetEntityId) return entityDao.getById(targetEntityId)?.toDomain()
        val from = entityDao.getById(sourceEntityId) ?: return null
        val to = entityDao.getById(targetEntityId) ?: return null

        // Relationships of the absorbed entity move to the survivor; when the
        // (source, target, type) triple already exists the observations merge.
        relationshipDao.getForEntity(from.id).forEach { rel ->
            val newSource = if (rel.sourceEntityId == from.id) to.id else rel.sourceEntityId
            val newTarget = if (rel.targetEntityId == from.id) to.id else rel.targetEntityId
            relationshipDao.deleteById(rel.id)
            if (newSource == newTarget) return@forEach
            val existing = relationshipDao.getByTriple(newSource, newTarget, rel.type)
            if (existing == null) {
                relationshipDao.insert(rel.copy(sourceEntityId = newSource, targetEntityId = newTarget))
            } else {
                relationshipDao.update(
                    existing.copy(
                        strength = maxOf(existing.strength, rel.strength),
                        observationCount = existing.observationCount + rel.observationCount,
                        firstObservedAt = minOf(existing.firstObservedAt, rel.firstObservedAt),
                        lastObservedAt = maxOf(existing.lastObservedAt, rel.lastObservedAt),
                        properties = existing.properties + rel.properties,
                    ),
                )
            }
        }

        // Mention provenance: duplicated (entry, entity) pairs collapse silently.
        entityDao.retargetCrossRefs(from.id, to.id)
        entityDao.deleteCrossRefs(from.id)

        // The absorbed name and its aliases keep resolving to the survivor.
        entityAliasDao.retarget(from.id, to.id)
        entityDao.deleteById(from.id)
        entityAliasDao.insert(
            EntityAliasEntity(
                id = idGenerator.newId(),
                entityId = to.id,
                alias = from.name,
                aliasKey = from.canonicalKey,
                source = source.name,
                createdAt = timeProvider.nowMillis(),
            ),
        )

        val merged = to.copy(
            firstSeenAt = minOf(to.firstSeenAt, from.firstSeenAt),
            lastSeenAt = maxOf(to.lastSeenAt, from.lastSeenAt),
            mentionCount = to.mentionCount + from.mentionCount,
            properties = from.properties + to.properties,
        )
        entityDao.update(merged)
        return merged.toDomain()
    }

    // endregion
}
