package com.mnemosyne.core.data.repository

import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.EventDao
import com.mnemosyne.core.domain.model.Event
import com.mnemosyne.core.domain.repository.EventRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultEventRepository @Inject constructor(
    private val eventDao: EventDao,
) : EventRepository {

    override suspend fun insertAll(events: List<Event>) {
        if (events.isEmpty()) return
        eventDao.insertAll(events.map { it.toEntity() })
    }

    override suspend fun getForEntry(entryId: String): List<Event> =
        eventDao.getForEntry(entryId).map { it.toDomain() }

    override fun observeRecent(limit: Int): Flow<List<Event>> =
        eventDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }
}
