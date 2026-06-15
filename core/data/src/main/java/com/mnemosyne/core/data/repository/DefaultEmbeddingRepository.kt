package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.embedding.FileVectorStore
import com.mnemosyne.core.database.dao.EmbeddingDao
import com.mnemosyne.core.database.entity.EmbeddingReferenceEntity
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultEmbeddingRepository @Inject constructor(
    private val embeddingDao: EmbeddingDao,
    private val vectorStore: FileVectorStore,
    private val timeProvider: TimeProvider,
) : EmbeddingRepository {

    override suspend fun upsert(
        ownerId: String,
        ownerType: EmbeddingOwnerType,
        model: String,
        vector: FloatArray,
    ) {
        val uri = vectorStore.save(model, "${ownerType.name.lowercase()}-$ownerId", vector)
        embeddingDao.insert(
            EmbeddingReferenceEntity(
                // Deterministic id: re-embedding an owner replaces its reference.
                id = "emb-$model-${ownerType.name.lowercase()}-$ownerId",
                ownerId = ownerId,
                ownerType = ownerType.name,
                model = model,
                dimensions = vector.size,
                vectorUri = uri,
                createdAt = timeProvider.nowMillis(),
            ),
        )
    }

    override suspend fun getVector(
        ownerId: String,
        ownerType: EmbeddingOwnerType,
        model: String,
    ): FloatArray? {
        val reference = embeddingDao.getForOwnerInModel(ownerId, ownerType.name, model) ?: return null
        return reference.vectorUri?.let { vectorStore.load(it) }
    }

    override suspend fun getAllVectors(
        ownerType: EmbeddingOwnerType,
        model: String,
    ): Map<String, FloatArray> {
        val references = embeddingDao.getAllForType(ownerType.name, model)
        val vectors = mutableMapOf<String, FloatArray>()
        references.forEach { reference ->
            val vector = reference.vectorUri?.let { vectorStore.load(it) } ?: return@forEach
            vectors[reference.ownerId] = vector
        }
        return vectors
    }

    override suspend fun ownerIdsWithEmbedding(
        ownerType: EmbeddingOwnerType,
        model: String,
    ): Set<String> = embeddingDao.ownerIdsForType(ownerType.name, model).toSet()
}
