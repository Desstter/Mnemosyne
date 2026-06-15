package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.model.DailySummary
import com.mnemosyne.core.domain.repository.SummaryRepository
import javax.inject.Inject

class GetDailySummaryUseCase @Inject constructor(
    private val summaryRepository: SummaryRepository,
    private val timeProvider: TimeProvider,
) {
    /** Returns the stored summary for the day, or null when not yet generated. */
    suspend operator fun invoke(epochDay: Long = todayEpochDay()): DailySummary? =
        summaryRepository.getByDay(epochDay)

    private fun todayEpochDay(): Long =
        timeProvider.nowMillis() / MILLIS_PER_DAY

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
