package com.mnemosyne.core.domain.model

/**
 * A semantic edge between two [KnowledgeEntity] nodes. Aggregates repeated
 * observations: strength and observationCount grow as life confirms the link.
 */
data class Relationship(
    val id: String,
    val sourceEntityId: String,
    val targetEntityId: String,
    val type: RelationType,
    /** Provenance: entry where this relationship was last observed. */
    val entryId: String? = null,
    val strength: Float = 0.1f,
    val observationCount: Int = 1,
    val firstObservedAt: Long,
    val lastObservedAt: Long,
    val properties: Map<String, String> = emptyMap(),
)

@JvmInline
value class RelationType(val value: String) {
    companion object {
        val MENTIONS = RelationType("mentions")
        val KNOWS = RelationType("knows")
        val FELT = RelationType("felt")
        val ATTRACTED_TO = RelationType("attracted_to")
        val WORRIED_ABOUT = RelationType("worried_about")
        val PARTICIPATED_IN = RelationType("participated_in")
        /** Was present at the activity without doing it (watched, accompanied). */
        val ATTENDED = RelationType("attended")
        val LOCATED_AT = RelationType("located_at")
        val DREAMED_OF = RelationType("dreamed_of")
        val DESIRES = RelationType("desires")
        val RELATES_TO = RelationType("relates_to")
        val CO_OCCURS_WITH = RelationType("co_occurs_with")
        /** Hierarchy edge: "voleibol" IS_A "deporte", "Instagram" IS_A "redes sociales". */
        val IS_A = RelationType("is_a")
        val FELT_DURING = RelationType("felt_during")
        val DID_WITH = RelationType("did_with")
        val CAUSED = RelationType("caused")
        val AFFECTS = RelationType("affects")
    }
}
