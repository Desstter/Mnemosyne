package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.SearchQuery
import com.mnemosyne.core.domain.model.TimelineEntry

interface SearchRepository {
    /** Full-text search over original text, transcripts and summaries. */
    suspend fun search(query: SearchQuery): List<TimelineEntry>
}
