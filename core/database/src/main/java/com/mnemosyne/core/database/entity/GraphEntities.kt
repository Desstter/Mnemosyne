package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Cached projection of the knowledge graph, 1:1 exportable to Neo4j nodes. */
@Entity(
    tableName = "graph_nodes",
    indices = [Index("entityId"), Index("type")],
)
data class GraphNodeEntity(
    @PrimaryKey val id: String,
    val entityId: String?,
    val label: String,
    val type: String,
    val weight: Float,
    val properties: Map<String, String>,
)

/** Cached projection of the knowledge graph, 1:1 exportable to Neo4j relationships. */
@Entity(
    tableName = "graph_edges",
    indices = [Index("sourceNodeId"), Index("targetNodeId")],
)
data class GraphEdgeEntity(
    @PrimaryKey val id: String,
    val sourceNodeId: String,
    val targetNodeId: String,
    val type: String,
    val weight: Float,
    val properties: Map<String, String>,
)

@Entity(
    tableName = "embedding_references",
    indices = [Index("ownerId"), Index("ownerType")],
)
data class EmbeddingReferenceEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val ownerType: String,
    val model: String,
    val dimensions: Int,
    val vectorUri: String?,
    val createdAt: Long,
)
