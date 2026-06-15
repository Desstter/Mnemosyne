package com.mnemosyne.core.domain.model

/** Group of related experiences forming a coherent memory. */
data class MemoryCluster(
    val id: String,
    val label: String,
    val description: String? = null,
    val entryIds: List<String> = emptyList(),
    val themeId: String? = null,
    val embeddingId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Abstract idea distilled from many experiences. */
data class Concept(
    val id: String,
    val name: String,
    val definition: String? = null,
    /** Salience in [0, 1]. */
    val salience: Float = 0f,
    val relatedEntityIds: List<String> = emptyList(),
    val createdAt: Long,
)
