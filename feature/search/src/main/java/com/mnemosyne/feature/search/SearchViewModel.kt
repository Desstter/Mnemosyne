package com.mnemosyne.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.SearchQuery
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.domain.usecase.SearchEntriesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val selectedTypes: Set<EntityType> = emptySet(),
    val results: List<TimelineEntry> = emptyList(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchEntries: SearchEntriesUseCase,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selectedTypes = MutableStateFlow<Set<EntityType>>(emptySet())
    private val searchState = MutableStateFlow(SearchUiState())

    val uiState: StateFlow<SearchUiState> = combine(
        query,
        selectedTypes,
        searchState,
    ) { text, types, state ->
        state.copy(query = text, selectedTypes = types)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
    )

    init {
        viewModelScope.launch {
            combine(query, selectedTypes) { text, types -> text to types }
                .debounce(300)
                .distinctUntilChanged()
                .collect { (text, types) ->
                    if (text.isBlank() && types.isEmpty()) {
                        searchState.update {
                            it.copy(results = emptyList(), isSearching = false, hasSearched = false)
                        }
                    } else {
                        searchState.update { it.copy(isSearching = true) }
                        val found = runCatching {
                            searchEntries(SearchQuery(text = text, types = types))
                        }.getOrDefault(emptyList())
                        searchState.update {
                            it.copy(results = found, isSearching = false, hasSearched = true)
                        }
                    }
                }
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun toggleType(type: EntityType) {
        selectedTypes.update { current ->
            if (type in current) current - type else current + type
        }
    }
}
