package com.mnemosyne.core.domain.sync

/**
 * Builds a Neo4j synchronization plan from the local knowledge graph. The
 * plan is serialized Cypher: exportable as a .cypher script or pushed to a
 * server through a [GraphSyncClient].
 */
interface GraphSyncPlanner {
    /**
     * [since] builds an incremental plan: only entities seen, relationships
     * observed or entries updated after the watermark. Null is a full plan.
     */
    suspend fun buildPlan(since: Long? = null): GraphSyncPlan

    /** Writes the full plan to a local .cypher file and returns its path. */
    suspend fun exportPlanToFile(): String
}

data class GraphSyncPlan(
    val statements: List<String>,
    val nodeCount: Int,
    val edgeCount: Int,
    val generatedAt: Long,
)
