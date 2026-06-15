package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.DashboardSnapshot
import com.mnemosyne.core.domain.repository.MetricsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveMetricsUseCase @Inject constructor(
    private val metricsRepository: MetricsRepository,
) {
    operator fun invoke(): Flow<DashboardSnapshot> =
        metricsRepository.observeDashboard()
}
