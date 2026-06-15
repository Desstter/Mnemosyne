package com.mnemosyne.core.domain.model

/**
 * Typed views over [KnowledgeEntity]. They give domain code a strongly typed
 * vocabulary (PersonReference, MoodReference...) without freezing the open
 * entity-type model underneath.
 */
@JvmInline
value class PersonReference(val entity: KnowledgeEntity) {
    val name: String get() = entity.name

    companion object {
        fun of(entity: KnowledgeEntity): PersonReference? =
            if (entity.type == EntityType.PERSON) PersonReference(entity) else null
    }
}

@JvmInline
value class LocationReference(val entity: KnowledgeEntity) {
    val name: String get() = entity.name

    companion object {
        fun of(entity: KnowledgeEntity): LocationReference? =
            if (entity.type == EntityType.LOCATION) LocationReference(entity) else null
    }
}

@JvmInline
value class ActivityReference(val entity: KnowledgeEntity) {
    val name: String get() = entity.name

    companion object {
        fun of(entity: KnowledgeEntity): ActivityReference? =
            if (entity.type == EntityType.ACTIVITY) ActivityReference(entity) else null
    }
}

@JvmInline
value class MoodReference(val entity: KnowledgeEntity) {
    val name: String get() = entity.name

    /** Valence in [-1, 1] if the enrichment pipeline stored it. */
    val valence: Float?
        get() = entity.properties["valence"]?.toFloatOrNull()

    companion object {
        fun of(entity: KnowledgeEntity): MoodReference? =
            if (entity.type == EntityType.EMOTION) MoodReference(entity) else null
    }
}

@JvmInline
value class GoalReference(val entity: KnowledgeEntity) {
    val name: String get() = entity.name

    companion object {
        fun of(entity: KnowledgeEntity): GoalReference? =
            if (entity.type == EntityType.GOAL) GoalReference(entity) else null
    }
}

@JvmInline
value class DreamReference(val entity: KnowledgeEntity) {
    val name: String get() = entity.name

    companion object {
        fun of(entity: KnowledgeEntity): DreamReference? =
            if (entity.type == EntityType.DREAM) DreamReference(entity) else null
    }
}
