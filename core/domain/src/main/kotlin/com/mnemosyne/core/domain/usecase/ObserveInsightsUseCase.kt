package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveInsightsUseCase @Inject constructor(
    private val insightRepository: InsightRepository,
) {
    operator fun invoke(): Flow<List<Insight>> =
        insightRepository.observeInsights()
}
