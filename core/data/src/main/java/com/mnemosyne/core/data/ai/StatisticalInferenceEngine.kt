package com.mnemosyne.core.data.ai

import com.mnemosyne.core.domain.ai.InferenceEngine
import com.mnemosyne.core.domain.ai.InferenceInput
import com.mnemosyne.core.domain.ai.InferenceResult
import com.mnemosyne.core.domain.model.CausalDirection
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.model.PredictionComparator
import com.mnemosyne.core.domain.model.PredictionStatus
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Deterministic world-model inference. Where [SimplePatternDetector] reports
 * same-day correlations, this engine works on daily series with temporal lag
 * ("X precedes Y by N days"), keeps per-metric personal baselines to flag
 * anomalies, notices entities that silently dropped out of the record, and —
 * crucially — closes the loop: every causal claim lives as a [Hypothesis]
 * whose confidence moves up or down (log-odds, never overwritten) as new
 * evidence and verified [Prediction]s arrive.
 */
class StatisticalInferenceEngine @Inject constructor() : InferenceEngine {

    override fun infer(input: InferenceInput): InferenceResult {
        val series = buildDailySeries(input.metrics)
        val today = input.nowMillis / MILLIS_PER_DAY
        val hypotheses = input.hypotheses.associateBy { it.id }.toMutableMap()
        val touched = mutableSetOf<String>()

        val verified = verifyPredictions(input, series, hypotheses, touched)
        runCausalScan(input.nowMillis, series, hypotheses, touched)
        val observations =
            baselineAnomalies(input.nowMillis, today, series) + disappearances(input, today)
        val newPredictions = makePredictions(
            now = input.nowMillis,
            today = today,
            series = series,
            hypotheses = hypotheses.values,
            stillPending = input.pendingPredictions.filter { pending ->
                verified.none { it.id == pending.id }
            },
        )

        return InferenceResult(
            observations = observations,
            hypotheses = touched.mapNotNull(hypotheses::get),
            verifiedPredictions = verified,
            newPredictions = newPredictions,
        )
    }

    // region Daily series

    /**
     * One value per (series, day). Mood/sleep/energy average their samples;
     * minute and count metrics add up. Per-app metrics collapse into their
     * category series ("app_category_minutes:redes sociales") so app habits
     * can act as causal drivers without one series per app.
     */
    private fun buildDailySeries(metrics: List<Metric>): Map<String, Map<Long, Double>> {
        val samples = mutableMapOf<String, MutableMap<Long, MutableList<Double>>>()
        metrics.forEach { metric ->
            val seriesKey = when (metric.key) {
                MetricKey.APP_CATEGORY_MINUTES ->
                    "${metric.key.value}:${metric.properties["category"] ?: return@forEach}"
                MetricKey.APP_USAGE_MINUTES, MetricKey.APP_OPENS -> return@forEach
                else -> metric.key.value
            }
            val day = metric.recordedAt / MILLIS_PER_DAY
            samples.getOrPut(seriesKey) { mutableMapOf() }
                .getOrPut(day) { mutableListOf() }
                .add(metric.value)
        }
        return samples.mapValues { (seriesKey, byDay) ->
            byDay.mapValues { (_, values) ->
                if (seriesKey in AVERAGED_SERIES) values.average() else values.sum()
            }
        }
    }

    // endregion

    // region Causal scan (lagged effect + hypothesis update)

    private data class ScanResult(
        val lagDays: Int,
        val cohenD: Double,
        val pairCount: Int,
        val meanHigh: Double,
        val meanLow: Double,
    )

    private fun runCausalScan(
        now: Long,
        series: Map<String, Map<Long, Double>>,
        hypotheses: MutableMap<String, Hypothesis>,
        touched: MutableSet<String>,
    ) {
        val drivers = series.keys.filter { it in DRIVER_SERIES || it.startsWith(CATEGORY_PREFIX) }
        drivers.forEach { driver ->
            OUTCOME_SERIES.forEach { outcome ->
                val id = "hyp-causal-$driver--$outcome"
                val existing = hypotheses[id]
                if (existing != null && existing.isCausal) {
                    // Fair retest of the stored claim: same lag, fresh data.
                    val retest = scanAtLag(series, driver, outcome, existing.lagDays ?: 0)
                    if (retest != null) {
                        hypotheses[id] = reEvaluate(existing, retest, now)
                        touched += id
                    }
                } else if (existing == null) {
                    val best = (0..MAX_LAG_DAYS)
                        .mapNotNull { lag -> scanAtLag(series, driver, outcome, lag) }
                        .maxByOrNull { abs(it.cohenD) }
                        ?.takeIf { abs(it.cohenD) >= MIN_EFFECT_SIZE }
                        ?: return@forEach
                    hypotheses[id] = newHypothesis(id, driver, outcome, best, now)
                    touched += id
                }
            }
        }
    }

    /** Median-split effect of the driver on the outcome [lagDays] later. */
    private fun scanAtLag(
        series: Map<String, Map<Long, Double>>,
        driver: String,
        outcome: String,
        lagDays: Int,
    ): ScanResult? {
        val driverByDay = series[driver] ?: return null
        val outcomeByDay = series[outcome] ?: return null
        val pairs = driverByDay.mapNotNull { (day, value) ->
            outcomeByDay[day + lagDays]?.let { value to it }
        }
        if (pairs.size < MIN_PAIRS) return null

        val sortedDrivers = pairs.map { it.first }.sorted()
        val median = sortedDrivers[pairs.size / 2]
        val (high, low) = pairs.partition { it.first > median }
        if (high.size < MIN_GROUP || low.size < MIN_GROUP) return null

        val meanHigh = high.map { it.second }.average()
        val meanLow = low.map { it.second }.average()
        val effect = meanHigh - meanLow
        val sd = pooledStdDev(high.map { it.second }, low.map { it.second })
        val cohenD = when {
            sd >= MIN_STD_DEV -> effect / sd
            // Zero variance with distinct means = perfect separation, the
            // strongest possible evidence; cap instead of dividing by ~0.
            abs(effect) > 0 -> if (effect > 0) DEGENERATE_EFFECT_CAP else -DEGENERATE_EFFECT_CAP
            else -> return null
        }

        return ScanResult(
            lagDays = lagDays,
            cohenD = cohenD,
            pairCount = pairs.size,
            meanHigh = meanHigh,
            meanLow = meanLow,
        )
    }

    private fun pooledStdDev(a: List<Double>, b: List<Double>): Double {
        fun variance(xs: List<Double>): Double {
            val mean = xs.average()
            return xs.sumOf { (it - mean) * (it - mean) } / (xs.size - 1).coerceAtLeast(1)
        }
        return sqrt(
            ((a.size - 1) * variance(a) + (b.size - 1) * variance(b)) /
                (a.size + b.size - 2).coerceAtLeast(1).toDouble(),
        )
    }

    private fun newHypothesis(id: String, driver: String, outcome: String, scan: ScanResult, now: Long): Hypothesis {
        val direction =
            if (scan.cohenD > 0) CausalDirection.OUTCOME_INCREASES else CausalDirection.OUTCOME_DECREASES
        return Hypothesis(
            id = id,
            statement = causalStatement(driver, outcome, scan.lagDays, direction),
            rationale = rationale(scan, outcome),
            // Born tentative: confidence has to be earned through retests
            // and verified predictions, not asserted by the first scan.
            confidence = (0.5f + 0.1f * abs(scan.cohenD).coerceAtMost(2.0).toFloat() / 2f)
                .coerceAtMost(MAX_INITIAL_CONFIDENCE),
            status = HypothesisStatus.OPEN,
            createdAt = now,
            updatedAt = now,
            driverMetricKey = driver,
            outcomeMetricKey = outcome,
            lagDays = scan.lagDays,
            direction = direction,
            supportCount = 1,
            contradictionCount = 0,
            lastEvaluatedAt = now,
        )
    }

    private fun reEvaluate(hypothesis: Hypothesis, scan: ScanResult, now: Long): Hypothesis {
        val expectedSign = if (hypothesis.direction == CausalDirection.OUTCOME_INCREASES) 1 else -1
        // Signed evidence in [-1, 1]: aligned effect supports, inverted effect contradicts.
        val evidence = (scan.cohenD * expectedSign / EVIDENCE_SATURATION_D).coerceIn(-1.0, 1.0)
        val confidence = HypothesisCalibration.shiftLogOdds(hypothesis.confidence, ALPHA_SCAN * evidence)
        val support = hypothesis.supportCount + if (evidence > EVIDENCE_DEADBAND) 1 else 0
        val contradiction = hypothesis.contradictionCount + if (evidence < -EVIDENCE_DEADBAND) 1 else 0
        return hypothesis.copy(
            rationale = rationale(scan, hypothesis.outcomeMetricKey.orEmpty()),
            confidence = confidence,
            status = HypothesisCalibration.statusFor(confidence, support, contradiction),
            updatedAt = now,
            supportCount = support,
            contradictionCount = contradiction,
            lastEvaluatedAt = now,
        )
    }

    private fun rationale(scan: ScanResult, outcome: String): String =
        "Con ${scan.pairCount} pares de días: ${label(outcome)} promedia " +
            "${format(scan.meanHigh)} tras días altos frente a ${format(scan.meanLow)} " +
            "tras días bajos (d=${format(scan.cohenD)})."

    // endregion

    // region Baseline anomalies

    /**
     * Compares the last 7 days of each series against the personal baseline
     * (median + MAD of the previous four weeks). What deviates from *your*
     * normal matters; absolute thresholds do not.
     */
    private fun baselineAnomalies(
        now: Long,
        today: Long,
        series: Map<String, Map<Long, Double>>,
    ): List<Observation> = series.mapNotNull { (seriesKey, byDay) ->
        val baseline = byDay.filterKeys { it in (today - BASELINE_DAYS) until (today - RECENT_DAYS) }.values
        val recent = byDay.filterKeys { it in (today - RECENT_DAYS) until today }.values
        if (baseline.size < MIN_BASELINE_DAYS || recent.size < MIN_RECENT_DAYS) return@mapNotNull null

        val median = median(baseline.toList())
        val mad = median(baseline.map { abs(it - median) })
        val sigma = (mad * MAD_TO_SIGMA).coerceAtLeast(abs(median) * MIN_RELATIVE_SIGMA + 1e-9)
        val recentMean = recent.average()
        val deviation = recentMean - median
        if (abs(deviation) < ANOMALY_SIGMAS * sigma) return@mapNotNull null

        val way = if (deviation > 0) "encima" else "debajo"
        Observation(
            id = "obs-anomaly-$seriesKey-w${today / 7}",
            statement = "Esta semana ${label(seriesKey)} promedia ${format(recentMean)}, " +
                "muy por $way de tu normal (${format(median)} en las cuatro semanas previas).",
            createdAt = now,
        )
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    // endregion

    // region Disappearances — what stopped happening

    /**
     * An extractor only sees what you write; this notices what you stopped
     * writing. People, activities and habits with an established mention
     * cadence that have gone silent for 3× their usual interval surface as
     * observations.
     */
    private fun disappearances(input: InferenceInput, today: Long): List<Observation> {
        val names = input.entities
            .filter { it.type in WATCHED_ENTITY_TYPES }
            .associateBy({ it.id }, { it })
        return input.mentionTimestamps.mapNotNull { (entityId, timestamps) ->
            val entity = names[entityId] ?: return@mapNotNull null
            val days = timestamps.map { it / MILLIS_PER_DAY }.distinct().sorted()
            if (days.size < MIN_MENTION_DAYS) return@mapNotNull null
            if (days.last() - days.first() < MIN_CADENCE_SPAN_DAYS) return@mapNotNull null

            val gaps = days.zipWithNext { a, b -> (b - a).toDouble() }
            val typicalGap = median(gaps).coerceAtLeast(1.0)
            val silentDays = today - days.last()
            if (silentDays < maxOf(typicalGap * SILENCE_FACTOR, MIN_SILENT_DAYS.toDouble())) {
                return@mapNotNull null
            }
            if (silentDays > MAX_SILENT_DAYS) return@mapNotNull null

            val subject = if (entity.type == EntityType.PERSON) "a ${entity.name}" else entity.name
            Observation(
                id = "obs-silence-$entityId-w${today / 7}",
                statement = "Llevas $silentDays días sin mencionar $subject; " +
                    "antes aparecía cada ~${typicalGap.toInt()} días en tu registro.",
                createdAt = input.nowMillis,
                entityIds = listOf(entityId),
            )
        }
    }

    // endregion

    // region Predictions — forecast, then verify

    private fun makePredictions(
        now: Long,
        today: Long,
        series: Map<String, Map<Long, Double>>,
        hypotheses: Collection<Hypothesis>,
        stillPending: List<Prediction>,
    ): List<Prediction> = hypotheses
        .asSequence()
        .filter { it.isCausal && it.status != HypothesisStatus.REFUTED }
        .filter { it.confidence >= MIN_PREDICTION_CONFIDENCE }
        .filter { hypothesis -> stillPending.none { it.hypothesisId == hypothesis.id } }
        .mapNotNull { hypothesis ->
            val driver = hypothesis.driverMetricKey ?: return@mapNotNull null
            val outcome = hypothesis.outcomeMetricKey ?: return@mapNotNull null
            val driverMedian = series[driver]?.values?.toList()?.let(::median) ?: return@mapNotNull null
            val outcomeMedian = series[outcome]?.values?.toList()?.let(::median) ?: return@mapNotNull null
            val comparator = if (hypothesis.direction == CausalDirection.OUTCOME_INCREASES) {
                PredictionComparator.ABOVE
            } else {
                PredictionComparator.BELOW
            }
            Prediction(
                // One open forecast per hypothesis and week: nightly re-runs replace,
                // they don't pile up.
                id = "pred-${hypothesis.id}-w${today / 7}",
                hypothesisId = hypothesis.id,
                statement = "Próximos ${PREDICTION_WINDOW_DAYS} días: " +
                    "${lagPhrase(hypothesis.lagDays ?: 0)} un día con ${label(driver)} alto " +
                    "(más de ${format(driverMedian)}), ${label(outcome)} estará " +
                    "${if (comparator == PredictionComparator.BELOW) "por debajo" else "por encima"} " +
                    "de ${format(outcomeMedian)}.",
                metricKey = outcome,
                comparator = comparator,
                threshold = outcomeMedian,
                conditionMetricKey = driver,
                conditionComparator = PredictionComparator.ABOVE,
                conditionThreshold = driverMedian,
                lagDays = hypothesis.lagDays ?: 0,
                windowStartAt = now,
                windowEndAt = now + PREDICTION_WINDOW_DAYS * MILLIS_PER_DAY,
                confidence = hypothesis.confidence,
                createdAt = now,
            )
        }
        .toList()

    private fun verifyPredictions(
        input: InferenceInput,
        series: Map<String, Map<Long, Double>>,
        hypotheses: MutableMap<String, Hypothesis>,
        touched: MutableSet<String>,
    ): List<Prediction> = input.pendingPredictions.mapNotNull { prediction ->
        // Wait until every lagged outcome day is in the past before judging.
        val matureAt = prediction.windowEndAt + prediction.lagDays * MILLIS_PER_DAY
        if (matureAt > input.nowMillis) return@mapNotNull null

        val verified = resolve(prediction, series, input.nowMillis)
        if (verified.status == PredictionStatus.HIT || verified.status == PredictionStatus.MISS) {
            val parent = verified.hypothesisId?.let(hypotheses::get)
            if (parent != null) {
                // Calibration: a verified forecast is the strongest evidence we have.
                val delta = if (verified.status == PredictionStatus.HIT) ALPHA_PREDICTION else -ALPHA_PREDICTION
                val confidence = HypothesisCalibration.shiftLogOdds(parent.confidence, delta)
                val support = parent.supportCount + if (verified.status == PredictionStatus.HIT) 1 else 0
                val contradiction =
                    parent.contradictionCount + if (verified.status == PredictionStatus.MISS) 1 else 0
                hypotheses[parent.id] = parent.copy(
                    confidence = confidence,
                    status = HypothesisCalibration.statusFor(confidence, support, contradiction),
                    supportCount = support,
                    contradictionCount = contradiction,
                    updatedAt = input.nowMillis,
                )
                touched += parent.id
            }
        }
        verified
    }

    private fun resolve(prediction: Prediction, series: Map<String, Map<Long, Double>>, now: Long): Prediction {
        val outcomeSeries = prediction.metricKey?.let(series::get)
        val conditionSeries = prediction.conditionMetricKey?.let(series::get)
        val threshold = prediction.threshold
        val conditionThreshold = prediction.conditionThreshold
        if (outcomeSeries == null || conditionSeries == null || threshold == null || conditionThreshold == null) {
            return prediction.copy(
                status = PredictionStatus.UNVERIFIABLE,
                verifiedAt = now,
                outcomeNote = "Sin datos suficientes para verificarla automáticamente.",
            )
        }

        val firstDay = prediction.windowStartAt / MILLIS_PER_DAY
        val lastDay = prediction.windowEndAt / MILLIS_PER_DAY
        var checked = 0
        var hits = 0
        for (day in firstDay..lastDay) {
            val driverValue = conditionSeries[day] ?: continue
            if (!matches(driverValue, prediction.conditionComparator, conditionThreshold)) continue
            val outcomeValue = outcomeSeries[day + prediction.lagDays] ?: continue
            checked++
            if (matches(outcomeValue, prediction.comparator, threshold)) hits++
        }

        return when {
            checked == 0 -> prediction.copy(
                status = PredictionStatus.UNVERIFIABLE,
                verifiedAt = now,
                outcomeNote = "La condición no llegó a darse durante la ventana.",
            )
            hits * 2 >= checked -> prediction.copy(
                status = PredictionStatus.HIT,
                verifiedAt = now,
                outcomeNote = "Acertó en $hits de $checked días con la condición.",
            )
            else -> prediction.copy(
                status = PredictionStatus.MISS,
                verifiedAt = now,
                outcomeNote = "Solo acertó en $hits de $checked días con la condición.",
            )
        }
    }

    private fun matches(value: Double, comparator: PredictionComparator?, threshold: Double): Boolean =
        when (comparator) {
            PredictionComparator.ABOVE -> value > threshold
            PredictionComparator.BELOW -> value < threshold
            null -> false
        }

    // endregion

    // region Wording

    private fun causalStatement(driver: String, outcome: String, lagDays: Int, direction: CausalDirection): String {
        val change = if (direction == CausalDirection.OUTCOME_INCREASES) "más" else "menos"
        return "Los días con más ${label(driver)} ${lagPhrase(lagDays)} tienes $change ${label(outcome)}."
    }

    private fun lagPhrase(lagDays: Int): String = when (lagDays) {
        0 -> "ese mismo día"
        1 -> "al día siguiente"
        else -> "$lagDays días después"
    }

    private fun label(seriesKey: String): String =
        SERIES_LABELS[seriesKey]
            ?: seriesKey.removePrefix(CATEGORY_PREFIX)
                .takeIf { seriesKey.startsWith(CATEGORY_PREFIX) }
                ?.let { "el uso de apps de $it" }
            ?: seriesKey

    private fun format(value: Double): String = "%.1f".format(Locale.ROOT, value)

    // endregion

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
        const val CATEGORY_PREFIX = "app_category_minutes:"

        val AVERAGED_SERIES = setOf("sleep_hours", "mood_valence", "energy_level")
        val OUTCOME_SERIES = listOf("sleep_hours", "mood_valence", "energy_level")
        val DRIVER_SERIES = setOf(
            "screen_time_minutes",
            "night_screen_time_minutes",
            "phone_unlocks",
            "workout_minutes",
            "social_minutes",
            "leisure_minutes",
        )
        val WATCHED_ENTITY_TYPES = setOf(EntityType.PERSON, EntityType.ACTIVITY, EntityType.HABIT)

        val SERIES_LABELS = mapOf(
            "sleep_hours" to "horas de sueño",
            "mood_valence" to "ánimo",
            "energy_level" to "energía",
            "screen_time_minutes" to "tiempo de pantalla",
            "night_screen_time_minutes" to "pantalla nocturna (23:00–06:00)",
            "phone_unlocks" to "desbloqueos del celular",
            "workout_minutes" to "ejercicio",
            "social_minutes" to "tiempo social",
            "leisure_minutes" to "tiempo de ocio",
        )

        // Causal scan
        const val MAX_LAG_DAYS = 2
        const val MIN_PAIRS = 8
        const val MIN_GROUP = 3
        const val MIN_EFFECT_SIZE = 0.5
        const val MIN_STD_DEV = 1e-9
        const val DEGENERATE_EFFECT_CAP = 3.0

        // Confidence dynamics (log-odds update and verdict thresholds live in
        // HypothesisCalibration, shared with user feedback).
        const val ALPHA_SCAN = 0.6
        const val ALPHA_PREDICTION = 0.45
        const val EVIDENCE_SATURATION_D = 1.0
        const val EVIDENCE_DEADBAND = 0.2
        const val MAX_INITIAL_CONFIDENCE = 0.75f

        // Baseline anomalies
        const val BASELINE_DAYS = 35L
        const val RECENT_DAYS = 7L
        const val MIN_BASELINE_DAYS = 10
        const val MIN_RECENT_DAYS = 4
        const val MAD_TO_SIGMA = 1.4826
        const val MIN_RELATIVE_SIGMA = 0.10
        const val ANOMALY_SIGMAS = 2.0

        // Disappearances
        const val MIN_MENTION_DAYS = 5
        const val MIN_CADENCE_SPAN_DAYS = 21L
        const val SILENCE_FACTOR = 3.0
        const val MIN_SILENT_DAYS = 7
        const val MAX_SILENT_DAYS = 90L

        // Predictions
        const val MIN_PREDICTION_CONFIDENCE = 0.6f
        const val PREDICTION_WINDOW_DAYS = 7L
    }
}
