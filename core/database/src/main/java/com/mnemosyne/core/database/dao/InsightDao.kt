package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnemosyne.core.database.entity.HypothesisEntity
import com.mnemosyne.core.database.entity.InsightEntity
import com.mnemosyne.core.database.entity.InsightEntryCrossRef
import com.mnemosyne.core.database.entity.ObservationEntity
import com.mnemosyne.core.database.entity.PatternEntity
import com.mnemosyne.core.database.entity.PredictionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InsightDao {

    @Query("SELECT * FROM insights WHERE status = 'ACTIVE' ORDER BY createdAt DESC")
    fun observeActive(): Flow<List<InsightEntity>>

    @Query("SELECT * FROM insights WHERE status = 'ACTIVE' ORDER BY createdAt DESC")
    suspend fun getActive(): List<InsightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(insights: List<InsightEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(refs: List<InsightEntryCrossRef>)

    @Query("UPDATE insights SET status = :status WHERE id = :insightId")
    suspend fun setStatus(insightId: String, status: String)

    @Query("SELECT MAX(createdAt) FROM insights WHERE source != 'USER'")
    suspend fun latestGeneratedAt(): Long?

    @Query(
        "SELECT i.* FROM insights i JOIN insight_entry_cross_ref x ON i.id = x.insightId " +
            "WHERE x.entryId = :entryId ORDER BY i.createdAt DESC",
    )
    suspend fun getForEntry(entryId: String): List<InsightEntity>

    @Query("SELECT insightId FROM insight_entry_cross_ref WHERE entryId = :entryId")
    suspend fun insightIdsForEntry(entryId: String): List<String>

    @Query("DELETE FROM insight_entry_cross_ref WHERE entryId = :entryId")
    suspend fun deleteCrossRefsForEntry(entryId: String)

    @Query("SELECT COUNT(*) FROM insight_entry_cross_ref WHERE insightId = :insightId")
    suspend fun crossRefCount(insightId: String): Int

    @Query("DELETE FROM insights WHERE id = :insightId")
    suspend fun deleteById(insightId: String)

    @Query("SELECT * FROM patterns ORDER BY lastSeenAt DESC")
    fun observePatterns(): Flow<List<PatternEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPatterns(patterns: List<PatternEntity>)

    @Query("SELECT * FROM hypotheses ORDER BY updatedAt DESC")
    fun observeHypotheses(): Flow<List<HypothesisEntity>>

    @Query("SELECT * FROM hypotheses")
    suspend fun getHypotheses(): List<HypothesisEntity>

    @Query("SELECT * FROM hypotheses WHERE id = :hypothesisId")
    suspend fun getHypothesisById(hypothesisId: String): HypothesisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHypotheses(hypotheses: List<HypothesisEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObservations(observations: List<ObservationEntity>)

    @Query("SELECT * FROM observations ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecentObservations(limit: Int): Flow<List<ObservationEntity>>

    @Query("SELECT * FROM predictions ORDER BY createdAt DESC")
    fun observePredictions(): Flow<List<PredictionEntity>>

    @Query("SELECT * FROM predictions WHERE status = 'PENDING'")
    suspend fun getPendingPredictions(): List<PredictionEntity>

    @Query("SELECT * FROM predictions")
    suspend fun getPredictions(): List<PredictionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPredictions(predictions: List<PredictionEntity>)
}
