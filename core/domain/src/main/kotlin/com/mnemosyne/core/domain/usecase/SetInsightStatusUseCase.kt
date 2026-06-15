package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.InsightStatus
import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject

/**
 * User verdict on an insight: 👎 → [InsightStatus.REJECTED] (hidden from the
 * active list), 👍 → keep [InsightStatus.ACTIVE]. No new column needed; the
 * insight's own status carries the feedback.
 */
class SetInsightStatusUseCase @Inject constructor(
    private val insightRepository: InsightRepository,
) {
    suspend operator fun invoke(insightId: String, status: InsightStatus) =
        insightRepository.setStatus(insightId, status)
}
