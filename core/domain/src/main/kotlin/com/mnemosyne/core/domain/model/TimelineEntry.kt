package com.mnemosyne.core.domain.model

/**
 * A timeline row: the entry plus the knowledge already extracted from it.
 * The timeline is the source of truth of Mnemosyne.
 */
data class TimelineEntry(
    val entry: LifeEntry,
    val tags: List<Tag> = emptyList(),
    val entities: List<KnowledgeEntity> = emptyList(),
    val events: List<Event> = emptyList(),
    val checkIn: CheckIn? = null,
    val hasAudio: Boolean = false,
) {
    val emotions: List<KnowledgeEntity>
        get() = entities.filter { it.type == EntityType.EMOTION }

    val people: List<KnowledgeEntity>
        get() = entities.filter { it.type == EntityType.PERSON }
}
