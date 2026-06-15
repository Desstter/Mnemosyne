package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveTimelineUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
) {
    operator fun invoke(): Flow<List<TimelineEntry>> =
        lifeEntryRepository.observeTimeline()
}
