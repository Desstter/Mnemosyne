package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.Event
import kotlinx.coroutines.flow.Flow

interface EventRepository {
    suspend fun insertAll(events: List<Event>)

    suspend fun getForEntry(entryId: String): List<Event>

    fun observeRecent(limit: Int): Flow<List<Event>>
}
