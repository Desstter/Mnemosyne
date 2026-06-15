package com.mnemosyne.feature.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.media.AudioRecorder
import com.mnemosyne.core.domain.usecase.CreateAudioEntryUseCase
import com.mnemosyne.core.domain.usecase.CreateCheckInUseCase
import com.mnemosyne.core.domain.usecase.CreateTextEntryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CaptureUiState(
    val isRecording: Boolean = false,
    val recordingSeconds: Int = 0,
    val isSaving: Boolean = false,
    val message: String? = null,
    val noteText: String = "",
    val isDictating: Boolean = false,
    val dictationAvailable: Boolean = true,
)

@HiltViewModel
class CaptureViewModel @Inject constructor(
    private val audioRecorder: AudioRecorder,
    private val createAudioEntry: CreateAudioEntryUseCase,
    private val createTextEntry: CreateTextEntryUseCase,
    private val createCheckIn: CreateCheckInUseCase,
    private val dictationController: DictationController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CaptureUiState(dictationAvailable = dictationController.isAvailable),
    )
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private var ticker: Job? = null

    /** Note content already confirmed when a dictation segment starts. */
    private var dictationBase: String = ""

    fun startRecording() {
        if (_uiState.value.isRecording) return
        runCatching { audioRecorder.start() }
            .onSuccess {
                _uiState.update { it.copy(isRecording = true, recordingSeconds = 0) }
                ticker = viewModelScope.launch {
                    while (true) {
                        delay(1_000)
                        _uiState.update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
                    }
                }
            }
            .onFailure { error ->
                _uiState.update { it.copy(message = "No se pudo iniciar la grabación: ${error.message}") }
            }
    }

    fun stopAndSaveRecording() {
        if (!_uiState.value.isRecording) return
        stopTicker()
        viewModelScope.launch {
            _uiState.update { it.copy(isRecording = false, isSaving = true) }
            runCatching {
                val audio = audioRecorder.stop()
                createAudioEntry(audio, _uiState.value.noteText.trim().takeIf { it.isNotBlank() })
            }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            recordingSeconds = 0,
                            noteText = "",
                            message = "Experiencia guardada",
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isSaving = false, message = "Error al guardar: ${error.message}")
                    }
                }
        }
    }

    fun cancelRecording() {
        if (!_uiState.value.isRecording) return
        stopTicker()
        runCatching { audioRecorder.cancel() }
        _uiState.update { it.copy(isRecording = false, recordingSeconds = 0, message = "Grabación descartada") }
    }

    fun saveText() {
        val text = _uiState.value.noteText
        if (text.isBlank()) return
        if (_uiState.value.isDictating) dictationController.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, isDictating = false) }
            runCatching { createTextEntry(text.trim()) }
                .onSuccess {
                    _uiState.update {
                        it.copy(isSaving = false, noteText = "", message = "Experiencia guardada")
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSaving = false, message = "Error al guardar: ${error.message}") }
                }
        }
    }

    fun saveCheckIn(mood: String, valence: Float, energy: Int) {
        viewModelScope.launch {
            runCatching { createCheckIn(mood, valence, energy) }
                .onSuccess { _uiState.update { it.copy(message = "Check-in registrado: $mood") } }
                .onFailure { error ->
                    _uiState.update { it.copy(message = "Error al guardar: ${error.message}") }
                }
        }
    }

    fun onNoteChange(text: String) {
        _uiState.update { it.copy(noteText = text) }
    }

    /**
     * Continuous dictation: speech becomes text appended to the note field.
     * Each confirmed segment is folded into [dictationBase]; listening keeps
     * going through pauses until [stopDictation].
     */
    fun startDictation() {
        val state = _uiState.value
        if (state.isDictating || state.isRecording) return
        dictationBase = state.noteText.let { if (it.isBlank()) "" else it.trimEnd() + " " }
        _uiState.update { it.copy(isDictating = true) }
        viewModelScope.launch {
            dictationController.start(
                onPartial = { partial ->
                    _uiState.update { it.copy(noteText = dictationBase + partial) }
                },
                onSegment = { segment ->
                    dictationBase = "$dictationBase$segment "
                    _uiState.update { it.copy(noteText = dictationBase) }
                },
                onDone = {
                    _uiState.update {
                        it.copy(isDictating = false, noteText = dictationBase.trimEnd())
                    }
                },
                onError = { message ->
                    _uiState.update {
                        it.copy(isDictating = false, noteText = dictationBase.trimEnd(), message = message)
                    }
                },
            )
        }
    }

    fun stopDictation() {
        if (!_uiState.value.isDictating) return
        dictationController.finish()
    }

    fun onMicPermissionDenied() {
        _uiState.update {
            it.copy(message = "Sin permiso de micrófono no se puede grabar. Actívalo en Ajustes del sistema.")
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    override fun onCleared() {
        if (_uiState.value.isRecording) {
            runCatching { audioRecorder.cancel() }
        }
        runCatching { dictationController.cancel() }
        super.onCleared()
    }
}
