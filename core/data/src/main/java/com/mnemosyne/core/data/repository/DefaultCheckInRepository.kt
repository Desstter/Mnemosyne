package com.mnemosyne.core.data.repository

import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.CheckInDao
import com.mnemosyne.core.domain.model.CheckIn
import com.mnemosyne.core.domain.repository.CheckInRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultCheckInRepository @Inject constructor(
    private val checkInDao: CheckInDao,
) : CheckInRepository {

    override suspend fun create(checkIn: CheckIn) {
        checkInDao.insert(checkIn.toEntity())
    }

    override fun observeRecent(since: Long): Flow<List<CheckIn>> =
        checkInDao.observeSince(since).map { list -> list.map { it.toDomain() } }
}
