package com.mnemosyne.feature.capture

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mnemosyne.core.domain.ai.LlmSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Continuous dictation over the platform [SpeechRecognizer]. The system API
 * closes a session at the first pause, so this controller chains sessions:
 * each final result becomes a confirmed segment and listening restarts
 * immediately, until the user explicitly stops (or too many empty sessions in
 * a row suggest the mic went dead).
 *
 * Engine choice: when the user already opted into cloud AI (their words go to
 * an LLM provider anyway) the better online engine is used directly; otherwise
 * the first attempt prefers on-device recognition and only falls back to the
 * online engine when the offline pack for the language is missing.
 * All methods must run on the main thread.
 */
class DictationController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val llmSettingsRepository: LlmSettingsRepository,
) {

    private var recognizer: SpeechRecognizer? = null
    private var session: Session? = null

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    private class Session(
        val onPartial: (String) -> Unit,
        val onSegment: (String) -> Unit,
        val onDone: () -> Unit,
        val onError: (String) -> Unit,
        var preferOffline: Boolean,
        var finishing: Boolean = false,
        var emptyRestarts: Int = 0,
    )

    suspend fun start(
        onPartial: (String) -> Unit,
        onSegment: (String) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        cancel()
        val cloudEnabled = runCatching { llmSettingsRepository.settings.first().isUsable }
            .getOrDefault(false)
        session = Session(
            onPartial = onPartial,
            onSegment = onSegment,
            onDone = onDone,
            onError = onError,
            preferOffline = !cloudEnabled,
        )
        listen()
    }

    private fun listen() {
        val session = session ?: return
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        this.recognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults.firstResult()?.let(session.onPartial)
            }

            override fun onResults(results: Bundle?) {
                val text = results.firstResult().orEmpty().trim()
                if (text.isNotEmpty()) {
                    session.emptyRestarts = 0
                    session.onSegment(text)
                }
                continueOrFinish(session, gotSpeech = text.isNotEmpty())
            }

            override fun onError(error: Int) {
                when {
                    // Pauses and silences are part of dictating a diary, not errors.
                    error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        continueOrFinish(session, gotSpeech = false)
                    }
                    // No offline pack for this language: retry with the online engine.
                    session.preferOffline && error.isLanguageError() -> {
                        session.preferOffline = false
                        destroyRecognizer()
                        listen()
                    }
                    else -> {
                        stop()
                        session.onError(messageFor(error))
                    }
                }
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                // Tolerate thinking pauses; some engines honor these, others ignore them
                // (the restart loop covers those).
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                    COMPLETE_SILENCE_MS,
                )
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    COMPLETE_SILENCE_MS,
                )
                if (session.preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            },
        )
    }

    private fun continueOrFinish(session: Session, gotSpeech: Boolean) {
        if (!gotSpeech) session.emptyRestarts++
        val exhausted = session.emptyRestarts >= MAX_EMPTY_RESTARTS
        if (session.finishing || exhausted) {
            stop()
            session.onDone()
        } else {
            destroyRecognizer()
            listen()
        }
    }

    /** Asks for the final result of the current segment and ends the dictation. */
    fun finish() {
        session?.finishing = true
        val recognizer = recognizer
        if (recognizer != null) {
            recognizer.stopListening()
        } else {
            session?.onDone()
            stop()
        }
    }

    /** Aborts without producing a result. */
    fun cancel() {
        recognizer?.cancel()
        stop()
    }

    private fun stop() {
        destroyRecognizer()
        session = null
    }

    private fun destroyRecognizer() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun Bundle?.firstResult(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun Int.isLanguageError(): Boolean =
        this == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
            this == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

    private fun messageFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Error de audio al dictar"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta el permiso de micrófono"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El reconocedor está ocupado"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        -> "Tu idioma (${Locale.getDefault().displayLanguage}) no está disponible para dictado. " +
            "Instala el paquete de voz en Ajustes del sistema → Administración general → " +
            "Idioma y entrada → Reconocimiento de voz, o conéctate a internet."
        else -> "No se pudo completar el dictado"
    }

    private companion object {
        const val COMPLETE_SILENCE_MS = 4_000L

        /** ~10 consecutive silent sessions ≈ a couple of minutes without a word. */
        const val MAX_EMPTY_RESTARTS = 10
    }
}
