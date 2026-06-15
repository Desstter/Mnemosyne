package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import javax.inject.Inject

class UpdateLifeEntryUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(entry: LifeEntry) {
        lifeEntryRepository.update(entry.copy(updatedAt = timeProvider.nowMillis()))
    }
}
