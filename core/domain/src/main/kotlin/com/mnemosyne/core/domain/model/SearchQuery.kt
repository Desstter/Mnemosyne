package com.mnemosyne.core.domain.model

/** Search request over the memory store. */
data class SearchQuery(
    val text: String,
    /** Optional restriction: only entries mentioning entities of these types. */
    val types: Set<EntityType> = emptySet(),
    val from: Long? = null,
    val to: Long? = null,
)
