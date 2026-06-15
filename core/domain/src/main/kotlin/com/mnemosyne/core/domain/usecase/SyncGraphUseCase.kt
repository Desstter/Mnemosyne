package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.sync.GraphSyncClient
import com.mnemosyne.core.domain.sync.GraphSyncPlanner
import com.mnemosyne.core.domain.sync.GraphSyncResult
import com.mnemosyne.core.domain.sync.GraphSyncSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Pushes the knowledge graph to the user's Neo4j instance. Incremental by
 * default (everything that changed since the last successful sync); [full]
 * rebuilds the whole graph, useful after merges or on a fresh server. The
 * Cypher plan is MERGE-based, so re-syncing always converges.
 */
class SyncGraphUseCase @Inject constructor(
    private val settingsRepository: GraphSyncSettingsRepository,
    private val planner: GraphSyncPlanner,
    private val client: GraphSyncClient,
) {

    suspend operator fun invoke(full: Boolean = false): GraphSyncResult {
        val settings = settingsRepository.settings.first()
        check(settings.enabled) { "La sincronización con Neo4j está desactivada." }
        check(settings.uri.isNotBlank()) { "Configura la URI de tu servidor Neo4j." }

        val since = if (full) null else settings.lastSyncedAt
        val plan = planner.buildPlan(since)
        val result = client.push(plan, settings)
        settingsRepository.recordSync(result.syncedAt)
        return result
    }
}
