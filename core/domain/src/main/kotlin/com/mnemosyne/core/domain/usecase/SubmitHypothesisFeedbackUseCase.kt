package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject

/**
 * The user's thumb on a hypothesis is just more evidence: it moves confidence
 * on the same log-odds scale as a verified prediction and persists, so the
 * nightly inference run builds on it rather than ignoring it.
 */
class SubmitHypothesisFeedbackUseCase @Inject constructor(
    private val insightRepository: InsightRepository,
) {
    suspend operator fun invoke(hypothesisId: String, positive: Boolean) =
        insightRepository.recordHypothesisFeedback(hypothesisId, positive)
}
