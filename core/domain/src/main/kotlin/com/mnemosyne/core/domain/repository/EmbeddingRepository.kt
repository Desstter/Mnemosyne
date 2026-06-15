package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.EmbeddingOwnerType

interface EmbeddingRepository {
    /** Stores (or replaces) the vector of an owner within a given model space. */
    suspend fun upsert(
        ownerId: String,
        ownerType: EmbeddingOwnerType,
        model: String,
        vector: FloatArray,
    )

    suspend fun getVector(ownerId: String, ownerType: EmbeddingOwnerType, model: String): FloatArray?

    /** All vectors of a type in one model space, keyed by ownerId. */
    suspend fun getAllVectors(ownerType: EmbeddingOwnerType, model: String): Map<String, FloatArray>

    /** Owners that already have a vector in the model space (for backfill). */
    suspend fun ownerIdsWithEmbedding(ownerType: EmbeddingOwnerType, model: String): Set<String>
}
