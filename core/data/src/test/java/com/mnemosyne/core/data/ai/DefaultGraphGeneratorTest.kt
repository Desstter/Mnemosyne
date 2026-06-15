package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.Relationship
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultGraphGeneratorTest {

    private val now = 1_000_000L
    private val generator = DefaultGraphGenerator(
        timeProvider = object : TimeProvider {
            override fun nowMillis(): Long = now
        },
    )

    private fun entity(id: String, lastSeenAt: Long, mentions: Int = 1) = KnowledgeEntity(
        id = id,
        type = EntityType.PERSON,
        name = id,
        canonicalKey = "person:$id",
        firstSeenAt = 0L,
        lastSeenAt = lastSeenAt,
        mentionCount = mentions,
    )

    private fun relation(id: String, source: String, target: String, lastObservedAt: Long) = Relationship(
        id = id,
        sourceEntityId = source,
        targetEntityId = target,
        type = RelationType.KNOWS,
        firstObservedAt = 0L,
        lastObservedAt = lastObservedAt,
    )

    @Test
    fun `temporal window hides old entities and relationships`() = runTest {
        val entities = listOf(entity("recent", lastSeenAt = 900L), entity("old", lastSeenAt = 100L))
        val relationships = listOf(relation("r1", "recent", "old", lastObservedAt = 100L))

        val snapshot = generator.project(null, entities, relationships, sinceMillis = 500L)

        val nodeIds = snapshot.nodes.map { it.id }
        assertTrue("recent" in nodeIds)
        assertFalse("old" in nodeIds)
        assertFalse(snapshot.edges.any { it.id == "r1" })
    }

    @Test
    fun `no window projects everything`() = runTest {
        val entities = listOf(entity("a", 900L), entity("b", 100L))
        val relationships = listOf(relation("r1", "a", "b", 100L))

        val snapshot = generator.project(null, entities, relationships, sinceMillis = null)

        assertEquals(3, snapshot.nodes.size) // user root + 2 entities
        assertTrue(snapshot.edges.any { it.id == "r1" })
    }

    @Test
    fun `centered view expands two layers deep`() = runTest {
        val entities = listOf(entity("center", now), entity("friend", now), entity("emotion", now))
        val relationships = listOf(
            relation("r1", "center", "friend", now),
            relation("r2", "friend", "emotion", now),
        )

        val snapshot = generator.project("center", entities, relationships)

        val nodeIds = snapshot.nodes.map { it.id }
        assertEquals("center", snapshot.centerNodeId)
        assertTrue("friend" in nodeIds)
        // Second ring: the emotion connects to the friend, not to the center.
        assertTrue("emotion" in nodeIds)
        assertTrue(snapshot.edges.any { it.id == "r2" })
    }

    @Test
    fun `disconnected entities are anchored to the user root so nothing floats`() = runTest {
        // Two entities with no relationships between them: the raw extraction
        // leaves them as scattered islands; the projection must hang them off "Yo".
        val entities = listOf(entity("a", now), entity("b", now))

        val snapshot = generator.project(null, entities, relationships = emptyList())

        val root = snapshot.centerNodeId
        snapshot.nodes
            .filter { it.id != root }
            .forEach { node ->
                val anchored = snapshot.edges.any {
                    (it.sourceNodeId == root && it.targetNodeId == node.id) ||
                        (it.targetNodeId == root && it.sourceNodeId == node.id)
                }
                assertTrue("node ${node.id} should be reachable from the user root", anchored)
            }
    }

    @Test
    fun `the self entity is folded into the user root and its edges rewired`() = runTest {
        // "yo" has canonicalKey person:yo, the author; "marilyn" is a peer.
        val entities = listOf(entity("yo", now), entity("marilyn", now))
        val relationships = listOf(relation("r1", "yo", "marilyn", now))

        val snapshot = generator.project(null, entities, relationships)

        val nodeIds = snapshot.nodes.map { it.id }
        // "yo" never appears as its own node: it is the user root.
        assertFalse("yo" in nodeIds)
        // The yo→marilyn edge now reads as the user root reaching out.
        assertTrue(
            snapshot.edges.any {
                it.sourceNodeId == snapshot.centerNodeId && it.targetNodeId == "marilyn"
            },
        )
    }

    @Test
    fun `center survives the temporal window`() = runTest {
        val entities = listOf(entity("center", lastSeenAt = 100L), entity("recent", lastSeenAt = 900L))
        val relationships = listOf(relation("r1", "center", "recent", lastObservedAt = 900L))

        val snapshot = generator.project("center", entities, relationships, sinceMillis = 500L)

        assertTrue(snapshot.nodes.any { it.id == "center" })
        assertTrue(snapshot.nodes.any { it.id == "recent" })
    }
}
