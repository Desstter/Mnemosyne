package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.IdGenerator
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.Comprehension
import com.mnemosyne.core.domain.ai.ComprehensionEngine
import com.mnemosyne.core.domain.ai.DetectedEmotion
import com.mnemosyne.core.domain.ai.EnrichmentPipeline
import com.mnemosyne.core.domain.ai.EntityContext
import com.mnemosyne.core.domain.ai.ExtractedEntity
import com.mnemosyne.core.domain.ai.SpeechToTextEngine
import com.mnemosyne.core.domain.ai.TextEmbedder
import com.mnemosyne.core.domain.model.AliasSource
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.Event
import com.mnemosyne.core.domain.model.EventType
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.ProcessingState
import com.mnemosyne.core.domain.model.RelationType
import com.mnemosyne.core.domain.model.Transcript
import com.mnemosyne.core.domain.model.canonicalEntityKey
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.EventRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.MetricsRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import com.mnemosyne.core.domain.usecase.RefreshInsightsUseCase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enrichment v2: transcribe (when an engine is available), comprehend the
 * whole entry with the frontier LLM in one holistic pass, and persist the
 * derived knowledge. There is deliberately NO heuristic fallback: when the
 * model is unavailable the entry keeps its raw text and either waits
 * (provider error → worker retry) or stays summary-only (cloud AI off).
 * Nothing below model quality ever writes to the knowledge graph.
 */
@Singleton
class DefaultEnrichmentPipeline @Inject constructor(
    private val lifeEntryRepository: LifeEntryRepository,
    private val entityRepository: EntityRepository,
    private val relationshipRepository: RelationshipRepository,
    private val eventRepository: EventRepository,
    private val metricsRepository: MetricsRepository,
    private val speechToText: SpeechToTextEngine,
    private val comprehensionEngine: ComprehensionEngine,
    private val refreshInsights: RefreshInsightsUseCase,
    private val textEmbedder: TextEmbedder,
    private val embeddingRepository: EmbeddingRepository,
    private val timeProvider: TimeProvider,
    private val idGenerator: IdGenerator,
) : EnrichmentPipeline {

    override suspend fun enrich(entryId: String, thorough: Boolean) {
        val details = lifeEntryRepository.getDetails(entryId) ?: return
        val entry = details.entry
        lifeEntryRepository.setProcessingState(entryId, ProcessingState.PROCESSING)

        try {
            val now = timeProvider.nowMillis()
            var text = entry.rawText

            val audio = details.audioAsset
            if (audio != null && details.transcript == null) {
                speechToText.transcribe(audio.uri)?.let { result ->
                    lifeEntryRepository.attachTranscript(
                        Transcript(
                            id = idGenerator.newId(),
                            entryId = entryId,
                            text = result.text,
                            language = result.language,
                            confidence = result.confidence,
                            engine = result.engine,
                            createdAt = now,
                        ),
                    )
                    text = listOfNotNull(text, result.text).joinToString("\n").ifBlank { null }
                }
            }

            if (text.isNullOrBlank()) {
                lifeEntryRepository.setSummary(entryId, summaryFor(entry.kind, null), ProcessingState.ENRICHED)
                return
            }

            // The graph vocabulary most relevant to THIS entry travels with the
            // comprehension so the LLM accumulates mentions on existing nodes
            // (and resolves pronouns/aliases against known people) instead of
            // minting duplicates. Selected by semantic similarity + salience,
            // not just raw mention count, so the right nodes are present even
            // when they are not the globally most-mentioned ones.
            val knownGraph = selectGraphContext(text)

            // One holistic pass: the model reasons over the full narrative
            // first and returns summary + entities + emotions + events +
            // relationships from that single understanding. A provider error
            // propagates: the worker retries later, the graph stays clean.
            val comprehension = comprehensionEngine.comprehend(text, knownGraph, thorough)
            if (comprehension == null) {
                // Cloud AI disabled or unconfigured: capture survives with raw
                // text, embedding and a plain summary; no knowledge is derived.
                lifeEntryRepository.setSummary(entryId, summaryFor(entry.kind, text), ProcessingState.ENRICHED)
                indexEmbedding(entryId, text)
                return
            }

            // Re-enrichment (worker retry, late transcription, graph rebuild)
            // must replace the previous derivation, not pile on top of it.
            // Cleared only after a successful comprehension so a model failure
            // never destroys knowledge already earned.
            lifeEntryRepository.clearDerived(entryId)

            val extracted = mergeEntities(comprehension)
            // Incidental one-off nouns (a place named by mistake, a stranger from
            // a single encounter) never reach the graph: only what is central to
            // the author's life earns a node. Pruned keys are remembered so their
            // dangling edges die with them instead of resurrecting the node.
            val (kept, prunedKeys) = pruneIncidental(extracted)
            val entityIdsByKey = persistEntities(kept, entryId, entry.capturedAt)
            persistRelationships(comprehension, entityIdsByKey, prunedKeys, entryId, entry.capturedAt)
            // Every felt emotion is attributed to the author, so no emotion ever
            // floats unattached and the self stays the hub of the affective graph.
            connectEmotionsToSelf(comprehension, entityIdsByKey, entryId, entry.capturedAt)
            val events = persistEvents(comprehension, entryId, entry.capturedAt, now)
            deriveMetrics(events, comprehension.emotions, entryId, entry.capturedAt)

            val summary = comprehension.summary?.takeIf { it.isNotBlank() }
                ?: summaryFor(entry.kind, text)
            lifeEntryRepository.setSummary(entryId, summary, ProcessingState.ENRICHED)
            indexEmbedding(entryId, text)
            refreshInsights()
        } catch (cancellation: kotlin.coroutines.cancellation.CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            lifeEntryRepository.setProcessingState(entryId, ProcessingState.FAILED)
            throw error
        }
    }

    /**
     * Selects the entities most relevant to [text] as linking context, with
     * their aliases. Candidates are ranked by semantic similarity of their
     * name to the entry (cosine over the local embedder), unioned with the
     * most-mentioned nodes and the author "Yo" — so both the topically
     * relevant and the structurally central nodes are present. Aliases let the
     * model reuse a node even when the entry uses a variant wording.
     */
    private suspend fun selectGraphContext(text: String): List<EntityContext> {
        val all = entityRepository.getAll().filterNot { it.isArchived }
        if (all.isEmpty()) return emptyList()
        val byMention = all.sortedByDescending { it.mentionCount }
        // Bound the embedding work on very large graphs: consider the most
        // mentioned slice, always cheap with the local hashed embedder.
        val pool = byMention.take(MAX_CONSIDERED)
        val queryVector = textEmbedder.embed(text)
        val bySimilarity = pool
            .map { entity -> entity to cosineSimilarity(queryVector, textEmbedder.embed(entity.name)) }
            .sortedByDescending { it.second }
            .take(SEMANTIC_CANDIDATES)
            .map { it.first }
        val selfNode = all.filter { it.type == EntityType.PERSON && it.name.equals(SELF_NAME, ignoreCase = true) }
        val selected = (selfNode + bySimilarity + byMention.take(TOP_MENTION_CANDIDATES))
            .distinctBy { it.id }
            .take(KNOWN_ENTITY_LIMIT)
        return selected.map { entity ->
            EntityContext(entity = entity, aliases = entityRepository.getAliases(entity.id).map { it.alias })
        }
    }

    /** Dot product; vectors from [TextEmbedder] are L2-normalized, so this is cosine. */
    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }

    /** Entities plus the detected emotions as canonical emotion nodes. */
    private fun mergeEntities(comprehension: Comprehension): List<ExtractedEntity> {
        val fromExtractor = comprehension.entities.filterNot { it.type == EntityType.EMOTION }
        val fromEmotions = comprehension.emotions.map { emotion ->
            ExtractedEntity(
                name = emotion.label,
                type = EntityType.EMOTION,
                confidence = emotion.intensity,
                salience = emotion.intensity.coerceAtLeast(MIN_SALIENCE),
                properties = mapOf("valence" to emotion.valence.toString()),
            )
        }
        return (fromExtractor + fromEmotions)
            .distinctBy { canonicalEntityKey(it.type, it.name) }
    }

    /**
     * Splits the extracted entities into the ones that earn a node and the keys
     * of the incidental ones that don't. The author and every emotion always
     * survive (the self is the center; emotions get attributed to it). A person
     * the LLM still slipped in as a stranger, or any low-salience one-off, is
     * dropped so the graph stays about what matters.
     */
    private fun pruneIncidental(
        extracted: List<ExtractedEntity>,
    ): Pair<List<ExtractedEntity>, Set<String>> {
        val kept = mutableListOf<ExtractedEntity>()
        val prunedKeys = mutableSetOf<String>()
        extracted.forEach { entity ->
            val isSelf = entity.type == EntityType.PERSON && entity.name.equals("Yo", ignoreCase = true)
            val keep = isSelf || entity.type == EntityType.EMOTION || entity.salience >= MIN_SALIENCE
            if (keep) kept += entity else prunedKeys += canonicalEntityKey(entity.type, entity.name)
        }
        return kept to prunedKeys
    }

    private suspend fun persistEntities(
        extracted: List<ExtractedEntity>,
        entryId: String,
        observedAt: Long,
    ): Map<String, String> {
        val idsByKey = mutableMapOf<String, String>()
        extracted.forEach { candidate ->
            val entity = entityRepository.upsertMention(
                name = candidate.name,
                type = candidate.type,
                observedAt = observedAt,
                properties = candidate.properties,
            )
            idsByKey[canonicalEntityKey(candidate.type, candidate.name)] = entity.id
            // "me masturbé" mentioned, "masturbación" canonical: the literal
            // wording becomes an alias so future mentions resolve directly.
            candidate.mentionedAs?.let { alias ->
                entityRepository.addAlias(entity.id, alias, AliasSource.AI)
            }
        }
        lifeEntryRepository.linkEntities(entryId, idsByKey.values.toList())
        return idsByKey
    }

    private suspend fun persistRelationships(
        comprehension: Comprehension,
        entityIdsByKey: Map<String, String>,
        prunedKeys: Set<String>,
        entryId: String,
        observedAt: Long,
    ) {
        comprehension.relationships.forEach { relationship ->
            val sourceKey = canonicalEntityKey(relationship.sourceType, relationship.sourceName)
            val targetKey = canonicalEntityKey(relationship.targetType, relationship.targetName)
            // An edge into a pruned node would resurrect the incidental entity:
            // drop it so the node stays gone.
            if (sourceKey in prunedKeys || targetKey in prunedKeys) return@forEach
            val sourceId = entityIdsByKey[sourceKey]
                ?: entityRepository.upsertMention(relationship.sourceName, relationship.sourceType, observedAt).id
            val targetId = entityIdsByKey[targetKey]
                ?: entityRepository.upsertMention(relationship.targetName, relationship.targetType, observedAt).id
            if (sourceId != targetId) {
                relationshipRepository.upsertObservation(
                    sourceEntityId = sourceId,
                    targetEntityId = targetId,
                    type = relationship.type,
                    entryId = entryId,
                    observedAt = observedAt,
                    // Provenance: the verified quote that justifies this edge,
                    // so the chat can explain why a connection exists.
                    properties = relationship.evidence
                        ?.let { mapOf("evidence" to it) }
                        .orEmpty(),
                )
            }
        }
    }

    /**
     * Guarantees every emotion is anchored to the author with a `felt` edge.
     * The LLM is asked to connect emotions to their cause, but attribution to
     * the self must never be left to chance: an unattached emotion node tells
     * nothing. Idempotent — if the LLM already emitted the edge it just
     * reinforces it.
     */
    private suspend fun connectEmotionsToSelf(
        comprehension: Comprehension,
        entityIdsByKey: Map<String, String>,
        entryId: String,
        observedAt: Long,
    ) {
        if (comprehension.emotions.isEmpty()) return
        val selfId = entityIdsByKey[canonicalEntityKey(EntityType.PERSON, SELF_NAME)]
            ?: entityRepository.upsertMention(SELF_NAME, EntityType.PERSON, observedAt).id
                .also { lifeEntryRepository.linkEntities(entryId, listOf(it)) }
        comprehension.emotions.forEach { emotion ->
            val emotionId = entityIdsByKey[canonicalEntityKey(EntityType.EMOTION, emotion.label)] ?: return@forEach
            if (emotionId != selfId) {
                relationshipRepository.upsertObservation(
                    sourceEntityId = selfId,
                    targetEntityId = emotionId,
                    type = RelationType.FELT,
                    entryId = entryId,
                    observedAt = observedAt,
                )
            }
        }
    }

    private suspend fun persistEvents(
        comprehension: Comprehension,
        entryId: String,
        capturedAt: Long,
        now: Long,
    ): List<Event> {
        val events = comprehension.events.map { extracted ->
            Event(
                id = idGenerator.newId(),
                entryId = entryId,
                type = extracted.type,
                title = extracted.title,
                durationMinutes = extracted.durationMinutes,
                properties = extracted.properties,
                startedAt = capturedAt,
                createdAt = now,
            )
        }
        eventRepository.insertAll(events)
        return events
    }

    private suspend fun deriveMetrics(
        events: List<Event>,
        emotions: List<DetectedEmotion>,
        entryId: String,
        capturedAt: Long,
    ) {
        val metrics = mutableListOf<Metric>()

        events.forEach { event ->
            val duration = event.durationMinutes?.toDouble()
            when (event.type) {
                EventType.SLEEP -> if (duration != null) {
                    metrics += metric(MetricKey.SLEEP_HOURS, duration / 60.0, "horas", capturedAt, entryId)
                }
                EventType.WORKOUT -> if (duration != null) {
                    metrics += metric(MetricKey.WORKOUT_MINUTES, duration, "minutos", capturedAt, entryId)
                }
                EventType.SOCIAL -> if (duration != null) {
                    metrics += metric(MetricKey.SOCIAL_MINUTES, duration, "minutos", capturedAt, entryId)
                }
                EventType.LEISURE -> if (duration != null) {
                    metrics += metric(MetricKey.LEISURE_MINUTES, duration, "minutos", capturedAt, entryId)
                }
                else -> Unit
            }
        }

        if (emotions.isNotEmpty()) {
            metrics += metric(
                key = MetricKey.MOOD_VALENCE,
                value = emotions.map { it.valence.toDouble() }.average(),
                unit = "valence",
                recordedAt = capturedAt,
                entryId = entryId,
            )
        }

        metricsRepository.recordAll(metrics)
    }

    private fun metric(key: MetricKey, value: Double, unit: String, recordedAt: Long, entryId: String) =
        Metric(
            id = idGenerator.newId(),
            key = key,
            value = value,
            unit = unit,
            recordedAt = recordedAt,
            sourceEntryId = entryId,
        )

    /** Indexes the entry in the semantic space used by search and clustering. */
    private suspend fun indexEmbedding(entryId: String, text: String) {
        val vector = textEmbedder.embed(text)
        if (vector.all { it == 0f }) return
        embeddingRepository.upsert(entryId, EmbeddingOwnerType.ENTRY, textEmbedder.modelId, vector)
    }

    private fun summaryFor(kind: com.mnemosyne.core.domain.model.EntryKind, text: String?): String {
        if (text.isNullOrBlank()) {
            return when (kind) {
                com.mnemosyne.core.domain.model.EntryKind.AUDIO -> "Nota de voz (pendiente de transcripción)"
                else -> "Experiencia registrada"
            }
        }
        val cleaned = text.trim().replace(Regex("\\s+"), " ")
        if (cleaned.length <= SUMMARY_MAX) return cleaned
        val cut = cleaned.take(SUMMARY_MAX)
        return cut.substringBeforeLast(' ', cut) + "…"
    }

    private companion object {
        const val SUMMARY_MAX = 160
        const val KNOWN_ENTITY_LIMIT = 80

        /** Upper bound of entities embedded per entry, to cap rebuild cost on big graphs. */
        const val MAX_CONSIDERED = 600

        /** Top-N entities by semantic similarity to the entry. */
        const val SEMANTIC_CANDIDATES = 50

        /** Most-mentioned nodes always included, so central context never drops out. */
        const val TOP_MENTION_CANDIDATES = 30

        /** Canonical name of the author node — the center of the whole graph. */
        const val SELF_NAME = "Yo"

        /**
         * Below this salience an entity is incidental (a place named once, a
         * stranger from a single encounter) and never reaches the graph.
         */
        const val MIN_SALIENCE = 0.3f
    }
}
