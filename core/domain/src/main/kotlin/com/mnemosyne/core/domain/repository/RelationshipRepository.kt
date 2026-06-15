package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.Relationship

interface RelationshipRepository {
    /**
     * Records one observation of a semantic edge. Creates the edge or
     * reinforces it (strength, observationCount) when it already exists.
     */
    suspend fun upsertObservation(
        sourceEntityId: String,
        targetEntityId: String,
        type: RelationType,
        entryId: String?,
        observedAt: Long,
        /**
         * Extra fields to merge onto the edge (e.g. the supporting "evidence"
         * quote). Merged into the stored properties, last write wins per key.
         */
        properties: Map<String, String> = emptyMap(),
    ): Relationship

    suspend fun getForEntity(entityId: String): List<Relationship>

    suspend fun getForEntry(entryId: String): List<Relationship>

    suspend fun getAll(): List<Relationship>
}
