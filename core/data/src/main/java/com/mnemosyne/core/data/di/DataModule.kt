package com.mnemosyne.core.data.di

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.SystemTimeProvider
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.common.UuidIdGenerator
import com.mnemosyne.core.data.media.MediaRecorderAudioRecorder
import com.mnemosyne.core.data.repository.DefaultCheckInRepository
import com.mnemosyne.core.data.repository.DefaultClusterRepository
import com.mnemosyne.core.data.repository.DefaultEmbeddingRepository
import com.mnemosyne.core.data.repository.DefaultEntityRepository
import com.mnemosyne.core.data.repository.DefaultEventRepository
import com.mnemosyne.core.data.repository.DefaultGraphRepository
import com.mnemosyne.core.data.repository.DefaultIdentityRepository
import com.mnemosyne.core.data.repository.DefaultInsightRepository
import com.mnemosyne.core.data.repository.DefaultLifeEntryRepository
import com.mnemosyne.core.data.repository.DefaultMetricsRepository
import com.mnemosyne.core.data.repository.DefaultPrivacyRepository
import com.mnemosyne.core.data.repository.DefaultSearchRepository
import com.mnemosyne.core.data.repository.DefaultSummaryRepository
import com.mnemosyne.core.data.repository.DefaultUserRepository
import com.mnemosyne.core.domain.media.AudioRecorder
import com.mnemosyne.core.domain.repository.CheckInRepository
import com.mnemosyne.core.domain.repository.ClusterRepository
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.EventRepository
import com.mnemosyne.core.domain.repository.GraphRepository
import com.mnemosyne.core.domain.repository.IdentityRepository
import com.mnemosyne.core.domain.repository.InsightRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.MetricsRepository
import com.mnemosyne.core.domain.repository.PrivacyRepository
import com.mnemosyne.core.domain.repository.SearchRepository
import com.mnemosyne.core.domain.repository.SummaryRepository
import com.mnemosyne.core.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds abstract fun bindUserRepository(impl: DefaultUserRepository): UserRepository

    @Binds abstract fun bindLifeEntryRepository(impl: DefaultLifeEntryRepository): LifeEntryRepository

    @Binds abstract fun bindEntityRepository(impl: DefaultEntityRepository): EntityRepository

    @Binds abstract fun bindRelationshipRepository(
        impl: com.mnemosyne.core.data.repository.DefaultRelationshipRepository,
    ): com.mnemosyne.core.domain.repository.RelationshipRepository

    @Binds abstract fun bindEventRepository(impl: DefaultEventRepository): EventRepository

    @Binds abstract fun bindInsightRepository(impl: DefaultInsightRepository): InsightRepository

    @Binds abstract fun bindMetricsRepository(impl: DefaultMetricsRepository): MetricsRepository

    @Binds abstract fun bindCheckInRepository(impl: DefaultCheckInRepository): CheckInRepository

    @Binds abstract fun bindSummaryRepository(impl: DefaultSummaryRepository): SummaryRepository

    @Binds abstract fun bindGraphRepository(impl: DefaultGraphRepository): GraphRepository

    @Binds abstract fun bindSearchRepository(impl: DefaultSearchRepository): SearchRepository

    @Binds abstract fun bindPrivacyRepository(impl: DefaultPrivacyRepository): PrivacyRepository

    @Binds abstract fun bindIdentityRepository(impl: DefaultIdentityRepository): IdentityRepository

    @Binds abstract fun bindClusterRepository(impl: DefaultClusterRepository): ClusterRepository

    @Binds abstract fun bindEmbeddingRepository(impl: DefaultEmbeddingRepository): EmbeddingRepository

    @Binds abstract fun bindAudioRecorder(impl: MediaRecorderAudioRecorder): AudioRecorder

    companion object {

        @Provides
        @Singleton
        fun provideTimeProvider(): TimeProvider = SystemTimeProvider()

        @Provides
        @Singleton
        fun provideIdGenerator(): IdGenerator = UuidIdGenerator()
    }
}
