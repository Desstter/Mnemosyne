package com.mnemosyne.core.data.repository

import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.SummaryDao
import com.mnemosyne.core.domain.model.DailySummary
import com.mnemosyne.core.domain.repository.SummaryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultSummaryRepository @Inject constructor(
    private val summaryDao: SummaryDao,
) : SummaryRepository {

    override suspend fun getByDay(epochDay: Long): DailySummary? =
        summaryDao.getByDay(epochDay)?.toDomain()

    override suspend fun upsert(summary: DailySummary) {
        summaryDao.upsert(summary.toEntity())
    }

    override fun observeRecent(limit: Int): Flow<List<DailySummary>> =
        summaryDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }
}
