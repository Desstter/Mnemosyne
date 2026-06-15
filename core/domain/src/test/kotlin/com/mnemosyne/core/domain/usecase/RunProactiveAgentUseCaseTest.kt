package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.agent.ProactiveAgentSettings
import com.mnemosyne.core.domain.agent.ProactiveAgentSettingsRepository
import com.mnemosyne.core.domain.model.CausalDirection
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightStatus
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Pattern
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.model.PredictionStatus
import com.mnemosyne.core.domain.repository.InsightRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunProactiveAgentUseCaseTest {

    private val day = 24L * 60 * 60 * 1000

    @Test
    fun `no-op when agent disabled`() = runTest {
        val settings = FakeSettings(ProactiveAgentSettings(enabled = false))
        val useCase = useCase(settings, observations = listOf(observation(at = 10)))

        assertNull(useCase())
        assertNull(settings.current.lastNotifiedAt)
    }

    @Test
    fun `emits the most salient new item and advances the watermark`() = runTest {
        val now = 100 * day
        val settings = FakeSettings(ProactiveAgentSettings(enabled = true, lastNotifiedAt = 90 * day))
        val useCase = useCase(
            settings,
            now = now,
            hypotheses = listOf(supportedHypothesis(updatedAt = 99 * day)),
            observations = listOf(observation(at = 99 * day)),
        )

        val message = useCase()

        // Supported hypothesis (priority 3) wins over the observation (priority 1).
        assertNotNull(message)
        assertTrue(message!!.title.contains("hipótesis"))
        assertEquals(now, settings.current.lastNotifiedAt)
    }

    @Test
    fun `respects the rate limit`() = runTest {
        val now = 100 * day
        val settings = FakeSettings(
            ProactiveAgentSettings(enabled = true, lastNotifiedAt = now - 2 * 60 * 60 * 1000),
        )
        val useCase = useCase(settings, now = now, observations = listOf(observation(at = now - 1000)))

        assertNull("within the min interval, stays quiet", useCase())
    }

    @Test
    fun `nothing new since the watermark yields no message`() = runTest {
        val now = 100 * day
        val settings = FakeSettings(ProactiveAgentSettings(enabled = true, lastNotifiedAt = 95 * day))
        val useCase = useCase(settings, now = now, observations = listOf(observation(at = 80 * day)))

        assertNull(useCase())
    }

    // region helpers

    private fun useCase(
        settings: FakeSettings,
        now: Long = 100 * day,
        hypotheses: List<Hypothesis> = emptyList(),
        predictions: List<Prediction> = emptyList(),
        observations: List<Observation> = emptyList(),
    ) = RunProactiveAgentUseCase(
        settingsRepository = settings,
        insightRepository = FakeInsightRepository(hypotheses, predictions, observations),
        timeProvider = object : TimeProvider {
            override fun nowMillis(): Long = now
        },
    )

    private fun supportedHypothesis(updatedAt: Long) = Hypothesis(
        id = "hyp-1",
        statement = "Los días con más pantalla duermes menos.",
        rationale = "",
        confidence = 0.9f,
        status = HypothesisStatus.SUPPORTED,
        createdAt = 0,
        updatedAt = updatedAt,
        driverMetricKey = "screen_time_minutes",
        outcomeMetricKey = "sleep_hours",
        lagDays = 0,
        direction = CausalDirection.OUTCOME_DECREASES,
        lastEvaluatedAt = updatedAt,
    )

    private fun observation(at: Long) = Observation(
        id = "obs-$at",
        statement = "Esta semana tu ánimo está por debajo de tu normal.",
        createdAt = at,
    )

    private class FakeSettings(initial: ProactiveAgentSettings) : ProactiveAgentSettingsRepository {
        var current = initial
            private set

        override val settings: Flow<ProactiveAgentSettings> get() = flowOf(current)
        override suspend fun setEnabled(enabled: Boolean) {
            current = current.copy(enabled = enabled)
        }

        override suspend fun recordNotifiedAt(timestamp: Long) {
            current = current.copy(lastNotifiedAt = timestamp)
        }
    }

    private class FakeInsightRepository(
        private val hypotheses: List<Hypothesis>,
        private val predictions: List<Prediction>,
        private val observations: List<Observation>,
    ) : InsightRepository {
        override suspend fun getHypotheses(): List<Hypothesis> = hypotheses
        override suspend fun getPredictions(): List<Prediction> = predictions
        override fun observeRecentObservations(limit: Int): Flow<List<Observation>> = flowOf(observations)

        // Unused by the proactive agent.
        override fun observeInsights(): Flow<List<Insight>> = flowOf(emptyList())
        override suspend fun getActive(): List<Insight> = emptyList()
        override suspend fun getForEntry(entryId: String): List<Insight> = emptyList()
        override suspend fun insertAll(insights: List<Insight>) = Unit
        override suspend fun latestGeneratedAt(): Long? = null
        override suspend fun setStatus(insightId: String, status: InsightStatus) = Unit
        override fun observePatterns(): Flow<List<Pattern>> = flowOf(emptyList())
        override suspend fun upsertPatterns(patterns: List<Pattern>) = Unit
        override fun observeHypotheses(): Flow<List<Hypothesis>> = flowOf(hypotheses)
        override suspend fun upsertHypotheses(hypotheses: List<Hypothesis>) = Unit
        override suspend fun recordHypothesisFeedback(hypothesisId: String, positive: Boolean) = Unit
        override suspend fun insertObservations(observations: List<Observation>) = Unit
        override fun observePredictions(): Flow<List<Prediction>> = flowOf(predictions)
        override suspend fun getPendingPredictions(): List<Prediction> = emptyList()
        override suspend fun upsertPredictions(predictions: List<Prediction>) = Unit
    }

    // endregion
}
