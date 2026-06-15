package com.mnemosyne.core.domain.ai

import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.EventType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.RelationType

/**
 * Holistic comprehension of one diary entry: a single engine reads the full
 * text (plus the current graph vocabulary) and produces everything the
 * pipeline persists — summary, entities, emotions, events and relationships —
 * from one shared understanding of the narrative. This replaces the old
 * fragmented extractors (entities / emotions / events / relationships as four
 * blind, independent calls), which could not resolve coreference or keep the
 * story coherent across sections.
 */
interface ComprehensionEngine {
    /**
     * Null when cloud AI is disabled or unconfigured (the entry stays
     * unprocessed: Mnemosyne never derives knowledge without a real model).
     * Throws when the provider fails, so the caller can retry later instead
     * of silently degrading.
     *
     * [knownGraph] are the entities most relevant to this entry (selected by
     * semantic similarity and salience) with their aliases, so the model
     * reuses existing nodes instead of minting duplicates. [thorough] enables
     * an extra self-critique pass that repairs hallucinated or disconnected
     * edges — reserved for full graph rebuilds, off the capture hot path.
     */
    suspend fun comprehend(
        text: String,
        knownGraph: List<EntityContext> = emptyList(),
        thorough: Boolean = false,
    ): Comprehension?
}

/** An existing graph entity plus its known aliases, as context for linking. */
data class EntityContext(
    val entity: KnowledgeEntity,
    val aliases: List<String> = emptyList(),
)

/** Everything the model understood from one entry, ready to persist. */
data class Comprehension(
    /** Narrative summary of the entry, in the user's voice ("Registraste..."). */
    val summary: String?,
    val entities: List<ExtractedEntity>,
    val emotions: List<DetectedEmotion>,
    val events: List<ExtractedEvent>,
    val relationships: List<ExtractedRelationship>,
)

data class ExtractedEntity(
    val name: String,
    val type: EntityType,
    val confidence: Float,
    /**
     * How central this entity is to the author's life/identity, in [0, 1].
     * A recurring person or a defining habit scores high; a place named once
     * by mistake or a stranger from a single encounter scores near zero. The
     * pipeline drops incidental low-salience nodes so the graph stays about
     * what matters instead of cataloguing every noun that was spoken.
     */
    val salience: Float = 0.5f,
    val properties: Map<String, String> = emptyMap(),
    /**
     * Literal wording in the text when it differs from the canonical [name]
     * ("triste" mentioned, "tristeza" canonical). Registered as an alias so
     * future mentions of the variant resolve to the same node.
     */
    val mentionedAs: String? = null,
)

data class DetectedEmotion(
    val label: String,
    /** Valence in [-1, 1]. */
    val valence: Float,
    /** Intensity in [0, 1]. */
    val intensity: Float,
)

data class ExtractedEvent(
    val title: String,
    val type: EventType,
    val durationMinutes: Long? = null,
    val confidence: Float,
    val properties: Map<String, String> = emptyMap(),
)

data class ExtractedRelationship(
    val sourceName: String,
    val sourceType: EntityType,
    val targetName: String,
    val targetType: EntityType,
    val type: RelationType,
    val confidence: Float,
    /**
     * Verbatim quote from the entry that supports this edge. Verified to occur
     * in the text before the edge is accepted, then persisted as provenance so
     * the chat can cite *why* a connection exists ("lo dijiste: «…»").
     */
    val evidence: String? = null,
)
