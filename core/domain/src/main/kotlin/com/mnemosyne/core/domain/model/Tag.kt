package com.mnemosyne.core.domain.model

/** User-facing label attached to entries. */
data class Tag(
    val id: String,
    val name: String,
    val color: String? = null,
    val createdAt: Long,
)
