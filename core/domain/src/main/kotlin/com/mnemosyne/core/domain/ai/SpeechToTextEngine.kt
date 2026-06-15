package com.mnemosyne.core.domain.ai

import kotlinx.coroutines.flow.Flow

/**
 * Speech-to-text contract. Fase 5 ships a cloud Whisper implementation
 * (opt-in, user's own API key); the contract stays provider-agnostic.
 */
interface SpeechToTextEngine {
    /** Returns null when the engine cannot transcribe (e.g. disabled or unconfigured). */
    suspend fun transcribe(audioFilePath: String, languageHint: String? = null): TranscriptionResult?
}

data class TranscriptionResult(
    val text: String,
    val language: String? = null,
    val confidence: Float,
    val engine: String,
)

/**
 * Whisper-compatible transcription providers. DeepSeek has no audio API, so
 * transcription needs its own provider and key, configured separately from
 * the chat/extraction LLM.
 */
enum class SttProvider(val defaultModel: String) {
    GROQ("whisper-large-v3"),
    OPENAI("whisper-1"),
}

data class SttSettings(
    val enabled: Boolean = false,
    val provider: SttProvider = SttProvider.GROQ,
    /** Blank falls back to the provider's default model. */
    val model: String = "",
    /** Stored encrypted at rest (Keystore); plain only in memory. */
    val apiKey: String = "",
) {
    val effectiveModel: String get() = model.ifBlank { provider.defaultModel }

    /** True when audio may actually be sent for transcription. */
    val isUsable: Boolean get() = enabled && apiKey.isNotBlank()
}

interface SttSettingsRepository {
    val settings: Flow<SttSettings>

    suspend fun setEnabled(enabled: Boolean)

    suspend fun saveConfiguration(provider: SttProvider, model: String, apiKey: String)
}
