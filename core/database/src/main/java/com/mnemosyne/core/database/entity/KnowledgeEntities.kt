package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Nodes of the personal knowledge graph. Types are open strings: new kinds of
 * entities never require a migration.
 */
@Entity(
    tableName = "knowledge_entities",
    indices = [
        Index("type"),
        Index(value = ["canonicalKey"], unique = true),
        Index("lastSeenAt"),
    ],
)
data class KnowledgeEntityEntity(
    @PrimaryKey val id: String,
    val type: String,
    val name: String,
    val canonicalKey: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val mentionCount: Int,
    val properties: Map<String, String>,
    val isArchived: Boolean = false,
)

/**
 * Alternative names of a knowledge entity ("Mari" → "Marilyn"). Mentions whose
 * canonical key matches an alias resolve to the canonical entity. Added in v2.
 */
@Entity(
    tableName = "entity_aliases",
    indices = [
        Index("entityId"),
        Index(value = ["aliasKey"], unique = true),
    ],
)
data class EntityAliasEntity(
    @PrimaryKey val id: String,
    val entityId: String,
    val alias: String,
    val aliasKey: String,
    /** MANUAL or HEURISTIC. */
    val source: String,
    val createdAt: Long,
)

/** Semantic edges between entities. One row per (source, target, type). */
@Entity(
    tableName = "relationships",
    indices = [
        Index("sourceEntityId"),
        Index("targetEntityId"),
        Index("entryId"),
        Index(value = ["sourceEntityId", "targetEntityId", "type"], unique = true),
    ],
)
data class RelationshipEntity(
    @PrimaryKey val id: String,
    val sourceEntityId: String,
    val targetEntityId: String,
    val type: String,
    val entryId: String?,
    val strength: Float,
    val observationCount: Int,
    val firstObservedAt: Long,
    val lastObservedAt: Long,
    val properties: Map<String, String>,
)

/**
 * Per-entry provenance of a relationship (v3). [RelationshipEntity] aggregates
 * all observations of a triple into one row; this table remembers which
 * entries contributed, so deleting an entry can subtract exactly its share
 * and drop edges that lose all their support.
 */
@Entity(
    tableName = "relationship_observations",
    primaryKeys = ["relationshipId", "entryId"],
    indices = [Index("entryId")],
)
data class RelationshipObservationEntity(
    val relationshipId: String,
    val entryId: String,
    val observedAt: Long,
)

@Entity(
    tableName = "events",
    indices = [Index("entryId"), Index("type"), Index("createdAt")],
)
data class EventEntity(
    @PrimaryKey val id: String,
    val entryId: String?,
    val type: String,
    val title: String,
    val description: String?,
    val startedAt: Long?,
    val endedAt: Long?,
    val durationMinutes: Long?,
    val properties: Map<String, String>,
    val createdAt: Long,
)

/** Which entities were observed in which entries (provenance of mentions). */
@Entity(
    tableName = "entry_entity_cross_ref",
    primaryKeys = ["entryId", "entityId"],
    indices = [Index("entityId")],
)
data class EntryEntityCrossRef(
    val entryId: String,
    val entityId: String,
)
