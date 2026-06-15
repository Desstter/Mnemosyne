package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.media.RecordedAudio
import com.mnemosyne.core.domain.model.EntryKind
import javax.inject.Inject

class CreateAudioEntryUseCase @Inject constructor(
    private val createLifeEntry: CreateLifeEntryUseCase,
) {
    suspend operator fun invoke(audio: RecordedAudio, note: String? = null): String =
        createLifeEntry(
            CreateLifeEntryUseCase.Params(
                kind = if (note.isNullOrBlank()) EntryKind.AUDIO else EntryKind.MIXED,
                rawText = note,
                audio = audio,
            ),
        )
}
