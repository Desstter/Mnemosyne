package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.model.EntryKind
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.repository.MetricsRepository
import javax.inject.Inject

class CreateCheckInUseCase @Inject constructor(
    private val createLifeEntry: CreateLifeEntryUseCase,
    private val metricsRepository: MetricsRepository,
    private val timeProvider: TimeProvider,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(
        mood: String,
        moodValence: Float,
        energy: Int,
        note: String? = null,
    ): String {
        val entryId = createLifeEntry(
            CreateLifeEntryUseCase.Params(
                kind = EntryKind.CHECK_IN,
                rawText = note,
                checkIn = CreateLifeEntryUseCase.CheckInDraft(mood, moodValence, energy, note),
            ),
        )

        val now = timeProvider.nowMillis()
        metricsRepository.recordAll(
            listOf(
                Metric(
                    id = idGenerator.newId(),
                    key = MetricKey.MOOD_VALENCE,
                    value = moodValence.toDouble(),
                    unit = "valence",
                    recordedAt = now,
                    sourceEntryId = entryId,
                ),
                Metric(
                    id = idGenerator.newId(),
                    key = MetricKey.ENERGY_LEVEL,
                    value = energy.toDouble(),
                    unit = "level",
                    recordedAt = now,
                    sourceEntryId = entryId,
                ),
            ),
        )
        return entryId
    }
}
