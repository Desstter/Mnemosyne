package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.repository.ClusterRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveMemoryClustersUseCase @Inject constructor(
    private val clusterRepository: ClusterRepository,
) {
    operator fun invoke(): Flow<List<MemoryCluster>> =
        clusterRepository.observeClusters()
}
