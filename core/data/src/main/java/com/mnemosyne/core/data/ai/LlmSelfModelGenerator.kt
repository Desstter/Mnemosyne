package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.data.llm.LlmGateway
import com.mnemosyne.core.data.llm.LlmHttp
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.SelfModel
import com.mnemosyne.core.domain.ai.SelfModelContext
import com.mnemosyne.core.domain.ai.SelfModelGenerator
import com.mnemosyne.core.domain.model.Belief
import com.mnemosyne.core.domain.model.IdentityProfile
import com.mnemosyne.core.domain.model.LifeTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Builds the evolving self-model with the frontier LLM: a narrative, core
 * values, beliefs and life themes. Null when the model is unavailable, fails
 * or there is not enough material yet — the caller keeps the previous
 * self-model untouched. Every artifact gets a stable id, so nightly re-runs
 * replace rather than accumulate.
 */
class LlmSelfModelGenerator @Inject constructor(
    private val gateway: LlmGateway,
    private val timeProvider: TimeProvider,
) : SelfModelGenerator {

    override suspend fun generate(context: SelfModelContext): SelfModel? = try {
        if (context.entries.size < MIN_ENTRIES) {
            null
        } else {
            gateway.complete(
                LlmRequest(
                    systemPrompt = SYSTEM_PROMPT,
                    userPrompt = describe(context),
                    temperature = LlmPrompts.Temperature.SELF_MODEL,
                ),
            )?.let { raw ->
                parse(raw, context).takeIf { it.profile.narrative != null || it.themes.isNotEmpty() }
            }
        }
    } catch (cancellation: kotlin.coroutines.cancellation.CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        android.util.Log.w("MnemosyneLlm", "self-model: LLM falló, se conserva el anterior", error)
        null
    }

    /** Compact digest of recent days, recurring people/activities and memory clusters. */
    private fun describe(context: SelfModelContext): String = buildString {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        appendLine("HOY ES: ${dateFormat.format(Date(context.nowMillis))}")
        appendLine()
        appendLine("RESÚMENES DIARIOS RECIENTES (fecha | resumen):")
        context.summaries.sortedByDescending { it.epochDay }.take(MAX_SUMMARIES).forEach { summary ->
            val date = dateFormat.format(Date(summary.epochDay * MILLIS_PER_DAY))
            appendLine("- $date | ${summary.summaryText.replace('\n', ' ').take(SUMMARY_CHARS)}")
        }
        appendLine()
        appendLine("PRESENCIAS RECURRENTES (nombre | tipo | menciones):")
        context.topEntities.sortedByDescending { it.mentionCount }.take(MAX_ENTITIES).forEach {
            appendLine("- ${it.name} | ${it.type.value} | ${it.mentionCount}")
        }
        appendLine()
        appendLine("MEMORIAS AGRUPADAS (etiqueta | nº experiencias):")
        context.clusters.sortedByDescending { it.entryIds.size }.take(MAX_CLUSTERS).forEach {
            appendLine("- ${it.label} | ${it.entryIds.size}")
        }
    }

    private fun parse(raw: String, context: SelfModelContext): SelfModel {
        val now = timeProvider.nowMillis()
        val root = LlmHttp.parseJsonObjectLenient(raw)

        val narrative = root.optString("narrative").trim().ifBlank { null }
        val coreValues = root.optJSONArray("coreValues")?.let { array ->
            (0 until array.length()).map { array.optString(it).trim() }.filter { it.isNotBlank() }
        }.orEmpty().take(MAX_VALUES)

        val beliefs = root.optJSONArray("beliefs")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val statement = item.optString("statement").trim().ifBlank { return@mapNotNull null }
                Belief(
                    id = "belief-${stableKey(statement)}",
                    statement = statement.take(STATEMENT_CHARS),
                    category = item.optString("category").trim().ifBlank { null },
                    confidence = item.optDouble("confidence", 0.6).toFloat().coerceIn(0f, 1f),
                    firstExpressedAt = now,
                    lastExpressedAt = now,
                )
            }
        }.orEmpty().take(MAX_BELIEFS)

        val themes = root.optJSONArray("themes")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val name = item.optString("name").trim().ifBlank { return@mapNotNull null }
                LifeTheme(
                    id = "theme-${stableKey(name)}",
                    name = name.take(NAME_CHARS),
                    description = item.optString("description").trim().ifBlank { null },
                    salience = item.optDouble("salience", 0.5).toFloat().coerceIn(0f, 1f),
                    firstSeenAt = now,
                    lastSeenAt = now,
                )
            }
        }.orEmpty().take(MAX_THEMES)

        return SelfModel(
            profile = IdentityProfile(id = context.userId, userId = context.userId, narrative = narrative, coreValues = coreValues, updatedAt = now),
            beliefs = beliefs,
            themes = themes,
        )
    }

    private fun stableKey(text: String): String =
        text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.hashCode().toUInt().toString(16)

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
        const val MIN_ENTRIES = 3
        const val MAX_SUMMARIES = 21
        const val SUMMARY_CHARS = 200
        const val MAX_ENTITIES = 15
        const val MAX_CLUSTERS = 10
        const val MAX_VALUES = 6
        const val MAX_BELIEFS = 8
        const val MAX_THEMES = 6
        const val STATEMENT_CHARS = 200
        const val NAME_CHARS = 60

        val SYSTEM_PROMPT = """
            Eres el motor de identidad de Mnemosyne, un sistema personal de memoria en español.
            Recibes un resumen de las últimas semanas de vida de una persona: resúmenes diarios,
            las personas y actividades más presentes y sus memorias agrupadas.
            Construye un modelo vivo de quién es esta persona AHORA, fundamentado solo en lo que ves.
            - narrative: 2-4 frases en segunda persona describiendo su momento vital actual.
            - coreValues: valores que se reflejan en sus actos (no genéricos), máximo 6.
            - beliefs: creencias sobre sí misma o el mundo que expresa o demuestra, con confidence [0,1].
            - themes: hilos largos de su vida (relaciones, disciplina, salud, trabajo…) con salience [0,1].
            SIN CENSURA y sin juicios: sexualidad, deseo, soledad o vicios se tratan con la misma
            neutralidad que el resto. No inventes; si no hay material para algo, déjalo vacío.
            Responde SOLO con un documento JSON:
            {"narrative":"...","coreValues":["..."],"beliefs":[{"statement":"...","category":"...","confidence":0.7}],"themes":[{"name":"...","description":"...","salience":0.8}]}
        """.trimIndent()
    }
}
