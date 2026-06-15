package com.mnemosyne.sync.neo4j

import javax.inject.Inject

/**
 * Serializes a [GraphProjection] into idempotent Cypher MERGE statements.
 * Running the script repeatedly against the same Neo4j instance converges.
 */
class CypherSerializer @Inject constructor() {

    fun serialize(projection: GraphProjection): List<String> {
        val statements = mutableListOf<String>()
        projection.nodes.forEach { statements += serializeNode(it) }
        projection.relationships.forEach { statements += serializeRelationship(it) }
        return statements
    }

    private fun serializeNode(node: Neo4jNode): String {
        val labels = node.labels.joinToString("") { ":${sanitizeLabel(it)}" }
        val assignments = node.properties.entries.joinToString(", ") { (key, value) ->
            "n.${sanitizeKey(key)} = ${literal(value)}"
        }
        return buildString {
            append("MERGE (n$labels {id: ${literal(node.id)}})")
            if (assignments.isNotEmpty()) append(" SET $assignments")
            append(";")
        }
    }

    private fun serializeRelationship(relationship: Neo4jRelationship): String {
        val assignments = relationship.properties.entries.joinToString(", ") { (key, value) ->
            "r.${sanitizeKey(key)} = ${literal(value)}"
        }
        return buildString {
            append("MATCH (a {id: ${literal(relationship.startNodeId)}}), ")
            append("(b {id: ${literal(relationship.endNodeId)}}) ")
            append("MERGE (a)-[r:${sanitizeLabel(relationship.type)} {id: ${literal(relationship.id)}}]->(b)")
            if (assignments.isNotEmpty()) append(" SET $assignments")
            append(";")
        }
    }

    private fun literal(value: Any?): String = when (value) {
        null -> "null"
        is Number -> value.toString()
        is Boolean -> value.toString()
        else -> "'${value.toString().replace("\\", "\\\\").replace("'", "\\'")}'"
    }

    private fun sanitizeLabel(label: String): String =
        label.replace(Regex("[^A-Za-z0-9_]"), "_")

    private fun sanitizeKey(key: String): String =
        key.replace(Regex("[^A-Za-z0-9_]"), "_")
}
