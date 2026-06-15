package com.mnemosyne.core.data.llm

import com.mnemosyne.core.domain.ai.LlmClient
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.LlmSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Single doorway from the AI engines to the cloud: resolves the configured
 * provider and enforces the opt-in. Returns null when cloud AI is disabled or
 * unconfigured (callers fall back to their heuristic) and lets provider
 * errors propagate so callers can degrade explicitly.
 *
 * A global concurrency cap protects the provider during bursts — above all a
 * full graph rebuild, which fans out one call per entry. Combined with each
 * client's per-call backoff, it keeps the whole app from hammering the API
 * into rate limits.
 */
@Singleton
class LlmGateway @Inject constructor(
    private val settingsRepository: LlmSettingsRepository,
    private val clients: Set<@JvmSuppressWildcards LlmClient>,
) {

    private val concurrency = Semaphore(MAX_CONCURRENT_CALLS)

    /** Null ⇒ cloud AI unavailable by configuration; never null on success. */
    suspend fun complete(request: LlmRequest): String? {
        val settings = settingsRepository.settings.first()
        if (!settings.isUsable) return null
        val client = clients.firstOrNull { it.provider == settings.provider } ?: return null
        return concurrency.withPermit { client.complete(request, settings) }
    }

    private companion object {
        const val MAX_CONCURRENT_CALLS = 3
    }
}
