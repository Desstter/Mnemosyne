package com.mnemosyne.core.data.repository

import com.mnemosyne.core.data.mapper.toTimelineEntry
import com.mnemosyne.core.database.dao.LifeEntryDao
import com.mnemosyne.core.database.dao.TranscriptDao
import com.mnemosyne.core.database.relation.LifeEntryWithRelations
import com.mnemosyne.core.domain.ai.TextEmbedder
import com.mnemosyne.core.domain.model.EmbeddingOwnerType
import com.mnemosyne.core.domain.model.SearchQuery
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.repository.EmbeddingRepository
import com.mnemosyne.core.domain.repository.SearchRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hybrid search: exact/prefix matches via FTS plus semantic neighbors via
 * cosine similarity over the local entry embeddings. Lexical hits come first
 * (newest first); semantic-only hits follow, ordered by similarity.
 */
@Singleton
class DefaultSearchRepository @Inject constructor(
    private val lifeEntryDao: LifeEntryDao,
    private val transcriptDao: TranscriptDao,
    private val textEmbedder: TextEmbedder,
    private val embeddingRepository: EmbeddingRepository,
) : SearchRepository {

    override suspend fun search(query: SearchQuery): List<TimelineEntry> {
        val text = query.text.trim()

        val textMatches = if (text.isNotEmpty()) {
            val ftsRows = lifeEntryDao.searchFts(toFtsMatch(text))
            val transcriptIds = transcriptDao.searchEntryIds(text)
            val extraRows = if (transcriptIds.isNotEmpty()) lifeEntryDao.getByIds(transcriptIds) else emptyList()
            (ftsRows + extraRows).distinctBy { it.entry.id }
        } else {
            lifeEntryDao.getTimeline()
        }

        val lexical = textMatches.sortedByDescending { it.entry.capturedAt }
        val semantic = if (text.isNotEmpty()) {
            semanticMatches(text, excludeIds = lexical.map { it.entry.id }.toSet())
        } else {
            emptyList()
        }

        return (lexical + semantic)
            .filter { row -> passesFilters(row, query) }
            .map { it.toTimelineEntry() }
    }

    private suspend fun semanticMatches(
        text: String,
        excludeIds: Set<String>,
    ): List<LifeEntryWithRelations> {
        val queryVector = textEmbedder.embed(text)
        if (queryVector.all { it == 0f }) return emptyList()

        val rankedIds = embeddingRepository
            .getAllVectors(EmbeddingOwnerType.ENTRY, textEmbedder.modelId)
            .filterKeys { it !in excludeIds }
            .mapNotNull { (entryId, vector) ->
                val score = cosine(queryVector, vector)
                if (score >= MIN_SIMILARITY) entryId to score else null
            }
            .sortedByDescending { it.second }
            .take(MAX_SEMANTIC_RESULTS)
            .map { it.first }
        if (rankedIds.isEmpty()) return emptyList()

        val rowsById = lifeEntryDao.getByIds(rankedIds).associateBy { it.entry.id }
        return rankedIds.mapNotNull { rowsById[it] }
    }

    private fun passesFilters(row: LifeEntryWithRelations, query: SearchQuery): Boolean {
        val from = query.from
        val to = query.to
        if (from != null && row.entry.capturedAt < from) return false
        if (to != null && row.entry.capturedAt > to) return false
        if (query.types.isEmpty()) return true
        val allowedTypes = query.types.map { it.value }.toSet()
        return row.entities.any { it.type in allowedTypes }
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        // Vectors are stored L2-normalized, so the dot product is the cosine.
        return dot
    }

    /** Builds a prefix-match FTS query, escaping user input. */
    private fun toFtsMatch(text: String): String =
        text.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { token -> "\"${token.replace("\"", "")}\"*" }

    private companion object {
        const val MIN_SIMILARITY = 0.22f
        const val MAX_SEMANTIC_RESULTS = 20
    }
}
