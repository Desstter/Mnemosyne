package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.model.SearchQuery
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.repository.SearchRepository
import javax.inject.Inject

class SearchEntriesUseCase @Inject constructor(
    private val searchRepository: SearchRepository,
) {
    suspend operator fun invoke(query: SearchQuery): List<TimelineEntry> =
        if (query.text.isBlank() && query.types.isEmpty()) {
            emptyList()
        } else {
            searchRepository.search(query)
        }
}
