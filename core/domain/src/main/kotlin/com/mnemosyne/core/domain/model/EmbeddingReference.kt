package com.mnemosyne.core.domain.model

/**
 * Pointer to a vector embedding stored outside the relational database.
 * Enables future semantic search without committing to a vector store today.
 */
data class EmbeddingReference(
    val id: String,
    val ownerId: String,
    val ownerType: EmbeddingOwnerType,
    val model: String,
    val dimensions: Int,
    /** Where the vector lives (file, vector db key...). */
    val vectorUri: String? = null,
    val createdAt: Long,
)

enum class EmbeddingOwnerType {
    ENTRY,
    ENTITY,
    INSIGHT,
    CLUSTER,
    CONCEPT,
}
