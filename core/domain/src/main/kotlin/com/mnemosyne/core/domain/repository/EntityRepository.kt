package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.EntityAlias
import com.mnemosyne.core.domain.model.EntityMentionCount
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import kotlinx.coroutines.flow.Flow

interface EntityRepository {
    fun observeAll(): Flow<List<KnowledgeEntity>>

    fun observeByType(type: EntityType): Flow<List<KnowledgeEntity>>

    suspend fun getAll(): List<KnowledgeEntity>

    suspend fun getById(id: String): KnowledgeEntity?

    /**
     * Records a mention of an entity, creating it on first sight or updating
     * mentionCount/lastSeenAt on repeats. Returns the up-to-date entity.
     */
    suspend fun upsertMention(
        name: String,
        type: EntityType,
        observedAt: Long,
        properties: Map<String, String> = emptyMap(),
    ): KnowledgeEntity

    suspend fun topMentioned(type: EntityType?, since: Long?, limit: Int): List<EntityMentionCount>

    /**
     * Mention history per entity (capture timestamps of the entries that
     * mention it), for cadence analysis: what stopped happening is invisible
     * in any single entry but obvious in this series.
     */
    suspend fun mentionTimestamps(types: List<EntityType>): Map<String, List<Long>>

    // region Aliases (Fase 3)

    suspend fun getAliases(entityId: String): List<EntityAlias>

    /**
     * Registers an alternative name for an entity. Future mentions of the
     * alias accumulate on the canonical entity. Returns null when the alias
     * key is already taken (by this or another entity).
     */
    suspend fun addAlias(entityId: String, alias: String, source: AliasSource): EntityAlias?

    suspend fun removeAlias(aliasId: String)

    /**
     * Merges [sourceEntityId] into [targetEntityId]: relationships, mention
     * provenance and counters move to the target; the source name becomes an
     * alias of the target and the source row disappears. Returns the merged
     * target, or null when either side is missing.
     */
    suspend fun mergeEntities(
        sourceEntityId: String,
        targetEntityId: String,
        source: AliasSource,
    ): KnowledgeEntity?

    // endregion
}
