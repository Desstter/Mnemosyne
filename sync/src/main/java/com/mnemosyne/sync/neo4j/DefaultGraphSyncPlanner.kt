package com.mnemosyne.sync.neo4j

import android.content.Context
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import com.mnemosyne.core.domain.repository.UserRepository
import com.mnemosyne.core.domain.sync.GraphSyncPlan
import com.mnemosyne.core.domain.sync.GraphSyncPlanner
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds the Neo4j synchronization plan from the local knowledge base: full
 * (.cypher export, first sync) or incremental since a watermark. The plan is
 * serialized Cypher consumed by the HTTP sync client or run by hand.
 */
@Singleton
class DefaultGraphSyncPlanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userRepository: UserRepository,
    private val entityRepository: EntityRepository,
    private val relationshipRepository: RelationshipRepository,
    private val lifeEntryRepository: LifeEntryRepository,
    private val projectionMapper: GraphProjectionMapper,
    private val cypherSerializer: CypherSerializer,
    private val timeProvider: TimeProvider,
) : GraphSyncPlanner {

    override suspend fun buildPlan(since: Long?): GraphSyncPlan {
        val allEntities = entityRepository.getAll()
        val relationships = relationshipRepository.getAll()
            .filter { since == null || it.lastObservedAt >= since }
        // Entities referenced by a shipped relationship ride along even if
        // unchanged, so MATCH on the server never misses an endpoint.
        val referencedIds = relationships.flatMap { listOf(it.sourceEntityId, it.targetEntityId) }.toSet()
        val entities = allEntities.filter {
            since == null || it.lastSeenAt >= since || it.id in referencedIds
        }
        val entries = lifeEntryRepository.getAllActive()
            .filter { since == null || it.updatedAt >= since }

        val projection = projectionMapper.project(
            user = userRepository.ensureUser(),
            entities = entities,
            relationships = relationships,
            entries = entries,
        )
        return GraphSyncPlan(
            statements = cypherSerializer.serialize(projection),
            nodeCount = projection.nodes.size,
            edgeCount = projection.relationships.size,
            generatedAt = timeProvider.nowMillis(),
        )
    }

    override suspend fun exportPlanToFile(): String = withContext(Dispatchers.IO) {
        val plan = buildPlan()
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, "mnemosyne-graph-${plan.generatedAt}.cypher")
        file.writeText(
            buildString {
                appendLine("// Mnemosyne knowledge graph export")
                appendLine("// nodes: ${plan.nodeCount}, relationships: ${plan.edgeCount}")
                appendLine()
                plan.statements.forEach(::appendLine)
            },
        )
        file.absolutePath
    }
}
