package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mnemosyne.core.database.entity.BeliefEntity
import com.mnemosyne.core.database.entity.ConceptEntity
import com.mnemosyne.core.database.entity.IdentityProfileEntity
import com.mnemosyne.core.database.entity.LifeThemeEntity
import com.mnemosyne.core.database.entity.MemoryClusterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IdentityDao {

    @Query("SELECT * FROM identity_profiles LIMIT 1")
    fun observeProfile(): Flow<IdentityProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: IdentityProfileEntity)

    @Query("SELECT * FROM beliefs ORDER BY lastExpressedAt DESC")
    fun observeBeliefs(): Flow<List<BeliefEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBeliefs(beliefs: List<BeliefEntity>)

    @Query("SELECT * FROM life_themes ORDER BY salience DESC")
    fun observeThemes(): Flow<List<LifeThemeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThemes(themes: List<LifeThemeEntity>)

    @Query("SELECT * FROM concepts ORDER BY salience DESC")
    fun observeConcepts(): Flow<List<ConceptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConcepts(concepts: List<ConceptEntity>)

    @Query("SELECT * FROM memory_clusters ORDER BY updatedAt DESC")
    fun observeClusters(): Flow<List<MemoryClusterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClusters(clusters: List<MemoryClusterEntity>)

    @Query("DELETE FROM memory_clusters")
    suspend fun clearClusters()

    @Transaction
    suspend fun replaceClusters(clusters: List<MemoryClusterEntity>) {
        clearClusters()
        upsertClusters(clusters)
    }
}
