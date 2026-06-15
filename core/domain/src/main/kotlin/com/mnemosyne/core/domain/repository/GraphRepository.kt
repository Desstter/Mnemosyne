package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.GraphSnapshot
import kotlinx.coroutines.flow.Flow

interface GraphRepository {
    /**
     * Live projection of the knowledge graph centered on an entity (or the
     * user when null). [sinceMillis] restricts the view to what was seen or
     * observed after that instant (temporal graph view).
     */
    fun observeGraph(centerEntityId: String? = null, sinceMillis: Long? = null): Flow<GraphSnapshot>

    suspend fun snapshot(centerEntityId: String? = null, sinceMillis: Long? = null): GraphSnapshot
}
