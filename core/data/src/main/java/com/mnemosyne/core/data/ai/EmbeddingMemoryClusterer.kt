package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.MemoryClusterer
import com.mnemosyne.core.domain.ai.TextEmbedder
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.sqrt

/**
 * Greedy centroid clustering over the local entry embeddings: each entry joins
 * the closest existing cluster when the cosine similarity to its centroid
 * clears [MIN_SIMILARITY], otherwise it seeds a new one. Deterministic given
 * the same entries, and cheap enough to recompute nightly from scratch
 * (clusters are a derived view of the timeline, never a source of truth).
 */
class EmbeddingMemoryClusterer @Inject constructor(
    private val embeddingRepository: EmbeddingRepository,
    private val textEmbedder: TextEmbedder,
    private val timeProvider: TimeProvider,
) : MemoryClusterer {

    override suspend fun cluster(entries: List<LifeEntry>): List<MemoryCluster> {
        val now = timeProvider.nowMillis()
        val stored = embeddingRepository.getAllVectors(EmbeddingOwnerType.ENTRY, textEmbedder.modelId)

        val members = entries
            .filter { !it.isDeleted }
            .mapNotNull { entry ->
                val text = entry.rawText ?: entry.summary ?: return@mapNotNull null
                val vector = stored[entry.id] ?: textEmbedder.embed(text)
                if (vector.all { it == 0f }) null else Member(entry, text, vector)
            }
            .sortedBy { it.entry.capturedAt }
        if (members.size < MIN_CLUSTER_SIZE) return emptyList()

        val buckets = mutableListOf<Bucket>()
        members.forEach { member ->
            val best = buckets.maxByOrNull { it.similarityTo(member.vector) }
            if (best != null && best.similarityTo(member.vector) >= MIN_SIMILARITY) {
                best.add(member)
            } else {
                buckets += Bucket(member)
            }
        }

        return buckets
            .filter { it.members.size >= MIN_CLUSTER_SIZE }
            .map { bucket -> bucket.toCluster(now) }
    }

    private class Member(val entry: LifeEntry, val text: String, val vector: FloatArray)

    private inner class Bucket(seed: Member) {
        val members = mutableListOf(seed)
        private val centroidSum = seed.vector.copyOf()

        fun add(member: Member) {
            members += member
            for (i in centroidSum.indices) centroidSum[i] += member.vector[i]
        }

        fun similarityTo(vector: FloatArray): Float {
            var dot = 0f
            var norm = 0f
            for (i in vector.indices) {
                dot += centroidSum[i] * vector[i]
                norm += centroidSum[i] * centroidSum[i]
            }
            if (norm == 0f) return 0f
            return dot / sqrt(norm)
        }

        fun toCluster(now: Long): MemoryCluster {
            val sorted = members.sortedBy { it.entry.capturedAt }
            val keywords = topKeywords(members.map { it.text })
            val from = formatDay(sorted.first().entry.capturedAt)
            val to = formatDay(sorted.last().entry.capturedAt)
            val period = if (from == to) "el $from" else "entre el $from y el $to"
            return MemoryCluster(
                // Anchored to the earliest member: the id survives growth.
                id = "cluster-${sorted.first().entry.id}",
                label = keywords.joinToString(" · ").ifBlank { "Memoria sin etiquetar" },
                description = "${members.size} experiencias relacionadas $period.",
                entryIds = sorted.map { it.entry.id },
                createdAt = now,
                updatedAt = now,
            )
        }
    }

    /** Most frequent salient tokens of the cluster, as a human-readable label. */
    private fun topKeywords(texts: List<String>): List<String> =
        texts
            .flatMap { text ->
                EmotionLexicon.tokenize(text)
                    .filter { it.length > 2 && it !in HashedProjectionTextEmbedder.SPANISH_STOPWORDS }
                    .distinct()
            }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(LABEL_KEYWORDS)
            .map { it.key }

    private fun formatDay(epochMillis: Long): String =
        DAY_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

    private companion object {
        const val MIN_SIMILARITY = 0.35f
        const val MIN_CLUSTER_SIZE = 2
        const val LABEL_KEYWORDS = 3
        val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM uuuu")
    }
}
