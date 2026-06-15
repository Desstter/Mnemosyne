package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Live view of the inference loop: hypotheses, predictions and observations. */
class ObserveWorldModelUseCase @Inject constructor(
    private val insightRepository: InsightRepository,
) {
    operator fun invoke(): Flow<WorldModelSnapshot> = combine(
        insightRepository.observeHypotheses(),
        insightRepository.observePredictions(),
        insightRepository.observeRecentObservations(MAX_OBSERVATIONS),
    ) { hypotheses, predictions, observations ->
        WorldModelSnapshot(hypotheses, predictions, observations)
    }

    private companion object {
        const val MAX_OBSERVATIONS = 20
    }
}

data class WorldModelSnapshot(
    val hypotheses: List<Hypothesis>,
    val predictions: List<Prediction>,
    val observations: List<Observation>,
)
