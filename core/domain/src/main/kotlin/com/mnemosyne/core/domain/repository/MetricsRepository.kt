package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.DashboardSnapshot
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.MetricPoint
import kotlinx.coroutines.flow.Flow

interface MetricsRepository {
    suspend fun record(metric: Metric)

    suspend fun recordAll(metrics: List<Metric>)

    suspend fun getAll(since: Long): List<Metric>

    suspend fun series(key: MetricKey, since: Long): List<MetricPoint>

    fun observeDashboard(): Flow<DashboardSnapshot>
}
