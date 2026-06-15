package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.MemoryClusterer
import com.mnemosyne.core.domain.ai.PatternDetector
import com.mnemosyne.core.domain.ai.TextEmbedder
import com.mnemosyne.core.domain.model.CheckIn
import com.mnemosyne.core.domain.model.DailySummary
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.repository.CheckInRepository
import com.mnemosyne.core.domain.repository.ClusterRepository
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import com.mnemosyne.core.domain.repository.InsightRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.MetricsRepository
import com.mnemosyne.core.domain.repository.SummaryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Nightly maintenance over the timeline, all derived and all reconstructible:
 * backfills missing entry embeddings, resolves entity aliases, regenerates
 * recent daily summaries, re-clusters memories and refreshes detected
 * patterns. Idempotent — every artifact has a deterministic id or REPLACE
 * semantics, so re-running any night converges to the same state.
 */
class RunNightlyDigestUseCase @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val metricsRepository: MetricsRepository,
    private val checkInRepository: CheckInRepository,
    private val summaryRepository: SummaryRepository,
    private val clusterRepository: ClusterRepository,
    private val insightRepository: InsightRepository,
    private val memoryClusterer: MemoryClusterer,
    private val patternDetector: PatternDetector,
    private val textEmbedder: TextEmbedder,
    private val embeddingRepository: EmbeddingRepository,
    private val resolveEntityAliases: ResolveEntityAliasesUseCase,
    private val consolidateGraph: ConsolidateGraphUseCase,
    private val refreshInsights: RefreshInsightsUseCase,
    private val runInference: RunInferenceUseCase,
    private val generateSelfModel: GenerateSelfModelUseCase,
    private val timeProvider: TimeProvider,
) {

    suspend operator fun invoke() {
        val now = timeProvider.nowMillis()
        val entries = lifeEntryRepository.getAllActive()

        backfillEmbeddings(entries)
        resolveEntityAliases()
        // LLM librarian pass: merge duplicate entities and hang orphans from
        // categories, so the day's extraction noise never accumulates.
        consolidateGraph()
        generateDailySummaries(entries, now)

        clusterRepository.replaceAll(memoryClusterer.cluster(entries))

        val metricsWindow = metricsRepository.getAll(now - PATTERN_WINDOW_MILLIS)
        insightRepository.upsertPatterns(patternDetector.detect(entries, metricsWindow))

        // World-model cycle: verify expired predictions, retest hypotheses,
        // record anomalies/silences and queue fresh forecasts.
        runInference()

        // Guaranteed daily batch of fresh insights over the consolidated
        // graph; on-entry refreshes are debounced and may have skipped today.
        refreshInsights(force = true)

        // Living self-model over the now-consolidated graph: narrative, values,
        // beliefs and life themes, refreshed in place every night.
        generateSelfModel()
    }

    /** Entries captured before embeddings existed (or whose enrichment failed) get indexed here. */
    private suspend fun backfillEmbeddings(entries: List<LifeEntry>) {
        val indexed = embeddingRepository.ownerIdsWithEmbedding(EmbeddingOwnerType.ENTRY, textEmbedder.modelId)
        entries
            .filter { it.id !in indexed }
            .forEach { entry ->
                val text = entry.rawText ?: entry.summary ?: return@forEach
                val vector = textEmbedder.embed(text)
                if (vector.any { it != 0f }) {
                    embeddingRepository.upsert(entry.id, EmbeddingOwnerType.ENTRY, textEmbedder.modelId, vector)
                }
            }
    }

    private suspend fun generateDailySummaries(entries: List<LifeEntry>, now: Long) {
        val since = now - SUMMARY_WINDOW_MILLIS
        val windowMetrics = metricsRepository.getAll(since)
        val moodByDay = windowMetrics
            .filter { it.key == MetricKey.MOOD_VALENCE }
            .groupBy { epochDay(it.recordedAt) }
        val screenTimeByDay = windowMetrics
            .filter { it.key == MetricKey.SCREEN_TIME_MINUTES }
            .groupBy { epochDay(it.recordedAt) }
        val checkInsByDay = checkInRepository.observeRecent(since).first()
            .groupBy { epochDay(it.createdAt) }

        entries
            .filter { it.capturedAt >= since }
            .groupBy { epochDay(it.capturedAt) }
            .forEach { (epochDay, dayEntries) ->
                summaryRepository.upsert(
                    buildSummary(
                        epochDay = epochDay,
                        entries = dayEntries.sortedBy { it.capturedAt },
                        moodMetrics = moodByDay[epochDay].orEmpty(),
                        checkIns = checkInsByDay[epochDay].orEmpty(),
                        screenTimeMinutes = screenTimeByDay[epochDay].orEmpty()
                            .sumOf { it.value }.takeIf { it > 0 },
                        now = now,
                    ),
                )
            }
    }

    private fun buildSummary(
        epochDay: Long,
        entries: List<LifeEntry>,
        moodMetrics: List<Metric>,
        checkIns: List<CheckIn>,
        screenTimeMinutes: Double?,
        now: Long,
    ): DailySummary {
        val moodAvg = moodMetrics.map { it.value }.ifEmpty { null }?.average()
        val dominantMood = checkIns
            .groupingBy { it.mood.lowercase() }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: moodAvg?.let(::moodLabel)

        val highlights = entries
            .mapNotNull { it.summary ?: it.rawText }
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
            .map { if (it.length <= HIGHLIGHT_MAX) it else it.take(HIGHLIGHT_MAX).substringBeforeLast(' ') + "…" }
            .take(MAX_HIGHLIGHTS)

        val parts = mutableListOf("${entries.size} experiencia${if (entries.size == 1) "" else "s"} registrada${if (entries.size == 1) "" else "s"}.")
        dominantMood?.let { parts += "Ánimo predominante: $it." }
        moodAvg?.let { parts += "Valencia emocional media: ${formatValence(it)}." }
        screenTimeMinutes?.let { minutes ->
            parts += "Tiempo de pantalla: ${(minutes / 60).toInt()} h ${(minutes % 60).toInt()} min."
        }

        return DailySummary(
            // One summary per day, regenerated in place every night.
            id = "daily-$epochDay",
            epochDay = epochDay,
            summaryText = parts.joinToString(" "),
            entryCount = entries.size,
            dominantMood = dominantMood,
            moodValenceAvg = moodAvg,
            highlights = highlights,
            createdAt = now,
            updatedAt = now,
        )
    }

    private fun moodLabel(valence: Double): String = when {
        valence >= 0.4 -> "muy positivo"
        valence >= 0.1 -> "positivo"
        valence > -0.1 -> "neutro"
        valence > -0.4 -> "negativo"
        else -> "muy negativo"
    }

    private fun formatValence(value: Double): String {
        val rounded = kotlin.math.round(value * 100) / 100
        return rounded.toString()
    }

    private fun epochDay(epochMillis: Long): Long = epochMillis / MILLIS_PER_DAY

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
        const val SUMMARY_WINDOW_MILLIS = 30L * MILLIS_PER_DAY
        const val PATTERN_WINDOW_MILLIS = 90L * MILLIS_PER_DAY
        const val MAX_HIGHLIGHTS = 3
        const val HIGHLIGHT_MAX = 120
    }
}
