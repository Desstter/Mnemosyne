package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.llm.LlmGateway
import com.mnemosyne.core.data.llm.LlmHttp
import com.mnemosyne.core.domain.ai.ChatMemorySystem
import com.mnemosyne.core.domain.ai.ChatRole
import com.mnemosyne.core.domain.ai.ChatTurn
import com.mnemosyne.core.domain.ai.InsightContext
import com.mnemosyne.core.domain.ai.InsightGenerator
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.MemoryAnswer
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightKind
import com.mnemosyne.core.domain.model.InsightSource
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.SearchQuery
import com.mnemosyne.core.domain.repository.EntityRepository
import com.mnemosyne.core.domain.repository.IdentityRepository
import com.mnemosyne.core.domain.repository.LifeEntryRepository
import com.mnemosyne.core.domain.repository.RelationshipRepository
import com.mnemosyne.core.domain.repository.SearchRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Frontier-LLM intelligence engines (insights + conversational memory).
 * No heuristic fallbacks: when the model is unavailable these produce nothing
 * new rather than something fake — the existing knowledge stays untouched.
 */

/**
 * Insight generation in two passes, like a person would: first a free-prose
 * reading of the recent window (full entry texts, metrics, graph), then the
 * structured distillation of that reading into persistable insights.
 */
class LlmInsightGenerator @Inject constructor(
    private val gateway: LlmGateway,
    private val timeProvider: TimeProvider,
) : InsightGenerator {

    override suspend fun generate(context: InsightContext): List<Insight> = try {
        if (context.entries.isEmpty()) {
            emptyList()
        } else {
            val digest = describe(context)
            // Pass 1 — deep reasoning over the window, in free prose.
            val analysis = gateway.complete(
                LlmRequest(
                    systemPrompt = ANALYSIS_PROMPT,
                    userPrompt = digest,
                    temperature = LlmPrompts.Temperature.ANALYSIS,
                    maxOutputTokens = 4096,
                    jsonOutput = false,
                    reasoning = true,
                ),
            )
            if (analysis == null) {
                emptyList()
            } else {
                // Pass 2 — distill into structured insights on the fast model.
                val raw = gateway.complete(
                    LlmRequest(
                        systemPrompt = STRUCTURE_PROMPT,
                        userPrompt = buildString {
                            appendLine(digest)
                            appendLine()
                            appendLine("TU ANÁLISIS PREVIO DE ESTOS DATOS:")
                            appendLine(analysis.trim())
                        },
                        temperature = LlmPrompts.Temperature.INSIGHT_STRUCTURE,
                        maxOutputTokens = 8192,
                    ),
                )
                if (raw == null) emptyList() else parse(raw, context)
            }
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        android.util.Log.w("MnemosyneLlm", "insights: LLM falló, se conservan los existentes", error)
        emptyList()
    }

    /** Rich textual digest of the window: full entries, metrics, graph. */
    private fun describe(context: InsightContext): String = buildString {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
        // Anchoring "today" lets the model reason about recency and gaps
        // ("llevas N días sin..."), invisible without an absolute reference.
        appendLine("HOY ES: ${dateFormat.format(Date(timeProvider.nowMillis()))}")
        appendLine()
        appendLine("EXPERIENCIAS RECIENTES (id | fecha | texto completo):")
        context.entries.take(MAX_ENTRIES).forEach { entry ->
            val text = (entry.rawText ?: entry.summary).orEmpty()
                .replace('\n', ' ').take(ENTRY_CHARS)
            appendLine("- ${entry.id} | ${dateFormat.format(Date(entry.capturedAt))} | $text")
        }
        appendLine()
        val perAppKeys = setOf(MetricKey.APP_USAGE_MINUTES, MetricKey.APP_OPENS, MetricKey.APP_CATEGORY_MINUTES)
        appendLine("MÉTRICAS (clave: promedio × n):")
        context.metrics.filter { it.key !in perAppKeys }.groupBy { it.key.value }.forEach { (key, values) ->
            val avg = values.map { it.value }.average()
            appendLine("- $key: ${"%.2f".format(Locale.ROOT, avg)} × ${values.size}")
        }
        appendLine()
        describeDeviceUsage(context)
        appendLine("ENTIDADES MÁS PRESENTES (nombre | tipo | menciones):")
        context.entities.sortedByDescending { it.mentionCount }.take(MAX_ENTITIES).forEach {
            appendLine("- ${it.name} | ${it.type.value} | ${it.mentionCount}")
        }
        describeGraph(context)
    }

    /** The observed edges, so insights can reason over real connections. */
    private fun StringBuilder.describeGraph(context: InsightContext) {
        if (context.relationships.isEmpty()) return
        val byId = context.entities.associateBy { it.id }
        appendLine()
        appendLine("RELACIONES DEL GRAFO (origen —tipo→ destino | observaciones):")
        context.relationships
            .sortedWith(compareByDescending { it.observationCount })
            .take(MAX_RELATIONSHIPS)
            .forEach { relationship ->
                val source = byId[relationship.sourceEntityId] ?: return@forEach
                val target = byId[relationship.targetEntityId] ?: return@forEach
                appendLine(
                    "- ${source.name} —${relationship.type.value}→ ${target.name} | ${relationship.observationCount}",
                )
            }
    }

    /** Per-app/category telemetry so the model can cross phone habits with sleep and mood. */
    private fun StringBuilder.describeDeviceUsage(context: InsightContext) {
        val appMinutes = context.metrics.filter { it.key == MetricKey.APP_USAGE_MINUTES }
        if (appMinutes.isEmpty()) return
        val opensByApp = context.metrics.filter { it.key == MetricKey.APP_OPENS }
            .groupBy { it.properties["appName"].orEmpty() }
            .mapValues { (_, values) -> values.sumOf { it.value } }
        appendLine("USO DEL TELÉFONO (app: minutos totales | aperturas | días):")
        appMinutes.groupBy { it.properties["appName"] ?: "desconocida" }.entries
            .sortedByDescending { (_, values) -> values.sumOf { it.value } }
            .take(MAX_APPS)
            .forEach { (app, values) ->
                val minutes = values.sumOf { it.value }.toInt()
                val opens = opensByApp[app]?.toInt() ?: 0
                appendLine("- $app: $minutes min | $opens aperturas | ${values.size} días")
            }
        val categories = context.metrics.filter { it.key == MetricKey.APP_CATEGORY_MINUTES }
            .groupBy { it.properties["category"] ?: "otros" }
            .mapValues { (_, values) -> values.sumOf { it.value } }
        if (categories.isNotEmpty()) {
            appendLine("POR CATEGORÍA DE APP (minutos totales):")
            categories.entries.sortedByDescending { it.value }.forEach { (category, minutes) ->
                appendLine("- $category: ${minutes.toInt()} min")
            }
        }
        appendLine()
    }

    private fun parse(raw: String, context: InsightContext): List<Insight> {
        val now = timeProvider.nowMillis()
        val knownEntryIds = context.entries.map { it.id }.toSet()
        val items = LlmHttp.parseJsonObjectLenient(raw).optJSONArray("insights")
            ?: return emptyList()
        val results = mutableListOf<Insight>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val body = item.optString("body").trim()
            if (title.isEmpty() || body.isEmpty()) continue
            val kind = runCatching {
                InsightKind.valueOf(item.optString("kind").trim().uppercase(Locale.ROOT))
            }.getOrDefault(InsightKind.INTERPRETATION)
            val relatedEntryIds = item.optJSONArray("relatedEntryIds")?.let { array ->
                (0 until array.length()).map { array.optString(it) }.filter { it in knownEntryIds }
            }.orEmpty()
            results += Insight(
                // Stable per title: regenerating the same conclusion replaces
                // it instead of piling up duplicates.
                id = "insight-ai-${stableKey(title)}",
                kind = kind,
                title = title.take(120),
                body = body.take(1500),
                confidence = item.optDouble("confidence", 0.6).toFloat().coerceIn(0f, 1f),
                source = InsightSource.AI,
                createdAt = now,
                periodEnd = now,
                relatedEntryIds = relatedEntryIds,
            )
            if (results.size >= MAX_INSIGHTS) break
        }
        return results
    }

    private fun stableKey(title: String): String =
        title.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.hashCode().toUInt().toString(16)

    private companion object {
        const val MAX_ENTRIES = 25
        const val ENTRY_CHARS = 2000
        const val MAX_ENTITIES = 30
        const val MAX_RELATIONSHIPS = 60
        const val MAX_APPS = 12
        const val MAX_INSIGHTS = 8

        val ANALYSIS_PROMPT = """
            Eres el analista personal de Mnemosyne, el diario íntimo de una sola persona.
            Recibes la ventana reciente de su vida: sus experiencias COMPLETAS (transcritas
            de voz, con muletillas y digresiones), métricas (sueño, ánimo, pantalla, uso
            nocturno), uso de apps y su grafo personal (entidades y relaciones observadas).

            Lee todo como lo haría un psicólogo perspicaz y cálido que además sabe de datos.
            SIN CENSURA: sexualidad, masturbación, deseo, soledad, drogas... se analizan con
            la misma seriedad y neutralidad que el ejercicio o el trabajo.

            Escribe tu análisis en prosa:
            1. NARRATIVAS — qué historias atraviesan estas experiencias (una persona que
               le interesa, un conflicto, una meta...) y cómo evolucionan entre entradas.
               Cita frases concretas.
            2. PATRONES DE FONDO — mecanismos psicológicos o de conducta que se repiten
               (sobrepensar, idealizar, regular emociones con hábitos, evitar...) y qué
               los dispara. Distingue lo que la persona HACE de lo que IMAGINA.
            3. CRUCES — qué dicen los datos al cruzarlos: pantalla vs sueño, uso nocturno
               vs ánimo, personas/actividades vs emociones. Solo cruces que los datos
               realmente sustentan; señala cuando falta información.
            4. HIPÓTESIS — conjeturas honestas y útiles, marcadas como tales, del tipo que
               ayudaría a la persona a entenderse mejor; nada genérico ni de manual.

            Sé concreto, humano y directo. No inventes datos. No des consejos vacíos.
        """.trimIndent()

        val STRUCTURE_PROMPT = """
            Eres el motor de insights de Mnemosyne. Recibes la ventana de datos y TU PROPIO
            análisis previo. Destílalo en como máximo 8 insights de alta calidad.

            Cada insight debe poder sostenerse solo: concreto, citando lo que se ve en los
            datos ("En tus últimas 3 entradas...", "Los días con más de X..."), no trivial,
            y útil para que la persona se entienda mejor. En segunda persona. El "body"
            puede tener varias frases (hasta ~1200 caracteres): desarrolla la idea con la
            profundidad de tu análisis, no la recortes a un titular.
            SIN CENSURA: temas íntimos con la misma seriedad que cualquier otro.
            Evita: obviedades ("registraste 3 experiencias"), consejos genéricos, repetir
            dos veces la misma idea con palabras distintas.

            kind permitidos: observation, pattern, correlation, hypothesis, interpretation,
            behavior_shift, emotional_shift, evolution. Usa "hypothesis" para conjeturas.
            relatedEntryIds: ids de las experiencias que sustentan el insight.
            confidence: qué tan sustentado está en los datos (0.4 conjetura, 0.9 evidente).
            Responde SOLO con un documento JSON:
            {"insights":[{"kind":"correlation","title":"...","body":"...","confidence":0.7,"relatedEntryIds":["..."]}]}
        """.trimIndent()
    }
}

/**
 * Real conversation over the memory: retrieves the most relevant experiences
 * (hybrid FTS + semantic search) plus the personal graph, and asks the LLM to
 * answer grounded on them — with the depth and warmth of a good confidant.
 */
class LlmChatMemorySystem @Inject constructor(
    private val gateway: LlmGateway,
    private val searchRepository: SearchRepository,
    private val lifeEntryRepository: LifeEntryRepository,
    private val entityRepository: EntityRepository,
    private val relationshipRepository: RelationshipRepository,
    private val identityRepository: IdentityRepository,
) : ChatMemorySystem {

    override suspend fun ask(question: String, history: List<ChatTurn>): MemoryAnswer {
        val memories = gatherContext(question)
        return try {
            val raw = gateway.complete(
                LlmRequest(
                    systemPrompt = SYSTEM_PROMPT,
                    userPrompt = buildPrompt(question, memories, history),
                    temperature = LlmPrompts.Temperature.CHAT,
                    maxOutputTokens = 4096,
                ),
            ) ?: return MemoryAnswer(
                answer = "Para conversar con tu memoria activa la IA en la nube en Ajustes " +
                    "(proveedor y API key).",
            )
            parse(raw, memories.map { it.id }.toSet())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            MemoryAnswer(answer = "No pude consultar tu memoria: ${error.message}")
        }
    }

    private suspend fun gatherContext(question: String): List<MemorySnippet> {
        val matched = runCatching {
            searchRepository.search(SearchQuery(text = question)).take(MAX_SEARCH_RESULTS)
        }.getOrDefault(emptyList())
        val recent = runCatching {
            lifeEntryRepository.getAllActive().take(MAX_RECENT)
        }.getOrDefault(emptyList())

        val snippets = linkedMapOf<String, MemorySnippet>()
        matched.forEach { timeline ->
            val entry = timeline.entry
            snippets[entry.id] = MemorySnippet(entry.id, entry.capturedAt, textOf(entry.summary, entry.rawText))
        }
        recent.forEach { entry ->
            snippets.putIfAbsent(
                entry.id,
                MemorySnippet(entry.id, entry.capturedAt, textOf(entry.summary, entry.rawText)),
            )
        }
        return snippets.values.filter { it.text.isNotBlank() }.take(MAX_CONTEXT)
    }

    private fun textOf(summary: String?, rawText: String?): String =
        (rawText ?: summary).orEmpty().replace('\n', ' ').take(SNIPPET_CHARS)

    /** Compact projection of the personal graph: who and what matters, connected how. */
    private suspend fun describeGraph(): String {
        val entities = runCatching { entityRepository.getAll() }.getOrDefault(emptyList())
            .filterNot { it.isArchived }
        if (entities.isEmpty()) return ""
        val byId = entities.associateBy { it.id }
        val relationships = runCatching { relationshipRepository.getAll() }.getOrDefault(emptyList())
        return buildString {
            appendLine("GRAFO PERSONAL (lo que Mnemosyne sabe del usuario):")
            entities.sortedByDescending { it.mentionCount }.take(MAX_GRAPH_ENTITIES).forEach {
                appendLine("- ${it.name} | ${it.type.value} | ${it.mentionCount} menciones")
            }
            if (relationships.isNotEmpty()) {
                appendLine("RELACIONES OBSERVADAS:")
                relationships
                    .sortedByDescending { it.observationCount }
                    .take(MAX_GRAPH_RELATIONSHIPS)
                    .forEach { relationship ->
                        val source = byId[relationship.sourceEntityId] ?: return@forEach
                        val target = byId[relationship.targetEntityId] ?: return@forEach
                        appendLine("- ${source.name} —${relationship.type.value}→ ${target.name}")
                    }
            }
            appendLine()
        }
    }

    /** The living self-model, so answers carry identity awareness, not just facts. */
    private suspend fun describeSelf(): String {
        val profile = runCatching { identityRepository.observeProfile().first() }.getOrNull()
        val beliefs = runCatching { identityRepository.observeBeliefs().first() }.getOrDefault(emptyList())
        val themes = runCatching { identityRepository.observeThemes().first() }.getOrDefault(emptyList())
        if (profile?.narrative == null && beliefs.isEmpty() && themes.isEmpty()) return ""
        return buildString {
            appendLine("QUIÉN ERES (modelo vivo que Mnemosyne mantiene del autor):")
            profile?.narrative?.let { appendLine("- Momento vital: $it") }
            profile?.coreValues?.takeIf { it.isNotEmpty() }?.let {
                appendLine("- Valores: ${it.joinToString(", ")}")
            }
            themes.sortedByDescending { it.salience }.take(MAX_SELF_THEMES).forEach {
                appendLine("- Hilo de vida: ${it.name}${it.description?.let { d -> " — $d" }.orEmpty()}")
            }
            beliefs.take(MAX_SELF_BELIEFS).forEach { appendLine("- Creencia: ${it.statement}") }
            appendLine()
        }
    }

    private suspend fun buildPrompt(
        question: String,
        memories: List<MemorySnippet>,
        history: List<ChatTurn>,
    ): String = buildString {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
        appendLine("HOY ES: ${dateFormat.format(Date(System.currentTimeMillis()))}")
        appendLine()
        append(describeSelf())
        append(describeGraph())
        appendLine("MEMORIAS (id | fecha | texto):")
        if (memories.isEmpty()) appendLine("(sin memorias registradas todavía)")
        memories.forEach { appendLine("- ${it.id} | ${dateFormat.format(Date(it.capturedAt))} | ${it.text}") }
        appendLine()
        if (history.isNotEmpty()) {
            appendLine("CONVERSACIÓN PREVIA:")
            history.takeLast(MAX_HISTORY_TURNS).forEach { turn ->
                val who = if (turn.role == ChatRole.USER) "Tú" else "Mnemosyne"
                appendLine("$who: ${turn.text}")
            }
            appendLine()
        }
        appendLine("PREGUNTA: $question")
    }

    private fun parse(raw: String, knownIds: Set<String>): MemoryAnswer {
        val root = runCatching { LlmHttp.parseJsonObjectLenient(raw) }.getOrNull()
            ?: return MemoryAnswer(answer = raw.trim())
        val supporting = root.optJSONArray("supportingEntryIds")?.let { array ->
            (0 until array.length()).map { array.optString(it) }.filter { it in knownIds }
        }.orEmpty()
        val answer = root.optString("answer").trim()
        return if (answer.isEmpty()) {
            MemoryAnswer(answer = raw.trim())
        } else {
            MemoryAnswer(answer = answer, supportingEntryIds = supporting)
        }
    }

    private data class MemorySnippet(val id: String, val capturedAt: Long, val text: String)

    private companion object {
        const val MAX_SEARCH_RESULTS = 10
        const val MAX_RECENT = 8
        const val MAX_CONTEXT = 16
        const val MAX_HISTORY_TURNS = 12
        const val SNIPPET_CHARS = 1500
        const val MAX_GRAPH_ENTITIES = 30
        const val MAX_GRAPH_RELATIONSHIPS = 40
        const val MAX_SELF_THEMES = 6
        const val MAX_SELF_BELIEFS = 6

        val SYSTEM_PROMPT = """
            Eres Mnemosyne, la memoria conversacional del diario íntimo de una sola persona.
            Hablas con el autor del diario, en español, en segunda persona. Tienes sus
            memorias (entradas reales del diario), su grafo personal y la conversación previa.

            Cómo respondes:
            - Como un confidente inteligente y cálido: directo, honesto, sin juicios.
              Razonas sobre lo que las memorias muestran, conectas entradas entre sí,
              distingues lo que la persona HIZO de lo que IMAGINÓ o teme, y señalas con
              cariño los patrones que se ven (sobrepensar, idealizar...).
            - Te basas ÚNICAMENTE en las memorias y el grafo proporcionados. Si no
              contienen la respuesta, lo dices honestamente; jamás inventas recuerdos.
            - SIN CENSURA: sexualidad, deseo, soledad y cualquier tema íntimo se tratan
              con total naturalidad; el diario existe para eso.
            - Profundidad proporcional a la pregunta: una pregunta factual recibe una
              respuesta breve; una pregunta sobre la vida o las emociones merece una
              respuesta desarrollada, con matices y, si ayuda, una hipótesis marcada
              como tal.

            Responde SOLO con un documento JSON:
            {"answer":"...","supportingEntryIds":["id de las memorias que usaste"]}
        """.trimIndent()
    }
}
