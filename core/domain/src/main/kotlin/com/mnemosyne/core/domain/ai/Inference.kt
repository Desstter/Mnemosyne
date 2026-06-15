package com.mnemosyne.core.domain.ai

import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Prediction

/**
 * Active inference over the world model. One nightly cycle:
 * observations → contrast against open hypotheses → confidence update →
 * new falsifiable predictions → verification of expired ones.
 *
 * The engine is a pure function over [InferenceInput]: persistence and data
 * loading stay in the caller, which keeps every statistical decision
 * unit-testable without a database.
 */
interface InferenceEngine {
    fun infer(input: InferenceInput): InferenceResult
}

data class InferenceInput(
    val nowMillis: Long,
    /** Metric window the statistics run on (typically ~90 days). */
    val metrics: List<Metric>,
    /** Active entities, for naming what disappeared from the record. */
    val entities: List<KnowledgeEntity>,
    /** Capture timestamps of the entries mentioning each entity. */
    val mentionTimestamps: Map<String, List<Long>>,
    /** Every stored hypothesis; the engine re-evaluates the causal ones. */
    val hypotheses: List<Hypothesis>,
    /** Predictions still awaiting verification. */
    val pendingPredictions: List<Prediction>,
)

data class InferenceResult(
    /** Anomalies vs. personal baseline and silences (what stopped happening). */
    val observations: List<Observation>,
    /** New and re-evaluated hypotheses, ready to upsert. */
    val hypotheses: List<Hypothesis>,
    /** Pending predictions resolved as HIT / MISS / UNVERIFIABLE. */
    val verifiedPredictions: List<Prediction>,
    /** Fresh falsifiable predictions for the coming window. */
    val newPredictions: List<Prediction>,
)
