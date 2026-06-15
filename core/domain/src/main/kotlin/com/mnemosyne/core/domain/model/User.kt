package com.mnemosyne.core.domain.model

/**
 * Root node of the User Identity Graph. Every other piece of information in
 * Mnemosyne exists in relation to this node.
 */
data class User(
    val id: String,
    val displayName: String,
    val createdAt: Long,
    /** Id of the graph node that represents this user in the knowledge graph. */
    val rootNodeId: String,
)
