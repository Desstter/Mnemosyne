package com.mnemosyne.core.data.ai

import com.mnemosyne.core.data.llm.LlmGateway
import com.mnemosyne.core.data.llm.LlmHttp
import com.mnemosyne.core.domain.ai.CategorizationProposal
import com.mnemosyne.core.domain.ai.GraphConsolidation
import com.mnemosyne.core.domain.ai.GraphConsolidator
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.MergeProposal
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.KnowledgeEntity
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * The graph librarian: once a day it reads the whole entity inventory and
 * proposes merges (duplicates, morphological variants, over-granular nodes)
 * and is_a categorizations for entities still floating without a category.
 * Proposal-only by design — validation and application live in the domain
 * use case. Without a configured LLM there is nothing to propose: the
 * deterministic person-alias heuristic already runs separately.
 */
class LlmGraphConsolidator @Inject constructor(
    private val gateway: LlmGateway,
) : GraphConsolidator {

    override suspend fun propose(entities: List<KnowledgeEntity>): GraphConsolidation = try {
        val raw = gateway.complete(
            LlmRequest(
                systemPrompt = SYSTEM_PROMPT,
                userPrompt = buildPrompt(entities),
                temperature = LlmPrompts.Temperature.CONSOLIDATION,
                maxOutputTokens = 8192,
            ),
        )
        if (raw == null) GraphConsolidation() else parse(raw)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        android.util.Log.w("MnemosyneLlm", "consolidación: LLM falló, no se proponen cambios", error)
        GraphConsolidation()
    }

    private fun buildPrompt(entities: List<KnowledgeEntity>): String = buildString {
        appendLine("INVENTARIO DE ENTIDADES (nombre | tipo | menciones):")
        entities
            .sortedWith(compareBy({ it.type.value }, { it.name.lowercase(Locale.ROOT) }))
            .take(MAX_ENTITIES)
            .forEach { appendLine("- ${it.name} | ${it.type.value} | ${it.mentionCount}") }
    }

    private fun parse(raw: String): GraphConsolidation {
        val root = LlmHttp.parseJsonObjectLenient(raw)

        val merges = mutableListOf<MergeProposal>()
        root.optJSONArray("merges")?.let { items ->
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val keepName = item.optString("keep").trim()
                val keepType = item.optString("keepType").trim().lowercase(Locale.ROOT)
                val absorbName = item.optString("absorb").trim()
                val absorbType = item.optString("absorbType").trim().lowercase(Locale.ROOT)
                if (keepName.isEmpty() || keepType.isEmpty() || absorbName.isEmpty() || absorbType.isEmpty()) continue
                if (keepName.equals(absorbName, ignoreCase = true) && keepType == absorbType) continue
                merges += MergeProposal(
                    keepName = keepName,
                    keepType = EntityType(keepType),
                    absorbName = absorbName,
                    absorbType = EntityType(absorbType),
                    confidence = item.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f),
                )
            }
        }

        val categorizations = mutableListOf<CategorizationProposal>()
        root.optJSONArray("categories")?.let { items ->
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val entityName = item.optString("entity").trim()
                val entityType = item.optString("entityType").trim().lowercase(Locale.ROOT)
                val categoryName = item.optString("category").trim().lowercase(Locale.ROOT)
                if (entityName.isEmpty() || entityType.isEmpty() || categoryName.isEmpty()) continue
                categorizations += CategorizationProposal(
                    entityName = entityName,
                    entityType = EntityType(entityType),
                    categoryName = categoryName,
                    confidence = item.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f),
                )
            }
        }

        return GraphConsolidation(merges = merges, categorizations = categorizations)
    }

    private companion object {
        const val MAX_ENTITIES = 500

        val SYSTEM_PROMPT = """
            Eres el bibliotecario del grafo de memoria de Mnemosyne, un diario íntimo personal
            en español. Recibes el inventario completo de entidades del grafo y propones cómo
            consolidarlo. SIN CENSURA: entidades sexuales o íntimas se tratan con la misma
            seriedad que las demás.

            1. FUSIONES ("merges"): dos entidades que nombran EL MISMO concepto real.
               - Variantes morfológicas: adjetivo/sustantivo ("triste" → "tristeza"),
                 singular/plural, errores de tipeo, sinónimos claros ("solo" → "soledad").
               - Misma cosa con distinto tipo: media "pornografía" y category "pornografía".
               - Granularidad excesiva: una variante puntual que duplica un hábito canónico
                 ("ver anales" → "ver pornografía") cuando fusionarlas no pierde información
                 importante.
               - "keep" es la forma canónica (sustantivo, singular, la más clara y general);
                 "absorb" desaparece y se vuelve alias de "keep".
               - PERSONAS: fusiona SOLO si es claramente la misma persona (apodo, diminutivo,
                 typo). JAMÁS fusiones a dos personas distintas, ante la duda no propongas.
               - SÉ CONSERVADOR: una fusión equivocada corrompe el grafo; ante la duda, omite.
                 Cosas relacionadas pero distintas ("deseo" y "placer") NO se fusionan.

            2. CATEGORÍAS ("categories"): entidades de tipo activity, media, app, food o topic
               que no cuelgan de ninguna categoría evidente. Propón su categoría is_a
               reutilizando las category existentes del inventario antes de inventar nuevas.
               No propongas categorías para emociones, personas ni deseos.

            confidence: 0.95+ variante obvia de la misma palabra; 0.85-0.95 sinónimo claro;
            menos de 0.8 ante cualquier duda (y entonces mejor omitir la propuesta).
            Si no hay nada que consolidar responde {"merges":[],"categories":[]}.
            Responde SOLO con un documento JSON:
            {"merges":[{"keep":"tristeza","keepType":"emotion","absorb":"triste","absorbType":"emotion","confidence":0.97}],
             "categories":[{"entity":"volleyball","entityType":"activity","category":"deporte","confidence":0.95}]}
        """.trimIndent()
    }
}
