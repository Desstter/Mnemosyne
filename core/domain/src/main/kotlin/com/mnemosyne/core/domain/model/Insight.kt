package com.mnemosyne.core.domain.model

/**
 * Interpreted knowledge derived from raw experiences: observations, patterns,
 * correlations, hypotheses, behavioral and emotional shifts.
 */
data class Insight(
    val id: String,
    val kind: InsightKind,
    val title: String,
    val body: String,
    /** Confidence in [0, 1]. */
    val confidence: Float,
    val source: InsightSource,
    val status: InsightStatus = InsightStatus.ACTIVE,
    val createdAt: Long,
    val periodStart: Long? = null,
    val periodEnd: Long? = null,
    val relatedEntityIds: List<String> = emptyList(),
    val relatedEntryIds: List<String> = emptyList(),
)

enum class InsightKind {
    OBSERVATION,
    PATTERN,
    CORRELATION,
    HYPOTHESIS,
    INTERPRETATION,
    BEHAVIOR_SHIFT,
    EMOTIONAL_SHIFT,
    EVOLUTION,
}

enum class InsightSource {
    HEURISTIC,
    AI,
    USER,
}

enum class InsightStatus {
    ACTIVE,
    ARCHIVED,
    REJECTED,
}
