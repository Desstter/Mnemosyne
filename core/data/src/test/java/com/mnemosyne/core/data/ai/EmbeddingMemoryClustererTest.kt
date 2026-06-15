package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.EntryKind
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingMemoryClustererTest {

    private val clusterer = EmbeddingMemoryClusterer(
        embeddingRepository = EmptyEmbeddingRepository(),
        textEmbedder = HashedProjectionTextEmbedder(),
        timeProvider = object : TimeProvider {
            override fun nowMillis(): Long = 1_700_000_000_000
        },
    )

    @Test
    fun `groups related experiences and separates unrelated ones`() = runTest {
        val entries = listOf(
            entry("1", "Fui al gimnasio y entrené piernas con mucha energía"),
            entry("2", "Hoy entrené otra vez en el gimnasio, ejercicio de piernas y espalda"),
            entry("3", "Entrenamiento de gimnasio: piernas, sentadillas y mucha energía"),
            entry("4", "Cociné espaguetis con salsa para la cena de mi familia"),
        )

        val clusters = clusterer.cluster(entries)

        val gymCluster = clusters.firstOrNull { "1" in it.entryIds }
        assertTrue("expected a gym cluster, got $clusters", gymCluster != null)
        assertTrue(gymCluster!!.entryIds.containsAll(listOf("1", "2", "3")))
        assertTrue("4" !in gymCluster.entryIds)
    }

    @Test
    fun `singleton groups are not reported as clusters`() = runTest {
        val clusters = clusterer.cluster(
            listOf(
                entry("1", "Fui al gimnasio a entrenar piernas"),
                entry("2", "Cociné espaguetis con salsa de tomate"),
            ),
        )
        assertEquals(emptyList<String>(), clusters.flatMap { it.entryIds })
    }

    private fun entry(id: String, text: String) = LifeEntry(
        id = id,
        userId = "user",
        kind = EntryKind.TEXT,
        capturedAt = id.toLong(),
        createdAt = id.toLong(),
        updatedAt = id.toLong(),
        rawText = text,
    )

    private class EmptyEmbeddingRepository : EmbeddingRepository {
        override suspend fun upsert(
            ownerId: String,
            ownerType: EmbeddingOwnerType,
            model: String,
            vector: FloatArray,
        ) = Unit

        override suspend fun getVector(
            ownerId: String,
            ownerType: EmbeddingOwnerType,
            model: String,
        ): FloatArray? = null

        override suspend fun getAllVectors(
            ownerType: EmbeddingOwnerType,
            model: String,
        ): Map<String, FloatArray> = emptyMap()

        override suspend fun ownerIdsWithEmbedding(
            ownerType: EmbeddingOwnerType,
            model: String,
        ): Set<String> = emptySet()
    }
}
