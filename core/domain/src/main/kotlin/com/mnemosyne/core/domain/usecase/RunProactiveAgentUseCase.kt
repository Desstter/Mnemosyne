package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.agent.ProactiveAgentSettingsRepository
import com.mnemosyne.core.domain.agent.ProactiveMessage
import com.mnemosyne.core.domain.model.HypothesisStatus
import com.mnemosyne.core.domain.model.PredictionStatus
import com.mnemosyne.core.domain.repository.InsightRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * The interruption criterion, as pure domain logic: scans the world model for
 * the single most salient thing that became true since the last notification
 * and, if the agent is enabled and the rate limit allows, returns it as a
 * [ProactiveMessage] (advancing the watermark so it never repeats). The Android
 * side just posts whatever this returns. Returns null when there is nothing
 * worth saying.
 */
class RunProactiveAgentUseCase @Inject constructor(
    private val settingsRepository: ProactiveAgentSettingsRepository,
    private val insightRepository: InsightRepository,
    private val timeProvider: TimeProvider,
) {

    suspend operator fun invoke(): ProactiveMessage? {
        val settings = settingsRepository.settings.first()
        if (!settings.enabled) return null

        val now = timeProvider.nowMillis()
        val since = settings.lastNotifiedAt ?: 0L
        if (now - since < MIN_INTERVAL_MILLIS) return null

        val candidate = selectCandidate(since) ?: return null
        settingsRepository.recordNotifiedAt(now)
        return candidate.message
    }

    private suspend fun selectCandidate(since: Long): Candidate? {
        val candidates = mutableListOf<Candidate>()

        // Freshly supported hypotheses — the most meaningful thing to surface.
        insightRepository.getHypotheses()
            .filter { it.status == HypothesisStatus.SUPPORTED && (it.lastEvaluatedAt ?: it.updatedAt) > since }
            .forEach {
                candidates += Candidate(
                    priority = 3,
                    at = it.lastEvaluatedAt ?: it.updatedAt,
                    message = ProactiveMessage(title = "Una hipótesis cobró fuerza", body = it.statement),
                )
            }

        // Predictions whose window just resolved.
        insightRepository.getPredictions()
            .filter {
                (it.status == PredictionStatus.HIT || it.status == PredictionStatus.MISS) &&
                    (it.verifiedAt ?: 0L) > since
            }
            .forEach {
                val hit = it.status == PredictionStatus.HIT
                candidates += Candidate(
                    priority = 2,
                    at = it.verifiedAt ?: 0L,
                    message = ProactiveMessage(
                        title = if (hit) "Acerté una predicción sobre ti" else "Una predicción no se cumplió",
                        body = it.statement,
                    ),
                )
            }

        // New anomalies and silences.
        insightRepository.observeRecentObservations(MAX_OBSERVATIONS).first()
            .filter { it.createdAt > since }
            .forEach {
                candidates += Candidate(
                    priority = 1,
                    at = it.createdAt,
                    message = ProactiveMessage(title = "Algo de tu vida cambió", body = it.statement),
                )
            }

        // Highest priority wins; within a priority, the most recent.
        return candidates.maxWithOrNull(compareBy({ it.priority }, { it.at }))
    }

    private data class Candidate(val priority: Int, val at: Long, val message: ProactiveMessage)

    private companion object {
        /** ~ once per day, so the agent stays a signal and not noise. */
        const val MIN_INTERVAL_MILLIS = 20L * 60 * 60 * 1000
        const val MAX_OBSERVATIONS = 20
    }
}
