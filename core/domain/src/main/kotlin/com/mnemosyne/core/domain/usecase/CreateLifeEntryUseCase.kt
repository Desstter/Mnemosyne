package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.media.RecordedAudio
import com.mnemosyne.core.domain.model.AssetType
import com.mnemosyne.core.domain.model.CheckIn
import com.mnemosyne.core.domain.model.EntryAsset
import com.mnemosyne.core.domain.model.EntryKind
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.ProcessingState
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.UserRepository
import com.mnemosyne.core.domain.sync.EnrichmentScheduler
import javax.inject.Inject

/**
 * Central capture use case: persists a new experience and schedules its
 * background enrichment. All other capture use cases delegate here.
 */
class CreateLifeEntryUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val userRepository: UserRepository,
    private val enrichmentScheduler: EnrichmentScheduler,
    private val timeProvider: TimeProvider,
    private val idGenerator: IdGenerator,
) {
    data class Params(
        val kind: EntryKind,
        val rawText: String? = null,
        val audio: RecordedAudio? = null,
        val checkIn: CheckInDraft? = null,
        val tagNames: List<String> = emptyList(),
        val capturedAt: Long? = null,
    )

    data class CheckInDraft(
        val mood: String,
        val moodValence: Float,
        val energy: Int,
        val note: String? = null,
    )

    suspend operator fun invoke(params: Params): String {
        val user = userRepository.ensureUser()
        val now = timeProvider.nowMillis()
        val entryId = idGenerator.newId()

        val entry = LifeEntry(
            id = entryId,
            userId = user.id,
            kind = params.kind,
            capturedAt = params.capturedAt ?: now,
            createdAt = now,
            updatedAt = now,
            rawText = params.rawText?.takeIf { it.isNotBlank() },
            processingState = ProcessingState.RAW,
        )

        val assets = params.audio?.let { audio ->
            listOf(
                EntryAsset(
                    id = idGenerator.newId(),
                    entryId = entryId,
                    type = AssetType.AUDIO,
                    uri = audio.filePath,
                    mimeType = audio.mimeType,
                    durationMillis = audio.durationMillis,
                    sizeBytes = audio.sizeBytes,
                    createdAt = now,
                ),
            )
        }.orEmpty()

        val checkIn = params.checkIn?.let { draft ->
            CheckIn(
                id = idGenerator.newId(),
                entryId = entryId,
                mood = draft.mood,
                moodValence = draft.moodValence,
                energy = draft.energy,
                note = draft.note,
                createdAt = now,
            )
        }

        lifeEntryRepository.create(entry, assets, checkIn, params.tagNames)
        enrichmentScheduler.schedule(entryId)
        return entryId
    }
}
