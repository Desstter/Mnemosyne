package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.MemoryCluster
import kotlinx.coroutines.flow.Flow

interface ClusterRepository {
    fun observeClusters(): Flow<List<MemoryCluster>>

    suspend fun upsertAll(clusters: List<MemoryCluster>)

    /** Clusters are a derived view: each recomputation replaces the previous one. */
    suspend fun replaceAll(clusters: List<MemoryCluster>)
}
