package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.InferenceEngine
import com.mnemosyne.core.domain.ai.InferenceInput
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.InsightRepository
import com.mnemosyne.core.domain.repository.MetricsRepository
import javax.inject.Inject

/**
 * One inference cycle over the world model: verifies the predictions whose
 * window expired, re-tests every open causal hypothesis against fresh data,
 * records baseline anomalies and silences, and leaves new falsifiable
 * predictions queued for a future run. Everything it writes has stable ids,
 * so re-running converges instead of duplicating.
 */
class RunInferenceUseCase @Inject constructor(
    private val metricsRepository: MetricsRepository,
    private val entityRepository: EntityRepository,
    private val insightRepository: InsightRepository,
    private val inferenceEngine: InferenceEngine,
    private val timeProvider: TimeProvider,
) {

    suspend operator fun invoke() {
        val now = timeProvider.nowMillis()
        val result = inferenceEngine.infer(
            InferenceInput(
                nowMillis = now,
                metrics = metricsRepository.getAll(now - WINDOW_MILLIS),
                entities = entityRepository.getAll(),
                mentionTimestamps = entityRepository.mentionTimestamps(WATCHED_TYPES),
                hypotheses = insightRepository.getHypotheses(),
                pendingPredictions = insightRepository.getPendingPredictions(),
            ),
        )
        insightRepository.insertObservations(result.observations)
        insightRepository.upsertHypotheses(result.hypotheses)
        insightRepository.upsertPredictions(result.verifiedPredictions + result.newPredictions)
    }

    private companion object {
        const val WINDOW_MILLIS = 90L * 24 * 60 * 60 * 1000
        val WATCHED_TYPES = listOf(EntityType.PERSON, EntityType.ACTIVITY, EntityType.HABIT)
    }
}
