package com.mnemosyne.core.data.stt

import com.mnemosyne.core.data.llm.LlmHttp
import com.mnemosyne.core.domain.ai.SpeechToTextEngine
import com.mnemosyne.core.domain.ai.SttProvider
import com.mnemosyne.core.domain.ai.SttSettingsRepository
import com.mnemosyne.core.domain.ai.TranscriptionResult
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.repository.EntityRepository
import java.io.File
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Cloud Whisper transcription over the user's own key (opt-in, like every
 * network feature). Groq and OpenAI share the OpenAI `audio/transcriptions`
 * shape, so one client covers both. Returns null when the feature is
 * disabled, unconfigured or the file is unusable (the audio stays pending for
 * a later retry); network/provider failures throw so the enrichment worker's
 * retry policy can handle them.
 */
@Singleton
class WhisperSpeechToTextEngine @Inject constructor(
    private val settingsRepository: SttSettingsRepository,
    private val entityRepository: EntityRepository,
) : SpeechToTextEngine {

    override suspend fun transcribe(
        audioFilePath: String,
        languageHint: String?,
    ): TranscriptionResult? {
        val settings = settingsRepository.settings.first()
        if (!settings.isUsable) return null
        val file = File(audioFilePath.removePrefix("file://"))
        if (!file.exists() || file.length() == 0L || file.length() > MAX_FILE_BYTES) return null

        val vocabularyHint = buildVocabularyHint()

        return withContext(Dispatchers.IO) {
            val fields = buildMap {
                put("model", settings.effectiveModel)
                put("response_format", "json")
                val language = (languageHint ?: Locale.getDefault().language).take(2)
                if (language.isNotBlank()) put("language", language)
                // Bias Whisper toward the proper nouns already in the graph, so
                // "Madeline"/"Yumbo" transcribe correctly instead of spawning
                // duplicate misspelled nodes downstream.
                if (vocabularyHint.isNotBlank()) put("prompt", vocabularyHint)
            }
            val response = LlmHttp.postMultipart(
                endpoint = URL(endpointFor(settings.provider)),
                headers = mapOf("Authorization" to "Bearer ${settings.apiKey}"),
                fields = fields,
                fileFieldName = "file",
                fileName = file.name,
                fileMimeType = mimeTypeFor(file.extension),
                fileBytes = file.readBytes(),
            )
            val text = JSONObject(response).optString("text").trim()
            if (text.isEmpty()) {
                null
            } else {
                TranscriptionResult(
                    text = text,
                    language = fields["language"],
                    confidence = 0.9f,
                    engine = "whisper-${settings.provider.name.lowercase(Locale.ROOT)}",
                )
            }
        }
    }

    /**
     * The most-mentioned people and places, as a short hint Whisper uses to
     * spell proper nouns it would otherwise guess. Kept under Whisper's prompt
     * budget (it only reads the tail), and empty when the graph has none.
     */
    private suspend fun buildVocabularyHint(): String {
        val names = runCatching {
            entityRepository.getAll()
                .asSequence()
                .filterNot { it.isArchived }
                .filter { it.type == EntityType.PERSON || it.type == EntityType.LOCATION }
                .filterNot { it.name.equals("Yo", ignoreCase = true) }
                .sortedByDescending { it.mentionCount }
                .map { it.name }
                .distinct()
                .take(MAX_VOCABULARY_NAMES)
                .toList()
        }.getOrDefault(emptyList())
        if (names.isEmpty()) return ""
        return "Nombres propios que pueden aparecer: ${names.joinToString(", ")}."
    }

    private fun endpointFor(provider: SttProvider): String = when (provider) {
        SttProvider.GROQ -> "https://api.groq.com/openai/v1/audio/transcriptions"
        SttProvider.OPENAI -> "https://api.openai.com/v1/audio/transcriptions"
    }

    private fun mimeTypeFor(extension: String): String = when (extension.lowercase(Locale.ROOT)) {
        "m4a", "mp4", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "3gp", "amr" -> "audio/3gpp"
        else -> "application/octet-stream"
    }

    private companion object {
        /** Whisper endpoints cap uploads at ~25 MB. */
        const val MAX_FILE_BYTES = 25L * 1024 * 1024

        /** Whisper only reads the prompt's tail (~224 tokens); keep the hint short. */
        const val MAX_VOCABULARY_NAMES = 40
    }
}
