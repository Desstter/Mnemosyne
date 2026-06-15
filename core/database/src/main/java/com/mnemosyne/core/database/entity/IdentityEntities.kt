package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Root node of the identity graph. Single-row table in practice. */
@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val createdAt: Long,
    val rootNodeId: String,
)

@Entity(
    tableName = "identity_profiles",
    indices = [Index("userId")],
)
data class IdentityProfileEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val narrative: String?,
    val coreValues: List<String>,
    val updatedAt: Long,
)

@Entity(tableName = "beliefs")
data class BeliefEntity(
    @PrimaryKey val id: String,
    val statement: String,
    val category: String?,
    val confidence: Float,
    val status: String,
    val firstExpressedAt: Long,
    val lastExpressedAt: Long,
)

@Entity(tableName = "life_themes")
data class LifeThemeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val salience: Float,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val entityIds: List<String>,
)

@Entity(tableName = "memory_clusters")
data class MemoryClusterEntity(
    @PrimaryKey val id: String,
    val label: String,
    val description: String?,
    val entryIds: List<String>,
    val themeId: String?,
    val embeddingId: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "concepts")
data class ConceptEntity(
    @PrimaryKey val id: String,
    val name: String,
    val definition: String?,
    val salience: Float,
    val relatedEntityIds: List<String>,
    val createdAt: Long,
)
