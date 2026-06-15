package com.mnemosyne.sync.neo4j

/**
 * Neutral graph representation, decoupled from Room and from the Neo4j
 * driver. Today it serializes to Cypher files; tomorrow the same models feed
 * a Bolt/HTTP sync client.
 */
data class Neo4jNode(
    val id: String,
    val labels: List<String>,
    val properties: Map<String, Any?>,
)

data class Neo4jRelationship(
    val id: String,
    val type: String,
    val startNodeId: String,
    val endNodeId: String,
    val properties: Map<String, Any?>,
)

data class GraphProjection(
    val nodes: List<Neo4jNode>,
    val relationships: List<Neo4jRelationship>,
)
