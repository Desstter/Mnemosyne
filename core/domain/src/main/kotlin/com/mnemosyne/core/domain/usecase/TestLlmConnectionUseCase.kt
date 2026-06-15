package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.ai.LlmClient
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.ai.LlmSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Round-trip "ping" against the configured LLM provider so the user can
 * verify provider, model and API key from settings before relying on them.
 */
class TestLlmConnectionUseCase @Inject constructor(
    private val settingsRepository: LlmSettingsRepository,
    private val clients: Set<@JvmSuppressWildcards LlmClient>,
) {

    /** Returns the provider's reply. Throws with a readable message on failure. */
    suspend operator fun invoke(): String {
        val settings = settingsRepository.settings.first()
        check(settings.enabled) { "La IA en la nube está desactivada" }
        check(settings.apiKey.isNotBlank()) { "Configura una API key primero" }
        val client = clients.firstOrNull { it.provider == settings.provider }
            ?: error("No hay cliente para ${settings.provider}")
        return client.complete(
            LlmRequest(
                systemPrompt = "Eres un verificador de conectividad. Responde con una sola palabra.",
                userPrompt = "Responde exactamente: ok",
                jsonOutput = false,
                maxOutputTokens = 64,
            ),
            settings,
        ).trim().ifBlank { "(respuesta vacía)" }
    }
}
