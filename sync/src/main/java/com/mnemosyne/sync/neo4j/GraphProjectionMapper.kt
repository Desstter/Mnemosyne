package com.mnemosyne.sync.neo4j

import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.Relationship
import com.mnemosyne.core.domain.model.User
import java.util.Locale
import javax.inject.Inject

/**
 * Maps domain aggregates to Neo4j projections. Every entity becomes a node
 * with an `Entity` label plus its specific type; every observed relationship
 * becomes a typed edge. The user is the root node of the identity graph.
 */
class GraphProjectionMapper @Inject constructor() {

    fun project(
        user: User,
        entities: List<KnowledgeEntity>,
        relationships: List<Relationship>,
        entries: List<LifeEntry>,
    ): GraphProjection {
        val nodes = mutableListOf<Neo4jNode>()
        val edges = mutableListOf<Neo4jRelationship>()

        nodes += Neo4jNode(
            id = user.rootNodeId,
            labels = listOf("User"),
            properties = mapOf(
                "displayName" to user.displayName,
                "createdAt" to user.createdAt,
            ),
        )

        entities.forEach { entity ->
            nodes += Neo4jNode(
                id = entity.id,
                labels = listOf("Entity", entity.type.value.toLabel()),
                properties = mapOf(
                    "name" to entity.name,
                    "canonicalKey" to entity.canonicalKey,
                    "mentionCount" to entity.mentionCount,
                    "firstSeenAt" to entity.firstSeenAt,
                    "lastSeenAt" to entity.lastSeenAt,
                ) + entity.properties,
            )
            edges += Neo4jRelationship(
                id = "user-${entity.id}",
                type = "MENTIONS",
                startNodeId = user.rootNodeId,
                endNodeId = entity.id,
                properties = mapOf("mentionCount" to entity.mentionCount),
            )
        }

        entries.forEach { entry ->
            nodes += Neo4jNode(
                id = entry.id,
                labels = listOf("LifeEntry"),
                properties = mapOf(
                    "kind" to entry.kind.name,
                    "capturedAt" to entry.capturedAt,
                    "summary" to (entry.summary ?: ""),
                ),
            )
            edges += Neo4jRelationship(
                id = "experienced-${entry.id}",
                type = "EXPERIENCED",
                startNodeId = user.rootNodeId,
                endNodeId = entry.id,
                properties = emptyMap(),
            )
        }

        relationships.forEach { relationship ->
            edges += Neo4jRelationship(
                id = relationship.id,
                type = relationship.type.value.toRelationType(),
                startNodeId = relationship.sourceEntityId,
                endNodeId = relationship.targetEntityId,
                properties = mapOf(
                    "strength" to relationship.strength,
                    "observationCount" to relationship.observationCount,
                    "firstObservedAt" to relationship.firstObservedAt,
                    "lastObservedAt" to relationship.lastObservedAt,
                ),
            )
        }

        return GraphProjection(nodes = nodes, relationships = edges)
    }

    private fun String.toLabel(): String =
        replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

    private fun String.toRelationType(): String =
        uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "_")
}
