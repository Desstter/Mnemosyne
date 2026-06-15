package com.mnemosyne.core.domain.model

/**
 * Lightweight emotional snapshot: "Estoy feliz", "Estoy confundido".
 * Usually attached to a CHECK_IN [LifeEntry].
 */
data class CheckIn(
    val id: String,
    val entryId: String? = null,
    /** Free mood label, e.g. "feliz", "triste", "motivado". */
    val mood: String,
    /** Valence in [-1, 1]. */
    val moodValence: Float,
    /** Energy in [1, 5]. */
    val energy: Int,
    val note: String? = null,
    val createdAt: Long,
)
