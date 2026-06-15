package com.mnemosyne.core.domain.model

/** A single factual statement noticed by the system, with provenance. */
data class Observation(
    val id: String,
    val statement: String,
    val createdAt: Long,
    val entryIds: List<String> = emptyList(),
    val entityIds: List<String> = emptyList(),
)
