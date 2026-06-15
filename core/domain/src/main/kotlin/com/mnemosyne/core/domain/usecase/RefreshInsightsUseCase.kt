package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.InsightContext
import com.mnemosyne.core.domain.ai.InsightGenerator
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.InsightRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.MetricsRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import javax.inject.Inject

/**
 * Regenerates the AI insights over the recent window. Debounced: insights read
 * the last weeks of data, so regenerating them on every captured entry is the
 * most expensive call in the app for almost no new signal. On-entry refreshes
 * are skipped while a recent generation is still fresh; the nightly digest
 * passes [force] to guarantee at least one fresh batch per day.
 */
class RefreshInsightsUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val metricsRepository: MetricsRepository,
    private val entityRepository: EntityRepository,
    private val relationshipRepository: RelationshipRepository,
    private val insightRepository: InsightRepository,
    private val insightGenerator: InsightGenerator,
    private val timeProvider: TimeProvider,
) {

    suspend operator fun invoke(force: Boolean = false) {
        val now = timeProvider.nowMillis()
        if (!force) {
            val latest = insightRepository.latestGeneratedAt() ?: 0L
            if (now - latest < MIN_INTERVAL_MILLIS) return
        }
        val context = InsightContext(
            entries = lifeEntryRepository.getAllActive().take(RECENT_ENTRY_LIMIT),
            metrics = metricsRepository.getAll(now - METRIC_WINDOW_MILLIS),
            entities = entityRepository.getAll(),
            relationships = relationshipRepository.getAll(),
        )
        if (context.entries.isEmpty()) return
        insightRepository.insertAll(insightGenerator.generate(context))
    }

    private companion object {
        const val MIN_INTERVAL_MILLIS = 6L * 60 * 60 * 1000
        const val METRIC_WINDOW_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val RECENT_ENTRY_LIMIT = 60
    }
}
