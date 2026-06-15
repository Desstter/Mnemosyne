package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.EntryKind
import javax.inject.Inject

class CreateTextEntryUseCase @Inject constructor(
    private val createLifeEntry: CreateLifeEntryUseCase,
) {
    suspend operator fun invoke(text: String, tagNames: List<String> = emptyList()): String =
        createLifeEntry(
            CreateLifeEntryUseCase.Params(
                kind = EntryKind.TEXT,
                rawText = text,
                tagNames = tagNames,
            ),
        )
}
