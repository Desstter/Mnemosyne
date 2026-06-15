package com.mnemosyne.sync.di

import com.mnemosyne.core.domain.sync.EnrichmentScheduler
import com.mnemosyne.core.domain.sync.GraphSyncClient
import com.mnemosyne.core.domain.sync.GraphSyncPlanner
import com.mnemosyne.core.domain.sync.GraphSyncSettingsRepository
import com.mnemosyne.core.domain.agent.ProactiveAgentScheduler
import com.mnemosyne.core.domain.agent.ProactiveAgentSettingsRepository
import com.mnemosyne.core.domain.sync.MaintenanceScheduler
import com.mnemosyne.core.domain.telemetry.DeviceUsageScheduler
import com.mnemosyne.core.domain.telemetry.DeviceUsageSettingsRepository
import com.mnemosyne.sync.WorkManagerEnrichmentScheduler
import com.mnemosyne.sync.WorkManagerMaintenanceScheduler
import com.mnemosyne.sync.agent.DataStoreProactiveAgentSettingsRepository
import com.mnemosyne.sync.agent.WorkManagerProactiveAgentScheduler
import com.mnemosyne.sync.neo4j.DataStoreGraphSyncSettingsRepository
import com.mnemosyne.sync.neo4j.DefaultGraphSyncPlanner
import com.mnemosyne.sync.neo4j.Neo4jHttpGraphSyncClient
import com.mnemosyne.sync.telemetry.DataStoreDeviceUsageSettingsRepository
import com.mnemosyne.sync.telemetry.WorkManagerDeviceUsageScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {

    @Binds
    abstract fun bindEnrichmentScheduler(impl: WorkManagerEnrichmentScheduler): EnrichmentScheduler

    @Binds
    abstract fun bindGraphSyncPlanner(impl: DefaultGraphSyncPlanner): GraphSyncPlanner

    @Binds
    abstract fun bindMaintenanceScheduler(impl: WorkManagerMaintenanceScheduler): MaintenanceScheduler

    @Binds
    abstract fun bindGraphSyncClient(impl: Neo4jHttpGraphSyncClient): GraphSyncClient

    @Binds
    abstract fun bindGraphSyncSettingsRepository(
        impl: DataStoreGraphSyncSettingsRepository,
    ): GraphSyncSettingsRepository

    @Binds
    abstract fun bindDeviceUsageSettingsRepository(
        impl: DataStoreDeviceUsageSettingsRepository,
    ): DeviceUsageSettingsRepository

    @Binds
    abstract fun bindDeviceUsageScheduler(impl: WorkManagerDeviceUsageScheduler): DeviceUsageScheduler

    @Binds
    abstract fun bindProactiveAgentSettingsRepository(
        impl: DataStoreProactiveAgentSettingsRepository,
    ): ProactiveAgentSettingsRepository

    @Binds
    abstract fun bindProactiveAgentScheduler(
        impl: WorkManagerProactiveAgentScheduler,
    ): ProactiveAgentScheduler
}
