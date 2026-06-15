package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.DailySummary
import kotlinx.coroutines.flow.Flow

interface SummaryRepository {
    suspend fun getByDay(epochDay: Long): DailySummary?

    suspend fun upsert(summary: DailySummary)

    fun observeRecent(limit: Int): Flow<List<DailySummary>>
}
