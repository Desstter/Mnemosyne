package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.repository.MetricsRepository
import javax.inject.Inject

class GetMetricsUseCase @Inject constructor(
    private val metricsRepository: MetricsRepository,
) {
    suspend operator fun invoke(since: Long): List<Metric> =
        metricsRepository.getAll(since)
}
