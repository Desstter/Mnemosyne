package com.mnemosyne.feature.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.model.GraphNode
import com.mnemosyne.core.domain.model.GraphSnapshot
import com.mnemosyne.core.domain.usecase.GetGraphUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** Temporal views over the graph: only what life touched in the period. */
enum class GraphTimeWindow(val label: String, val durationMillis: Long?) {
    ALL("Todo", null),
    YEAR("Año", 365L * MILLIS_PER_DAY),
    MONTH("Mes", 30L * MILLIS_PER_DAY),
    WEEK("Semana", 7L * MILLIS_PER_DAY),
}

private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

/** One step of the layered exploration path: Yo → Marilyn → alegría. */
data class GraphCrumb(
    /** Null is the user root. */
    val entityId: String?,
    val label: String,
)

/** How many node labels the canvas draws. */
enum class GraphLabelMode(val label: String) {
    IMPORTANT("Clave"),
    ALL("Todas"),
    NONE("Ninguna"),
}

/** What node fill colour encodes: the entity type, or how recent it is. */
enum class GraphColorMode(val label: String) {
    TYPE("Tipo"),
    TIME("Tiempo"),
}

sealed interface GraphUiState {
    data object Loading : GraphUiState
    data class Content(
        val snapshot: GraphSnapshot,
        /** Entity types present in the unfiltered neighborhood, for the filter chips. */
        val availableTypes: List<String>,
    ) : GraphUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GraphViewModel @Inject constructor(
    getGraph: GetGraphUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private val _breadcrumbs = MutableStateFlow(listOf(ROOT_CRUMB))
    val breadcrumbs: StateFlow<List<GraphCrumb>> = _breadcrumbs.asStateFlow()

    private val _window = MutableStateFlow(GraphTimeWindow.ALL)
    val window: StateFlow<GraphTimeWindow> = _window.asStateFlow()

    private val _hiddenTypes = MutableStateFlow<Set<String>>(emptySet())
    val hiddenTypes: StateFlow<Set<String>> = _hiddenTypes.asStateFlow()

    // --- Personalisation & selection (pure render state; never reshapes data) ---

    /** Currently selected node id; drives the neighbourhood highlight on the canvas. */
    private val _selectedNodeId = MutableStateFlow<String?>(null)
    val selectedNodeId: StateFlow<String?> = _selectedNodeId.asStateFlow()

    /**
     * Node whose detail sheet is open. Kept separate from [selectedNodeId] so
     * dismissing the card leaves the ego-network highlight on the canvas: the
     * user can read the connections without the sheet covering them.
     */
    private val _detailNodeId = MutableStateFlow<String?>(null)
    val detailNodeId: StateFlow<String?> = _detailNodeId.asStateFlow()

    private val _labelMode = MutableStateFlow(GraphLabelMode.IMPORTANT)
    val labelMode: StateFlow<GraphLabelMode> = _labelMode.asStateFlow()

    private val _colorMode = MutableStateFlow(GraphColorMode.TYPE)
    val colorMode: StateFlow<GraphColorMode> = _colorMode.asStateFlow()

    /** When true the force simulation is frozen for static inspection. */
    private val _physicsFrozen = MutableStateFlow(false)
    val physicsFrozen: StateFlow<Boolean> = _physicsFrozen.asStateFlow()

    /** Layout density multiplier (0.4 packed .. 1.8 airy); 1 = default spacing. */
    private val _density = MutableStateFlow(1f)
    val density: StateFlow<Float> = _density.asStateFlow()

    /** Free-text node search; the screen offers matches to focus. */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val uiState: StateFlow<GraphUiState> =
        combine(_breadcrumbs, _window) { crumbs, window -> crumbs.last().entityId to window }
            .flatMapLatest { (centerId, window) ->
                val since = window.durationMillis?.let { timeProvider.nowMillis() - it }
                getGraph.observe(centerId, since)
            }
            .combine(_hiddenTypes) { snapshot, hidden ->
                GraphUiState.Content(
                    snapshot = applyTypeFilter(snapshot, hidden),
                    availableTypes = snapshot.nodes.map { it.type }
                        .filter { it != "user" }
                        .distinct()
                        .sorted(),
                ) as GraphUiState
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = GraphUiState.Loading,
            )

    /** Dives one layer deeper, recentering the graph on the tapped node. */
    fun explore(node: GraphNode) {
        val entityId = node.entityId ?: return
        if (_breadcrumbs.value.last().entityId == entityId) return
        _breadcrumbs.value += GraphCrumb(entityId, node.label)
        clearSelection()
    }

    /** Jumps back to a previous step of the exploration path. */
    fun jumpTo(crumbIndex: Int) {
        _breadcrumbs.value = _breadcrumbs.value.take(crumbIndex + 1).ifEmpty { listOf(ROOT_CRUMB) }
        clearSelection()
    }

    fun setWindow(window: GraphTimeWindow) {
        _window.value = window
        clearSelection()
    }

    fun toggleType(type: String) {
        _hiddenTypes.value =
            if (type in _hiddenTypes.value) _hiddenTypes.value - type else _hiddenTypes.value + type
        clearSelection()
    }

    /** Selects a node (first tap): highlights its ego-network and opens detail. */
    fun selectNode(nodeId: String) {
        _selectedNodeId.value = nodeId
        _detailNodeId.value = nodeId
    }

    /** Closes the detail card but keeps the ego-network highlight on the canvas. */
    fun dismissDetail() {
        _detailNodeId.value = null
    }

    /** Clears both the highlight and the card (e.g. tapping empty space). */
    fun clearSelection() {
        _selectedNodeId.value = null
        _detailNodeId.value = null
    }

    fun setLabelMode(mode: GraphLabelMode) {
        _labelMode.value = mode
    }

    fun setColorMode(mode: GraphColorMode) {
        _colorMode.value = mode
    }

    fun togglePhysicsFrozen() {
        _physicsFrozen.value = !_physicsFrozen.value
    }

    fun setDensity(value: Float) {
        _density.value = value.coerceIn(0.4f, 1.8f)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /** Hides the chosen layers; the center and the user root always survive. */
    private fun applyTypeFilter(snapshot: GraphSnapshot, hidden: Set<String>): GraphSnapshot {
        if (hidden.isEmpty()) return snapshot
        val nodes = snapshot.nodes.filter {
            it.type == "user" || it.id == snapshot.centerNodeId || it.type !in hidden
        }
        val nodeIds = nodes.map { it.id }.toSet()
        return snapshot.copy(
            nodes = nodes,
            edges = snapshot.edges.filter { it.sourceNodeId in nodeIds && it.targetNodeId in nodeIds },
        )
    }

    private companion object {
        val ROOT_CRUMB = GraphCrumb(entityId = null, label = "Yo")
    }
}
