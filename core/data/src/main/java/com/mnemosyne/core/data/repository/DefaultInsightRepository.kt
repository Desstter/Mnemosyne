package com.mnemosyne.core.data.repository

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.ai.HypothesisCalibration
import com.mnemosyne.core.data.mapper.toDomain
import com.mnemosyne.core.data.mapper.toEntity
import com.mnemosyne.core.database.dao.InsightDao
import com.mnemosyne.core.database.entity.InsightEntryCrossRef
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightStatus
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Pattern
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultInsightRepository @Inject constructor(
    private val insightDao: InsightDao,
    private val timeProvider: TimeProvider,
) : InsightRepository {

    override fun observeInsights(): Flow<List<Insight>> =
        insightDao.observeActive().map { list -> list.map { it.toDomain() } }

    override suspend fun getActive(): List<Insight> =
        insightDao.getActive().map { it.toDomain() }

    override suspend fun getForEntry(entryId: String): List<Insight> =
        insightDao.getForEntry(entryId).map { it.toDomain() }

    override suspend fun insertAll(insights: List<Insight>) {
        if (insights.isEmpty()) return
        insightDao.insertAll(insights.map { it.toEntity() })
        val refs = insights.flatMap { insight ->
            insight.relatedEntryIds.map { entryId -> InsightEntryCrossRef(insight.id, entryId) }
        }
        if (refs.isNotEmpty()) {
            insightDao.insertCrossRefs(refs)
        }
    }

    override suspend fun latestGeneratedAt(): Long? = insightDao.latestGeneratedAt()

    override suspend fun setStatus(insightId: String, status: InsightStatus) {
        insightDao.setStatus(insightId, status.name)
    }

    override fun observePatterns(): Flow<List<Pattern>> =
        insightDao.observePatterns().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertPatterns(patterns: List<Pattern>) {
        if (patterns.isEmpty()) return
        insightDao.upsertPatterns(patterns.map { it.toEntity() })
    }

    override fun observeHypotheses(): Flow<List<Hypothesis>> =
        insightDao.observeHypotheses().map { list -> list.map { it.toDomain() } }

    override suspend fun upsertHypotheses(hypotheses: List<Hypothesis>) {
        if (hypotheses.isEmpty()) return
        insightDao.upsertHypotheses(hypotheses.map { it.toEntity() })
    }

    override suspend fun insertObservations(observations: List<Observation>) {
        if (observations.isEmpty()) return
        insightDao.insertObservations(observations.map { it.toEntity() })
    }

    override suspend fun getHypotheses(): List<Hypothesis> =
        insightDao.getHypotheses().map { it.toDomain() }

    override suspend fun recordHypothesisFeedback(hypothesisId: String, positive: Boolean) {
        val current = insightDao.getHypothesisById(hypothesisId)?.toDomain() ?: return
        val updated = HypothesisCalibration.applyUserFeedback(current, positive, timeProvider.nowMillis())
        insightDao.upsertHypotheses(listOf(updated.toEntity()))
    }

    override fun observeRecentObservations(limit: Int): Flow<List<Observation>> =
        insightDao.observeRecentObservations(limit).map { list -> list.map { it.toDomain() } }

    override fun observePredictions(): Flow<List<Prediction>> =
        insightDao.observePredictions().map { list -> list.map { it.toDomain() } }

    override suspend fun getPendingPredictions(): List<Prediction> =
        insightDao.getPendingPredictions().map { it.toDomain() }

    override suspend fun getPredictions(): List<Prediction> =
        insightDao.getPredictions().map { it.toDomain() }

    override suspend fun upsertPredictions(predictions: List<Prediction>) {
        if (predictions.isEmpty()) return
        insightDao.upsertPredictions(predictions.map { it.toEntity() })
    }
}
