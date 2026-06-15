package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.CheckIn
import kotlinx.coroutines.flow.Flow

interface CheckInRepository {
    suspend fun create(checkIn: CheckIn)

    fun observeRecent(since: Long): Flow<List<CheckIn>>
}
