package com.mnemosyne.core.domain.model

/**
 * Graph projection of the knowledge base. [GraphNode]/[GraphEdge] map 1:1 to
 * future Neo4j nodes and relationships.
 */
data class GraphNode(
    val id: String,
    /** Backing knowledge entity, null for synthetic nodes (e.g. the user root). */
    val entityId: String? = null,
    val label: String,
    /** Node type: entity type value, "user", "entry"... */
    val type: String,
    /** Relative importance, drives visual size. */
    val weight: Float = 1f,
    val properties: Map<String, String> = emptyMap(),
)

data class GraphEdge(
    val id: String,
    val sourceNodeId: String,
    val targetNodeId: String,
    val type: String,
    val weight: Float = 1f,
    val properties: Map<String, String> = emptyMap(),
)

data class GraphSnapshot(
    val centerNodeId: String,
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
    val generatedAt: Long,
) {
    companion object {
        fun empty(generatedAt: Long) =
            GraphSnapshot(centerNodeId = "", nodes = emptyList(), edges = emptyList(), generatedAt = generatedAt)
    }
}
