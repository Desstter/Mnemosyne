package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import javax.inject.Inject

class GetTimelineUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
) {
    suspend operator fun invoke(): List<TimelineEntry> =
        lifeEntryRepository.getTimelineSnapshot()
}
