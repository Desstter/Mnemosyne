package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.LifeEntryDetails
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class GetLifeEntryDetailsUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
) {
    /** Reactive: the detail screen updates live as enrichment lands. */
    operator fun invoke(entryId: String): Flow<LifeEntryDetails?> =
        lifeEntryRepository.observeDetails(entryId)

    suspend fun snapshot(entryId: String): LifeEntryDetails? =
        lifeEntryRepository.getDetails(entryId)
}
