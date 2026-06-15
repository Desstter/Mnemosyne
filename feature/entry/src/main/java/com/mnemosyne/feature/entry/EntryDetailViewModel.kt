package com.mnemosyne.feature.entry

import android.media.MediaPlayer
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.model.LifeEntryDetails
import com.mnemosyne.core.domain.sync.EnrichmentScheduler
import com.mnemosyne.core.domain.usecase.DeleteLifeEntryUseCase
import com.mnemosyne.core.domain.usecase.GetLifeEntryDetailsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface EntryDetailUiState {
    data object Loading : EntryDetailUiState
    data object NotFound : EntryDetailUiState
    data class Content(val details: LifeEntryDetails) : EntryDetailUiState
}

@HiltViewModel
class EntryDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    getLifeEntryDetails: GetLifeEntryDetailsUseCase,
    private val deleteLifeEntry: DeleteLifeEntryUseCase,
    private val enrichmentScheduler: EnrichmentScheduler,
) : ViewModel() {

    private val entryId: String = checkNotNull(savedStateHandle["entryId"])

    val uiState: StateFlow<EntryDetailUiState> = getLifeEntryDetails(entryId)
        .map { details ->
            if (details == null) EntryDetailUiState.NotFound else EntryDetailUiState.Content(details)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = EntryDetailUiState.Loading,
        )

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    private var player: MediaPlayer? = null

    fun togglePlayback(audioPath: String) {
        if (_isPlaying.value) {
            stopPlayback()
            return
        }
        runCatching {
            val mediaPlayer = MediaPlayer()
            mediaPlayer.setDataSource(audioPath)
            mediaPlayer.setOnCompletionListener { stopPlayback() }
            mediaPlayer.prepare()
            mediaPlayer.start()
            player = mediaPlayer
            _isPlaying.value = true
        }.onFailure {
            stopPlayback()
        }
    }

    private fun stopPlayback() {
        player?.run {
            runCatching { stop() }
            release()
        }
        player = null
        _isPlaying.value = false
    }

    fun delete() {
        viewModelScope.launch {
            deleteLifeEntry(entryId)
            _deleted.value = true
        }
    }

    /**
     * Re-runs the whole enrichment (entities, relationships, events, metrics)
     * replacing the previous derivation — the escape hatch when an entry was
     * processed with the offline heuristic or an older extractor.
     */
    fun reprocess() {
        enrichmentScheduler.schedule(entryId)
    }

    override fun onCleared() {
        stopPlayback()
        super.onCleared()
    }
}
