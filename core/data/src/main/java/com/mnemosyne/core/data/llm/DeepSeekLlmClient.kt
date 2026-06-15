package com.mnemosyne.core.data.llm

import com.mnemosyne.core.domain.ai.LlmClient
import com.mnemosyne.core.domain.ai.LlmProvider
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.LlmSettings
import java.io.IOException
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * DeepSeek over its OpenAI-compatible `chat/completions` endpoint.
 *
 * Per-pass routing (the core of the high-quality setup): the free-prose
 * comprehension/analysis passes ([LlmRequest.reasoning] = true) go to
 * `deepseek-reasoner`, which thinks deeply before answering; the JSON
 * structuring passes stay on `deepseek-chat`, the only tier that honors
 * `response_format: json_object`. We never send `response_format` to the
 * reasoner — it doesn't support it — and the reasoner ignores `temperature`.
 */
@Singleton
class DeepSeekLlmClient @Inject constructor() : LlmClient {

    override val provider: LlmProvider = LlmProvider.DEEPSEEK

    override suspend fun complete(request: LlmRequest, settings: LlmSettings): String =
        withContext(Dispatchers.IO) {
            val model = settings.modelFor(request.reasoning)
            // DeepSeek occasionally returns 200 with empty content in
            // json_object mode, and the API rate-limits in bursts; the shared
            // backoff recovers almost all of those (empty content is surfaced
            // as a non-status IOException, which withRetry also retries).
            LlmHttp.withRetry(attempts = ATTEMPTS, baseDelayMs = RETRY_DELAY_MS) {
                val response = LlmHttp.postJson(
                    endpoint = URL(ENDPOINT),
                    headers = mapOf("Authorization" to "Bearer ${settings.apiKey}"),
                    body = buildBody(request, model),
                )
                parseText(response, model)
            }
        }

    internal fun buildBody(request: LlmRequest, model: String): String = buildString {
        append("{")
        append("\"model\":${LlmHttp.encode(model)},")
        append("\"messages\":[")
        append("{\"role\":\"system\",\"content\":${LlmHttp.encode(request.systemPrompt)}},")
        append("{\"role\":\"user\",\"content\":${LlmHttp.encode(request.userPrompt)}}")
        append("],")
        append("\"temperature\":${request.temperature},")
        append("\"max_tokens\":${request.maxOutputTokens}")
        // json_object mode requires the word "json" somewhere in the prompt;
        // every Mnemosyne prompt that sets jsonOutput includes it. The reasoner
        // doesn't support response_format, so never send it for that tier.
        if (request.jsonOutput && !isReasoner(model)) {
            append(",\"response_format\":{\"type\":\"json_object\"}")
        }
        append("}")
    }

    private fun parseText(response: String, model: String): String {
        val root = JSONObject(response)
        logUsage(root, model)
        val choices = root.optJSONArray("choices")
            ?: throw IOException("DeepSeek no devolvió opciones: ${response.take(200)}")
        if (choices.length() == 0) throw IOException("DeepSeek devolvió una respuesta vacía")
        val choice = choices.getJSONObject(0)
        val message = choice.optJSONObject("message")
        // deepseek-reasoner puts thinking in reasoning_content; the answer is
        // still content, but fall back just in case content arrives empty.
        val text = message?.optString("content").orEmpty()
            .ifBlank { message?.optString("reasoning_content").orEmpty() }
        if (text.isBlank()) {
            // Surfaced as IOException (not LlmHttpException) so the shared retry
            // treats this transient empty-content case as worth another attempt.
            throw IOException(
                "DeepSeek devolvió texto vacío (finish_reason=${choice.optString("finish_reason")}): " +
                    response.take(300),
            )
        }
        return text
    }

    /** Cost/latency telemetry, including cache hits (10× cheaper on DeepSeek). */
    private fun logUsage(root: JSONObject, model: String) {
        val usage = root.optJSONObject("usage") ?: return
        android.util.Log.d(
            "MnemosyneLlm",
            "DeepSeek[$model] prompt=${usage.optInt("prompt_tokens")} " +
                "completion=${usage.optInt("completion_tokens")} " +
                "cacheHit=${usage.optInt("prompt_cache_hit_tokens")} " +
                "cacheMiss=${usage.optInt("prompt_cache_miss_tokens")}",
        )
    }

    private fun isReasoner(model: String): Boolean =
        model.lowercase(Locale.ROOT).contains("reasoner")

    private companion object {
        const val ENDPOINT = "https://api.deepseek.com/chat/completions"
        const val ATTEMPTS = 3
        const val RETRY_DELAY_MS = 1_500L
    }
}
