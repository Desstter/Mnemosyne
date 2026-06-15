package com.mnemosyne.core.domain.model

/**
 * A tentative explanation the system (or the user) is tracking evidence for.
 *
 * Two flavors share the table: narrative hypotheses (free text, evaluated by
 * LLM/user) and causal ones, which carry the structured claim
 * "[driverMetricKey] alto precede, [lagDays] después, un cambio [direction]
 * en [outcomeMetricKey]" so the nightly inference run can re-evaluate them
 * deterministically against fresh data instead of overwriting confidence.
 */
data class Hypothesis(
    val id: String,
    val statement: String,
    val rationale: String,
    /** Confidence in [0, 1]. */
    val confidence: Float,
    val status: HypothesisStatus = HypothesisStatus.OPEN,
    val evidenceEntryIds: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val driverMetricKey: String? = null,
    val outcomeMetricKey: String? = null,
    /** Days the effect lags the driver: 0 = same day, 1 = next day... */
    val lagDays: Int? = null,
    val direction: CausalDirection? = null,
    /** Independent evaluations that supported / contradicted the claim. */
    val supportCount: Int = 0,
    val contradictionCount: Int = 0,
    val lastEvaluatedAt: Long? = null,
) {
    /** Causal hypotheses can be re-tested mechanically; narrative ones cannot. */
    val isCausal: Boolean
        get() = driverMetricKey != null && outcomeMetricKey != null && lagDays != null && direction != null
}

enum class HypothesisStatus {
    OPEN,
    SUPPORTED,
    REFUTED,
}

/** How the outcome metric moves on days following a high driver. */
enum class CausalDirection {
    OUTCOME_INCREASES,
    OUTCOME_DECREASES,
}
