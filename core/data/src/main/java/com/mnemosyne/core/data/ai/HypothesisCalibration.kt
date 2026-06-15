package com.mnemosyne.core.data.ai

import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import kotlin.math.exp
import kotlin.math.ln

/**
 * Shared confidence calibration for hypotheses: the log-odds update and the
 * status verdict. Used both by the nightly [StatisticalInferenceEngine] retests
 * and by explicit user feedback (👍/👎), so a thumb and a verified prediction
 * move confidence on the very same scale instead of via two divergent formulas.
 */
internal object HypothesisCalibration {

    const val CONFIDENCE_FLOOR = 0.02
    const val CONFIDENCE_CEILING = 0.98
    const val SUPPORTED_CONFIDENCE = 0.85f
    const val REFUTED_CONFIDENCE = 0.15f
    const val MIN_VERDICT_EVIDENCE = 3

    /**
     * Strength of one explicit user thumb in log-odds space. Sits between a
     * fresh causal scan (0.6) and a verified prediction (0.45): a deliberate
     * opinion is strong evidence, but a single click should not, on its own,
     * flip a hypothesis to SUPPORTED/REFUTED (that still needs the count gate).
     */
    const val ALPHA_USER = 0.5

    /** Bayes-flavored update: move confidence in log-odds space, never overwrite. */
    fun shiftLogOdds(confidence: Float, delta: Double): Float {
        val clamped = confidence.toDouble().coerceIn(CONFIDENCE_FLOOR, CONFIDENCE_CEILING)
        val logOdds = ln(clamped / (1 - clamped)) + delta
        return (1.0 / (1.0 + exp(-logOdds))).coerceIn(CONFIDENCE_FLOOR, CONFIDENCE_CEILING).toFloat()
    }

    fun statusFor(confidence: Float, support: Int, contradiction: Int): HypothesisStatus = when {
        confidence >= SUPPORTED_CONFIDENCE && support >= MIN_VERDICT_EVIDENCE -> HypothesisStatus.SUPPORTED
        confidence <= REFUTED_CONFIDENCE && contradiction >= MIN_VERDICT_EVIDENCE -> HypothesisStatus.REFUTED
        else -> HypothesisStatus.OPEN
    }

    /** Applies one explicit user thumb to a hypothesis, on the same scale as automated evidence. */
    fun applyUserFeedback(hypothesis: Hypothesis, positive: Boolean, now: Long): Hypothesis {
        val delta = if (positive) ALPHA_USER else -ALPHA_USER
        val confidence = shiftLogOdds(hypothesis.confidence, delta)
        val support = hypothesis.supportCount + if (positive) 1 else 0
        val contradiction = hypothesis.contradictionCount + if (positive) 0 else 1
        return hypothesis.copy(
            confidence = confidence,
            status = statusFor(confidence, support, contradiction),
            supportCount = support,
            contradictionCount = contradiction,
            updatedAt = now,
            lastEvaluatedAt = now,
        )
    }
}
