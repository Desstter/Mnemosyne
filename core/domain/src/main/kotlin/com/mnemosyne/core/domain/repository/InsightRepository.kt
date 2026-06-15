package com.mnemosyne.core.domain.repository

import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightStatus
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Pattern
import com.mnemosyne.core.domain.model.Prediction
import kotlinx.coroutines.flow.Flow

interface InsightRepository {
    fun observeInsights(): Flow<List<Insight>>

    suspend fun getActive(): List<Insight>

    suspend fun getForEntry(entryId: String): List<Insight>

    suspend fun insertAll(insights: List<Insight>)

    /** When the last generated (non-user) insight was created, for debouncing. */
    suspend fun latestGeneratedAt(): Long?

    suspend fun setStatus(insightId: String, status: InsightStatus)

    fun observePatterns(): Flow<List<Pattern>>

    suspend fun upsertPatterns(patterns: List<Pattern>)

    fun observeHypotheses(): Flow<List<Hypothesis>>

    suspend fun getHypotheses(): List<Hypothesis>

    suspend fun upsertHypotheses(hypotheses: List<Hypothesis>)

    /**
     * Records an explicit user thumb on a hypothesis: nudges its confidence in
     * log-odds space (same scale as automated evidence) and bumps the
     * support/contradiction counts. No-op if the hypothesis no longer exists.
     */
    suspend fun recordHypothesisFeedback(hypothesisId: String, positive: Boolean)

    suspend fun insertObservations(observations: List<Observation>)

    fun observeRecentObservations(limit: Int): Flow<List<Observation>>

    fun observePredictions(): Flow<List<Prediction>>

    suspend fun getPendingPredictions(): List<Prediction>

    suspend fun getPredictions(): List<Prediction>

    suspend fun upsertPredictions(predictions: List<Prediction>)
}
