package com.mnemosyne.feature.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.usecase.ObserveTimelineUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface TimelineUiState {
    data object Loading : TimelineUiState
    data class Content(val entries: List<TimelineEntry>) : TimelineUiState
}

@HiltViewModel
class TimelineViewModel @Inject constructor(
    observeTimeline: ObserveTimelineUseCase,
) : ViewModel() {

    val uiState: StateFlow<TimelineUiState> = observeTimeline()
        .map<List<TimelineEntry>, TimelineUiState> { TimelineUiState.Content(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TimelineUiState.Loading,
        )
}
