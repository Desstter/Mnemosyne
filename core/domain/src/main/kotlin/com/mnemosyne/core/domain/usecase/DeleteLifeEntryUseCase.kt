package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.repository.LifeEntryRepository
import javax.inject.Inject

class DeleteLifeEntryUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
) {
    suspend operator fun invoke(entryId: String) {
        lifeEntryRepository.delete(entryId)
    }
}
