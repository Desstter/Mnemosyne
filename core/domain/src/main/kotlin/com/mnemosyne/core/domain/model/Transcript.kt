package com.mnemosyne.core.domain.model

/**
 * Speech-to-text result for an audio [LifeEntry]. Stored separately from the
 * raw audio so the original recording is never lost or replaced.
 */
data class Transcript(
    val id: String,
    val entryId: String,
    val text: String,
    val language: String? = null,
    val confidence: Float = 0f,
    /** Engine identifier, e.g. "whisper-local", "pending". */
    val engine: String,
    val createdAt: Long,
)
