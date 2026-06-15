package com.mnemosyne.core.domain.sync

import kotlinx.coroutines.flow.Flow

/**
 * Opt-in synchronization of the knowledge graph to an external Neo4j
 * instance. Disabled by default: Mnemosyne is local-first and only ever
 * touches the network when the user explicitly configures and triggers it.
 */
data class GraphSyncSettings(
    val enabled: Boolean = false,
    /** Neo4j HTTP endpoint, e.g. "http://192.168.1.10:7474". */
    val uri: String = "",
    val database: String = "neo4j",
    val username: String = "",
    /** Stored encrypted at rest (Keystore); plain only in memory. */
    val password: String = "",
    /** Last successful sync, watermark for incremental plans. */
    val lastSyncedAt: Long? = null,
)

interface GraphSyncSettingsRepository {
    val settings: Flow<GraphSyncSettings>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun saveConnection(uri: String, database: String, username: String, password: String)

    suspend fun recordSync(syncedAt: Long)
}

/** Pushes a [GraphSyncPlan] to the configured server. Throws on failure. */
interface GraphSyncClient {
    suspend fun push(plan: GraphSyncPlan, settings: GraphSyncSettings): GraphSyncResult
}

data class GraphSyncResult(
    val statementCount: Int,
    val nodeCount: Int,
    val edgeCount: Int,
    val syncedAt: Long,
)
