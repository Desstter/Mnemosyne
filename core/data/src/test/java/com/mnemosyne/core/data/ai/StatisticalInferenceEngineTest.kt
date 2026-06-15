package com.mnemosyne.core.data.ai

import com.mnemosyne.core.domain.ai.InferenceInput
import com.mnemosyne.core.domain.model.CausalDirection
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.model.PredictionComparator
import com.mnemosyne.core.domain.model.PredictionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatisticalInferenceEngineTest {

    private val engine = StatisticalInferenceEngine()

    private fun metric(key: MetricKey, day: Long, value: Double) = Metric(
        id = "m-${key.value}-$day",
        key = key,
        value = value,
        unit = "",
        recordedAt = day * DAY + 12 * HOUR,
    )

    private fun input(
        nowDay: Long,
        metrics: List<Metric> = emptyList(),
        entities: List<KnowledgeEntity> = emptyList(),
        mentionTimestamps: Map<String, List<Long>> = emptyMap(),
        hypotheses: List<Hypothesis> = emptyList(),
        pendingPredictions: List<Prediction> = emptyList(),
    ) = InferenceInput(
        nowMillis = nowDay * DAY + 12 * HOUR,
        metrics = metrics,
        entities = entities,
        mentionTimestamps = mentionTimestamps,
        hypotheses = hypotheses,
        pendingPredictions = pendingPredictions,
    )

    @Test
    fun `lagged effect creates causal hypothesis at the right lag`() {
        // Irregular high-usage nights; sleep collapses exactly one day later.
        val highDays = setOf(0L, 2, 3, 6, 7, 10, 13, 14, 17, 20, 21, 24, 27, 28)
        val metrics = buildList {
            (0L..29).forEach { day ->
                add(metric(MetricKey.NIGHT_SCREEN_TIME_MINUTES, day, if (day in highDays) 120.0 else 10.0))
            }
            (1L..29).forEach { day ->
                add(metric(MetricKey.SLEEP_HOURS, day, if (day - 1 in highDays) 4.5 else 8.0))
            }
        }

        val result = engine.infer(input(nowDay = 30, metrics = metrics))

        val hypothesis = result.hypotheses
            .single { it.id == "hyp-causal-night_screen_time_minutes--sleep_hours" }
        assertEquals(1, hypothesis.lagDays)
        assertEquals(CausalDirection.OUTCOME_DECREASES, hypothesis.direction)
        assertEquals(HypothesisStatus.OPEN, hypothesis.status)
        assertTrue(hypothesis.confidence in 0.5f..0.75f)
    }

    @Test
    fun `verified hit resolves prediction and raises parent confidence`() {
        val hypothesis = Hypothesis(
            id = "hyp-1",
            statement = "más pantalla nocturna, menos sueño al día siguiente",
            rationale = "",
            confidence = 0.7f,
            createdAt = 0L,
            updatedAt = 0L,
            driverMetricKey = "night_screen_time_minutes",
            outcomeMetricKey = "sleep_hours",
            lagDays = 1,
            direction = CausalDirection.OUTCOME_DECREASES,
            supportCount = 1,
        )
        val prediction = Prediction(
            id = "pred-1",
            hypothesisId = "hyp-1",
            statement = "dormirás mal tras noches de pantalla",
            metricKey = "sleep_hours",
            comparator = PredictionComparator.BELOW,
            threshold = 7.0,
            conditionMetricKey = "night_screen_time_minutes",
            conditionComparator = PredictionComparator.ABOVE,
            conditionThreshold = 60.0,
            lagDays = 1,
            windowStartAt = 10 * DAY,
            windowEndAt = 17 * DAY,
            confidence = 0.7f,
            createdAt = 10 * DAY,
        )
        val metrics = listOf(
            metric(MetricKey.NIGHT_SCREEN_TIME_MINUTES, 11, 120.0),
            metric(MetricKey.NIGHT_SCREEN_TIME_MINUTES, 13, 120.0),
            metric(MetricKey.NIGHT_SCREEN_TIME_MINUTES, 15, 10.0),
            metric(MetricKey.SLEEP_HOURS, 12, 5.0),
            metric(MetricKey.SLEEP_HOURS, 14, 5.5),
        )

        val result = engine.infer(
            input(
                nowDay = 20,
                metrics = metrics,
                hypotheses = listOf(hypothesis),
                pendingPredictions = listOf(prediction),
            ),
        )

        val verified = result.verifiedPredictions.single()
        assertEquals(PredictionStatus.HIT, verified.status)
        val updated = result.hypotheses.single { it.id == "hyp-1" }
        assertTrue(updated.confidence > 0.7f)
        assertEquals(2, updated.supportCount)
    }

    @Test
    fun `prediction is unverifiable when the condition never triggers`() {
        val prediction = Prediction(
            id = "pred-1",
            hypothesisId = null,
            statement = "x",
            metricKey = "sleep_hours",
            comparator = PredictionComparator.BELOW,
            threshold = 7.0,
            conditionMetricKey = "night_screen_time_minutes",
            conditionComparator = PredictionComparator.ABOVE,
            conditionThreshold = 60.0,
            lagDays = 1,
            windowStartAt = 10 * DAY,
            windowEndAt = 17 * DAY,
            confidence = 0.7f,
            createdAt = 10 * DAY,
        )
        val metrics = (10L..17).map { metric(MetricKey.NIGHT_SCREEN_TIME_MINUTES, it, 10.0) } +
            (10L..18).map { metric(MetricKey.SLEEP_HOURS, it, 8.0) }

        val result = engine.infer(input(nowDay = 20, metrics = metrics, pendingPredictions = listOf(prediction)))

        assertEquals(PredictionStatus.UNVERIFIABLE, result.verifiedPredictions.single().status)
    }

    @Test
    fun `silence after an established cadence becomes an observation`() {
        val entity = KnowledgeEntity(
            id = "e1",
            type = EntityType.ACTIVITY,
            name = "voleibol",
            canonicalKey = "activity:voleibol",
            firstSeenAt = 0L,
            lastSeenAt = 30 * DAY,
            mentionCount = 11,
        )
        val mentions = (0L..30 step 3).map { it * DAY + HOUR }

        val result = engine.infer(
            input(nowDay = 45, entities = listOf(entity), mentionTimestamps = mapOf("e1" to mentions)),
        )

        val observation = result.observations.single { it.id.startsWith("obs-silence-e1") }
        assertTrue(observation.statement.contains("voleibol"))
        assertTrue(observation.statement.contains("15 días"))
    }

    @Test
    fun `weekly deviation from personal baseline becomes an observation`() {
        val metrics = (5L..32).map { metric(MetricKey.SLEEP_HOURS, it, 8.0) } +
            (33L..39).map { metric(MetricKey.SLEEP_HOURS, it, 5.0) }

        val result = engine.infer(input(nowDay = 40, metrics = metrics))

        assertTrue(result.observations.any { it.id.startsWith("obs-anomaly-sleep_hours") })
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val HOUR = 60L * 60 * 1000
    }
}
