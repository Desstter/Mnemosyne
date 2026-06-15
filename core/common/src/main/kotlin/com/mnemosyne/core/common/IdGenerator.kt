package com.mnemosyne.core.common

import java.util.UUID

/**
 * Stable identifier factory. Every node of the identity graph receives an id
 * from here, which keeps ids opaque and future-proof for Neo4j export.
 */
interface IdGenerator {
    fun newId(): String
}

class UuidIdGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
