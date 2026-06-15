package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.CategorizationProposal
import com.mnemosyne.core.domain.ai.GraphConsolidation
import com.mnemosyne.core.domain.ai.GraphConsolidator
import com.mnemosyne.core.domain.ai.MergeProposal
import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.EntityAlias
import com.mnemosyne.core.domain.model.EntityMentionCount
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.Relationship
import com.mnemosyne.core.domain.model.canonicalEntityKey
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsolidateGraphUseCaseTest {

    @Test
    fun `applies confident same-type merge`() = runTest {
        val entities = entities("emotion" to "tristeza", "emotion" to "triste")
        val repository = FakeEntityRepository(entities)
        val useCase = useCase(
            repository,
            GraphConsolidation(
                merges = listOf(merge("tristeza", "emotion", "triste", "emotion", 0.95f)),
            ),
        )

        val result = useCase()

        assertEquals(1, result.merges)
        assertEquals(listOf("triste→tristeza"), repository.mergeLog)
    }

    @Test
    fun `rejects low-confidence and unknown-entity merges`() = runTest {
        val entities = entities("emotion" to "deseo", "emotion" to "placer")
        val repository = FakeEntityRepository(entities)
        val useCase = useCase(
            repository,
            GraphConsolidation(
                merges = listOf(
                    merge("placer", "emotion", "deseo", "emotion", 0.6f),
                    merge("placer", "emotion", "fantasma", "emotion", 0.99f),
                ),
            ),
        )

        val result = useCase()

        assertEquals(0, result.merges)
        assertTrue(repository.mergeLog.isEmpty())
    }

    @Test
    fun `cross-type merge needs higher confidence`() = runTest {
        val entities = entities(
            "media" to "pornografía",
            "category" to "pornografía",
            "media" to "anime",
            "category" to "entretenimiento",
        )
        val repository = FakeEntityRepository(entities)
        val useCase = useCase(
            repository,
            GraphConsolidation(
                merges = listOf(
                    merge("pornografía", "category", "pornografía", "media", 0.95f),
                    merge("entretenimiento", "category", "anime", "media", 0.85f),
                ),
            ),
        )

        val result = useCase()

        assertEquals(1, result.merges)
        assertEquals(listOf("pornografía→pornografía"), repository.mergeLog)
    }

    @Test
    fun `absorbed entity cannot merge or be categorized again`() = runTest {
        val entities = entities("emotion" to "tristeza", "emotion" to "triste", "emotion" to "soledad")
        val repository = FakeEntityRepository(entities)
        val relationships = FakeRelationshipRepository()
        val useCase = useCase(
            repository,
            GraphConsolidation(
                merges = listOf(
                    merge("tristeza", "emotion", "triste", "emotion", 0.95f),
                    merge("soledad", "emotion", "triste", "emotion", 0.95f),
                ),
                categorizations = listOf(
                    CategorizationProposal("triste", EntityType.EMOTION, "emociones", 0.9f),
                ),
            ),
            relationships,
        )

        val result = useCase()

        assertEquals(1, result.merges)
        assertEquals(0, result.categorizations)
        assertTrue(relationships.observations.isEmpty())
    }

    @Test
    fun `categorization creates is_a edge toward category entity`() = runTest {
        val entities = entities("activity" to "volleyball", "category" to "deporte")
        val repository = FakeEntityRepository(entities)
        val relationships = FakeRelationshipRepository()
        val useCase = useCase(
            repository,
            GraphConsolidation(
                categorizations = listOf(
                    CategorizationProposal("volleyball", EntityType.ACTIVITY, "deporte", 0.9f),
                ),
            ),
            relationships,
        )

        val result = useCase()

        assertEquals(1, result.categorizations)
        val edge = relationships.observations.single()
        assertEquals(RelationType.IS_A, edge.type)
        assertEquals(repository.byName("volleyball").id, edge.sourceEntityId)
        assertEquals(repository.byName("deporte").id, edge.targetEntityId)
    }

    @Test
    fun `does nothing on a nearly empty graph`() = runTest {
        val repository = FakeEntityRepository(entities("emotion" to "tristeza", pad = false))
        var asked = false
        val useCase = ConsolidateGraphUseCase(
            entityRepository = repository,
            relationshipRepository = FakeRelationshipRepository(),
            consolidator = { asked = true; GraphConsolidation() },
            timeProvider = FixedTime,
        )

        val result = useCase()

        assertEquals(0, result.merges)
        assertTrue(!asked)
    }

    // region helpers

    private fun useCase(
        repository: FakeEntityRepository,
        proposals: GraphConsolidation,
        relationships: FakeRelationshipRepository = FakeRelationshipRepository(),
    ) = ConsolidateGraphUseCase(
        entityRepository = repository,
        relationshipRepository = relationships,
        consolidator = { proposals },
        timeProvider = FixedTime,
    )

    private fun merge(keep: String, keepType: String, absorb: String, absorbType: String, confidence: Float) =
        MergeProposal(
            keepName = keep,
            keepType = EntityType(keepType),
            absorbName = absorb,
            absorbType = EntityType(absorbType),
            confidence = confidence,
        )

    private fun entities(vararg pairs: Pair<String, String>, pad: Boolean = true): List<KnowledgeEntity> {
        val base = pairs.mapIndexed { index, (type, name) ->
            KnowledgeEntity(
                id = "e$index",
                type = EntityType(type),
                name = name,
                canonicalKey = canonicalEntityKey(EntityType(type), name),
                firstSeenAt = 0L,
                lastSeenAt = 0L,
            )
        }
        if (!pad) return base
        // Pad with filler so the MIN_ENTITIES guard does not kick in.
        val filler = (0 until 8).map { index ->
            KnowledgeEntity(
                id = "filler$index",
                type = EntityType.TOPIC,
                name = "relleno$index",
                canonicalKey = canonicalEntityKey(EntityType.TOPIC, "relleno$index"),
                firstSeenAt = 0L,
                lastSeenAt = 0L,
            )
        }
        return base + filler
    }

    private object FixedTime : TimeProvider {
        override fun nowMillis(): Long = 1_000L
    }

    private class FakeEntityRepository(initial: List<KnowledgeEntity>) : EntityRepository {
        private val entities = initial.associateBy { it.id }.toMutableMap()
        val mergeLog = mutableListOf<String>()

        fun byName(name: String): KnowledgeEntity =
            entities.values.first { it.name == name }

        override fun observeAll(): Flow<List<KnowledgeEntity>> = flowOf(entities.values.toList())

        override fun observeByType(type: EntityType): Flow<List<KnowledgeEntity>> =
            flowOf(entities.values.filter { it.type == type })

        override suspend fun getAll(): List<KnowledgeEntity> = entities.values.toList()

        override suspend fun getById(id: String): KnowledgeEntity? = entities[id]

        override suspend fun upsertMention(
            name: String,
            type: EntityType,
            observedAt: Long,
            properties: Map<String, String>,
        ): KnowledgeEntity {
            val key = canonicalEntityKey(type, name)
            entities.values.firstOrNull { it.canonicalKey == key }?.let { return it }
            val created = KnowledgeEntity(
                id = "new-$key",
                type = type,
                name = name,
                canonicalKey = key,
                firstSeenAt = observedAt,
                lastSeenAt = observedAt,
            )
            entities[created.id] = created
            return created
        }

        override suspend fun topMentioned(type: EntityType?, since: Long?, limit: Int): List<EntityMentionCount> =
            emptyList()

        override suspend fun mentionTimestamps(types: List<EntityType>): Map<String, List<Long>> = emptyMap()

        override suspend fun getAliases(entityId: String): List<EntityAlias> = emptyList()

        override suspend fun addAlias(entityId: String, alias: String, source: AliasSource): EntityAlias? = null

        override suspend fun removeAlias(aliasId: String) = Unit

        override suspend fun mergeEntities(
            sourceEntityId: String,
            targetEntityId: String,
            source: AliasSource,
        ): KnowledgeEntity? {
            val from = entities[sourceEntityId] ?: return null
            val to = entities[targetEntityId] ?: return null
            entities.remove(from.id)
            mergeLog += "${from.name}→${to.name}"
            return to
        }
    }

    private class FakeRelationshipRepository : RelationshipRepository {
        val observations = mutableListOf<Relationship>()

        override suspend fun upsertObservation(
            sourceEntityId: String,
            targetEntityId: String,
            type: RelationType,
            entryId: String?,
            observedAt: Long,
            properties: Map<String, String>,
        ): Relationship {
            val relationship = Relationship(
                id = "r${observations.size}",
                sourceEntityId = sourceEntityId,
                targetEntityId = targetEntityId,
                type = type,
                entryId = entryId,
                firstObservedAt = observedAt,
                lastObservedAt = observedAt,
            )
            observations += relationship
            return relationship
        }

        override suspend fun getForEntity(entityId: String): List<Relationship> = emptyList()

        override suspend fun getForEntry(entryId: String): List<Relationship> = emptyList()

        override suspend fun getAll(): List<Relationship> = observations.toList()
    }

    // endregion
}
