package com.mnemosyne.core.data.repository

import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.IdentityDao
import com.mnemosyne.core.domain.model.Belief
import com.mnemosyne.core.domain.model.Concept
import com.mnemosyne.core.domain.model.IdentityProfile
import com.mnemosyne.core.domain.model.LifeTheme
import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.repository.ClusterRepository
import com.mnemosyne.core.domain.repository.IdentityRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultIdentityRepository @Inject constructor(
    private val identityDao: IdentityDao,
) : IdentityRepository {

    override fun observeProfile(): Flow<IdentityProfile?> =
        identityDao.observeProfile().map { it?.toDomain() }

    override suspend fun upsertProfile(profile: IdentityProfile) {
        identityDao.upsertProfile(profile.toEntity())
    }

    override fun observeBeliefs(): Flow<List<Belief>> =
        identityDao.observeBeliefs().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertBeliefs(beliefs: List<Belief>) {
        if (beliefs.isEmpty()) return
        identityDao.upsertBeliefs(beliefs.map { it.toEntity() })
    }

    override fun observeThemes(): Flow<List<LifeTheme>> =
        identityDao.observeThemes().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertThemes(themes: List<LifeTheme>) {
        if (themes.isEmpty()) return
        identityDao.upsertThemes(themes.map { it.toEntity() })
    }

    override fun observeConcepts(): Flow<List<Concept>> =
        identityDao.observeConcepts().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertConcepts(concepts: List<Concept>) {
        if (concepts.isEmpty()) return
        identityDao.upsertConcepts(concepts.map { it.toEntity() })
    }
}

@Singleton
class DefaultClusterRepository @Inject constructor(
    private val identityDao: IdentityDao,
) : ClusterRepository {

    override fun observeClusters(): Flow<List<MemoryCluster>> =
        identityDao.observeClusters().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertAll(clusters: List<MemoryCluster>) {
        if (clusters.isEmpty()) return
        identityDao.upsertClusters(clusters.map { it.toEntity() })
    }

    override suspend fun replaceAll(clusters: List<MemoryCluster>) {
        identityDao.replaceClusters(clusters.map { it.toEntity() })
    }
}
