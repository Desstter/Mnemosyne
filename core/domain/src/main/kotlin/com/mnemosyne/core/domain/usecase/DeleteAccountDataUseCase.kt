package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.repository.PrivacyRepository
import javax.inject.Inject

class DeleteAccountDataUseCase @Inject constructor(
    private val privacyRepository: PrivacyRepository,
) {
    suspend operator fun invoke() {
        privacyRepository.wipeAll()
    }
}
