package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.EntityDao
import com.mnemosyne.core.database.dao.GraphDao
import com.mnemosyne.core.database.dao.RelationshipDao
import com.mnemosyne.core.domain.ai.GraphGenerator
import com.mnemosyne.core.domain.model.GraphSnapshot
import com.mnemosyne.core.domain.repository.GraphRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Singleton
class DefaultGraphRepository @Inject constructor(
    private val entityDao: EntityDao,
    private val relationshipDao: RelationshipDao,
    private val graphDao: GraphDao,
    private val graphGenerator: GraphGenerator,
    private val timeProvider: TimeProvider,
) : GraphRepository {

    override fun observeGraph(centerEntityId: String?, sinceMillis: Long?): Flow<GraphSnapshot> =
        combine(entityDao.observeAll(), relationshipDao.observeAll()) { entities, relationships ->
            graphGenerator.project(
                centerEntityId = centerEntityId,
                entities = entities.map { it.toDomain() },
                relationships = relationships.map { it.toDomain() },
                sinceMillis = sinceMillis,
            )
        }

    override suspend fun snapshot(centerEntityId: String?, sinceMillis: Long?): GraphSnapshot {
        val snapshot = graphGenerator.project(
            centerEntityId = centerEntityId,
            entities = entityDao.getAll().map { it.toDomain() },
            relationships = relationshipDao.getAll().map { it.toDomain() },
            sinceMillis = sinceMillis,
        )
        cache(snapshot)
        return snapshot
    }

    /** Persist the latest projection: this is the table a future Neo4j sync reads from. */
    private suspend fun cache(snapshot: GraphSnapshot) {
        graphDao.clearEdges()
        graphDao.clearNodes()
        graphDao.insertNodes(snapshot.nodes.map { it.toEntity() })
        graphDao.insertEdges(snapshot.edges.map { it.toEntity() })
    }
}
