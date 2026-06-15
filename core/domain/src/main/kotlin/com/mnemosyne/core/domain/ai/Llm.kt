package com.mnemosyne.core.domain.ai

import kotlinx.coroutines.flow.Flow

/**
 * Opt-in access to a frontier LLM over the user's own API key. Disabled by
 * default: Mnemosyne is local-first and only ever sends text to a provider
 * when the user explicitly enables it. Every engine that uses the LLM keeps
 * its deterministic v1 heuristic as fallback, so a timeout, rate-limit or
 * missing key degrades quality but never breaks capture.
 */
/**
 * Each provider exposes two tiers: a fast model that supports strict JSON
 * output (used for the structuring passes) and a deep-reasoning model (used for
 * the free-prose comprehension/analysis passes). On DeepSeek these map to
 * `deepseek-chat` and `deepseek-reasoner`; the two-pass architecture sends each
 * step to the right one. The reasoning model is derived from the provider, not
 * user-configured: the user only pins the fast model when they want a specific
 * one.
 */
enum class LlmProvider(val defaultModel: String, val reasoningModel: String) {
    GEMINI("gemini-2.5-flash", "gemini-2.5-pro"),
    DEEPSEEK("deepseek-v4-flash", "deepseek-v4-flash"),
}

data class LlmSettings(
    val enabled: Boolean = false,
    val provider: LlmProvider = LlmProvider.GEMINI,
    /** Blank falls back to the provider's default (fast) model. */
    val model: String = "",
    /** Stored encrypted at rest (Keystore); plain only in memory. */
    val apiKey: String = "",
) {
    val effectiveModel: String get() = model.ifBlank { provider.defaultModel }

    /**
     * Resolves the model id for a call given whether it needs deep reasoning.
     * Reasoning calls always use the provider's reasoning model; structuring
     * calls honor the user's pinned model (or the provider default). This is
     * the core of the per-pass routing: prose reasoning on the reasoner, strict
     * JSON on the fast model that actually supports `response_format`.
     */
    fun modelFor(reasoning: Boolean): String =
        if (reasoning) provider.reasoningModel else effectiveModel

    /** True when cloud AI may actually be called. */
    val isUsable: Boolean get() = enabled && apiKey.isNotBlank()
}

interface LlmSettingsRepository {
    val settings: Flow<LlmSettings>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun saveConfiguration(provider: LlmProvider, model: String, apiKey: String)
}

data class LlmRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val temperature: Float = 0.2f,
    /**
     * Generous by default: a truncated completion costs a whole retry, and
     * comprehension/insights regularly emit several KB of JSON.
     */
    val maxOutputTokens: Int = 4096,
    /** Ask the provider for a strict JSON document instead of prose. */
    val jsonOutput: Boolean = true,
    /**
     * When true the call is routed to the provider's deep-reasoning model
     * (e.g. `deepseek-reasoner`) instead of the fast one. Reserved for the
     * free-prose comprehension/analysis passes, where coreference, causality
     * and separating the lived from the imagined pay off; the JSON structuring
     * passes stay on the fast model, which is the only one that honors
     * `response_format` reliably. Reasoning models ignore [temperature].
     */
    val reasoning: Boolean = false,
)

/**
 * Stateless prompt → completion against one provider, mirroring
 * [com.mnemosyne.core.domain.sync.GraphSyncClient]: settings travel with the
 * call and the client holds no credentials. Throws on failure; callers decide
 * how to degrade.
 */
interface LlmClient {
    val provider: LlmProvider

    suspend fun complete(request: LlmRequest, settings: LlmSettings): String
}
