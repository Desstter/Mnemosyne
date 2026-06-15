package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject

class GetInsightsUseCase @Inject constructor(
    private val insightRepository: InsightRepository,
) {
    suspend operator fun invoke(): List<Insight> =
        insightRepository.getActive()
}
