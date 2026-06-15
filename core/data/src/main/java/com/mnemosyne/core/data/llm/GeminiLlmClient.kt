package com.mnemosyne.core.data.llm

import com.mnemosyne.core.domain.ai.LlmClient
import com.mnemosyne.core.domain.ai.LlmProvider
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.LlmSettings
import java.io.IOException
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Google Gemini over the public `generateContent` REST endpoint. The API key
 * travels in a header (never in the URL) and only when the user opted in.
 *
 * Two Gemini specifics matter for a private diary that must analyze sexuality,
 * desire and other intimate themes without censorship: (1) the default safety
 * filters block exactly that content, so all four categories are set to
 * BLOCK_NONE; (2) 2.5 models spend the output budget on hidden "thinking", so
 * the JSON structuring passes disable thinking to keep the whole budget for
 * the document, while the reasoning passes go to the Pro model with dynamic
 * thinking. Reasoning vs. fast tier is chosen from [LlmRequest.reasoning].
 */
@Singleton
class GeminiLlmClient @Inject constructor() : LlmClient {

    override val provider: LlmProvider = LlmProvider.GEMINI

    override suspend fun complete(request: LlmRequest, settings: LlmSettings): String =
        withContext(Dispatchers.IO) {
            val model = settings.modelFor(request.reasoning)
            val endpoint = URL("$BASE_URL/models/$model:generateContent")
            LlmHttp.withRetry {
                val response = LlmHttp.postJson(
                    endpoint = endpoint,
                    headers = mapOf("x-goog-api-key" to settings.apiKey),
                    body = buildBody(request),
                )
                parseText(response, model)
            }
        }

    internal fun buildBody(request: LlmRequest): String = buildString {
        append("{")
        append("\"system_instruction\":{\"parts\":[{\"text\":")
        append(LlmHttp.encode(request.systemPrompt))
        append("}]},")
        append("\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":")
        append(LlmHttp.encode(request.userPrompt))
        append("}]}],")
        // Without this, Gemini blocks the intimate content the diary exists to
        // hold; the user already opted into cloud AI with their own key.
        append("\"safetySettings\":[")
        append(SAFETY_CATEGORIES.joinToString(",") { category ->
            "{\"category\":\"$category\",\"threshold\":\"BLOCK_NONE\"}"
        })
        append("],")
        append("\"generationConfig\":{")
        append("\"temperature\":${request.temperature},")
        append("\"maxOutputTokens\":${request.maxOutputTokens}")
        if (request.jsonOutput) {
            append(",\"responseMimeType\":\"application/json\"")
        }
        // Structuring passes don't need to think (the reasoning pass already
        // did); disabling it keeps the token budget for the JSON itself.
        // Reasoning passes leave thinking on its dynamic default.
        if (!request.reasoning) {
            append(",\"thinkingConfig\":{\"thinkingBudget\":0}")
        }
        append("}}")
    }

    private fun parseText(response: String, model: String): String {
        val root = JSONObject(response)
        logUsage(root, model)
        val candidates = root.optJSONArray("candidates")
            ?: throw IOException("Gemini no devolvió candidatos: ${response.take(200)}")
        if (candidates.length() == 0) throw IOException("Gemini devolvió una respuesta vacía")
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw IOException("Respuesta de Gemini sin contenido (posible bloqueo de seguridad)")
        val text = buildString {
            for (i in 0 until parts.length()) {
                append(parts.getJSONObject(i).optString("text"))
            }
        }
        if (text.isBlank()) throw IOException("Gemini devolvió texto vacío")
        return text
    }

    private fun logUsage(root: JSONObject, model: String) {
        val usage = root.optJSONObject("usageMetadata") ?: return
        android.util.Log.d(
            "MnemosyneLlm",
            "Gemini[$model] prompt=${usage.optInt("promptTokenCount")} " +
                "candidates=${usage.optInt("candidatesTokenCount")} " +
                "thoughts=${usage.optInt("thoughtsTokenCount")} " +
                "cached=${usage.optInt("cachedContentTokenCount")}",
        )
    }

    private companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        val SAFETY_CATEGORIES = listOf(
            "HARM_CATEGORY_SEXUALLY_EXPLICIT",
            "HARM_CATEGORY_HARASSMENT",
            "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_DANGEROUS_CONTENT",
        )
    }
}
