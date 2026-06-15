package com.mnemosyne.core.domain.model

/**
 * A falsifiable forecast derived from a hypothesis. It is stored before the
 * fact and verified after [windowEndAt] against what actually happened, so
 * the system earns a calibration record (hit rate) instead of asserting with
 * unfounded confidence.
 *
 * Machine-checkable predictions say: during the window, on days where the
 * condition holds ([conditionMetricKey] [conditionComparator] [conditionThreshold],
 * evaluated [lagDays] before the outcome day), the outcome metric will be
 * [comparator] [threshold]. If the condition never triggers inside the
 * window the prediction resolves as [PredictionStatus.UNVERIFIABLE].
 */
data class Prediction(
    val id: String,
    val hypothesisId: String?,
    val statement: String,
    val metricKey: String?,
    val comparator: PredictionComparator?,
    val threshold: Double?,
    val conditionMetricKey: String? = null,
    val conditionComparator: PredictionComparator? = null,
    val conditionThreshold: Double? = null,
    /** Days between the condition day and the predicted outcome day. */
    val lagDays: Int = 0,
    val windowStartAt: Long,
    val windowEndAt: Long,
    /** Confidence in [0, 1] at the moment the prediction was made. */
    val confidence: Float,
    val status: PredictionStatus = PredictionStatus.PENDING,
    val createdAt: Long,
    val verifiedAt: Long? = null,
    /** Human-readable account of how verification went. */
    val outcomeNote: String? = null,
)

enum class PredictionStatus {
    PENDING,
    HIT,
    MISS,
    UNVERIFIABLE,
}

enum class PredictionComparator {
    BELOW,
    ABOVE,
}
