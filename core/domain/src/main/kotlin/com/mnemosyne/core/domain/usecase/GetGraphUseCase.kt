package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.GraphSnapshot
import com.mnemosyne.core.domain.repository.GraphRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class GetGraphUseCase @Inject constructor(
    private val graphRepository: GraphRepository,
) {
    suspend operator fun invoke(centerEntityId: String? = null, sinceMillis: Long? = null): GraphSnapshot =
        graphRepository.snapshot(centerEntityId, sinceMillis)

    fun observe(centerEntityId: String? = null, sinceMillis: Long? = null): Flow<GraphSnapshot> =
        graphRepository.observeGraph(centerEntityId, sinceMillis)
}
