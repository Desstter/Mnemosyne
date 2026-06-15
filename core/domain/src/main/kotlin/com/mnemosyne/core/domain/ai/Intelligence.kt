package com.mnemosyne.core.domain.ai

import com.mnemosyne.core.domain.model.Belief
import com.mnemosyne.core.domain.model.DailySummary
import com.mnemosyne.core.domain.model.GraphSnapshot
import com.mnemosyne.core.domain.model.IdentityProfile
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.LifeTheme
import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.Pattern
import com.mnemosyne.core.domain.model.Relationship

/** Groups related experiences into coherent memories. */
interface MemoryClusterer {
    suspend fun cluster(entries: List<LifeEntry>): List<MemoryCluster>
}

/** Detects recurring structures across experiences and metrics. */
interface PatternDetector {
    suspend fun detect(entries: List<LifeEntry>, metrics: List<Metric>): List<Pattern>
}

/** Produces interpreted knowledge from a window of life data. */
interface InsightGenerator {
    suspend fun generate(context: InsightContext): List<Insight>
}

data class InsightContext(
    val entries: List<LifeEntry>,
    val metrics: List<Metric>,
    val entities: List<KnowledgeEntity>,
    /** Observed graph edges, so insights can reason over real connections. */
    val relationships: List<Relationship> = emptyList(),
)

/** Projects the relational knowledge base into a navigable graph. */
interface GraphGenerator {
    /**
     * Builds the neighborhood graph around [centerEntityId] (or the user when
     * null). [sinceMillis] yields a temporal view: only entities seen and
     * relationships observed after that instant are projected.
     */
    suspend fun project(
        centerEntityId: String?,
        entities: List<KnowledgeEntity>,
        relationships: List<Relationship>,
        sinceMillis: Long? = null,
    ): GraphSnapshot
}

/** Conversational access to the memory system. */
interface ChatMemorySystem {
    /**
     * Answers [question] grounded on the user's memories. [history] carries the
     * prior turns of the same conversation so follow-ups keep context; pass it
     * empty for a one-shot question.
     */
    suspend fun ask(question: String, history: List<ChatTurn> = emptyList()): MemoryAnswer
}

/** One prior turn of a chat conversation. */
data class ChatTurn(val role: ChatRole, val text: String)

enum class ChatRole { USER, ASSISTANT }

data class MemoryAnswer(
    val answer: String,
    val supportingEntryIds: List<String> = emptyList(),
)

/**
 * Synthesizes the evolving "self": who the system believes the user is, from a
 * window of their life. Frontier-LLM only: returns null when the model is
 * unavailable or there is not enough material yet, and the caller keeps the
 * previous self-model instead of overwriting it with something fake.
 */
interface SelfModelGenerator {
    suspend fun generate(context: SelfModelContext): SelfModel?
}

data class SelfModelContext(
    val userId: String,
    val entries: List<LifeEntry>,
    val summaries: List<DailySummary>,
    val topEntities: List<KnowledgeEntity>,
    val clusters: List<MemoryCluster>,
    val nowMillis: Long,
)

data class SelfModel(
    val profile: IdentityProfile,
    val beliefs: List<Belief>,
    val themes: List<LifeTheme>,
)
