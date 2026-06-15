package com.mnemosyne.core.domain.model

import java.util.Locale

/**
 * A node of the personal knowledge graph: a person, place, activity, emotion,
 * goal, dream, topic... Entity types are open strings so the model grows
 * without schema changes.
 */
data class KnowledgeEntity(
    val id: String,
    val type: EntityType,
    /** Display name as last mentioned, e.g. "Marilyn". */
    val name: String,
    /** Normalized dedup key, e.g. "person:marilyn". */
    val canonicalKey: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val mentionCount: Int = 1,
    val properties: Map<String, String> = emptyMap(),
    val isArchived: Boolean = false,
)

@JvmInline
value class EntityType(val value: String) {
    companion object {
        val PERSON = EntityType("person")
        val LOCATION = EntityType("location")
        val ACTIVITY = EntityType("activity")
        val EMOTION = EntityType("emotion")
        val GOAL = EntityType("goal")
        val DREAM = EntityType("dream")
        val TOPIC = EntityType("topic")
        val MEDIA = EntityType("media")
        val FOOD = EntityType("food")
        val ORGANIZATION = EntityType("organization")
        val OBJECT = EntityType("object")
        val CONCEPT = EntityType("concept")
        /** Grouping node ("deporte", "redes sociales"): activities/apps hang from it via IS_A. */
        val CATEGORY = EntityType("category")
        val APP = EntityType("app")
        val HABIT = EntityType("habit")
        val SITUATION = EntityType("situation")
        val DESIRE = EntityType("desire")
    }
}

/** Canonical dedup key shared by extractor and repository. */
fun canonicalEntityKey(type: EntityType, name: String): String =
    "${type.value}:${name.trim().lowercase(Locale.ROOT)}"
