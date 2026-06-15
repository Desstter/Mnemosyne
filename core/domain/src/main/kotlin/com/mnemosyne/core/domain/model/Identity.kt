package com.mnemosyne.core.domain.model

/** Evolving narrative representation of who the user is. */
data class IdentityProfile(
    val id: String,
    val userId: String,
    val narrative: String? = null,
    val coreValues: List<String> = emptyList(),
    val updatedAt: Long,
)

/** Something the user believes about themselves or the world. */
data class Belief(
    val id: String,
    val statement: String,
    val category: String? = null,
    /** Confidence in [0, 1]. */
    val confidence: Float,
    val status: BeliefStatus = BeliefStatus.ACTIVE,
    val firstExpressedAt: Long,
    val lastExpressedAt: Long,
)

enum class BeliefStatus {
    ACTIVE,
    EVOLVING,
    ABANDONED,
}

/** A long-running thread of the user's life (e.g. "relaciones", "disciplina"). */
data class LifeTheme(
    val id: String,
    val name: String,
    val description: String? = null,
    /** Salience in [0, 1]: how present this theme currently is. */
    val salience: Float,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val entityIds: List<String> = emptyList(),
)
