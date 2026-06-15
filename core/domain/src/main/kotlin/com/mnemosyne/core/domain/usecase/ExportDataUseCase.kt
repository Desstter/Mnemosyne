package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.ExportResult
import com.mnemosyne.core.domain.repository.PrivacyRepository
import javax.inject.Inject

class ExportDataUseCase @Inject constructor(
    private val privacyRepository: PrivacyRepository,
) {
    suspend operator fun invoke(): ExportResult =
        privacyRepository.exportAll()
}
