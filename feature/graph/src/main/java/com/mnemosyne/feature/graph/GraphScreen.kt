package com.mnemosyne.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.EmptyState
import com.mnemosyne.core.designsystem.component.LoadingState
import com.mnemosyne.core.domain.model.GraphNode
import com.mnemosyne.core.domain.model.GraphSnapshot
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/**
 * Living map of the user's life: a force-directed graph centred on the user (or
 * any entity). The physics engine ([ForceSimulation]) untangles the web so
 * connected entities cluster and unrelated ones drift apart. Tap a node to
 * select it (highlighting its ego-network and opening a detail sheet); tap again
 * to dive a layer deeper. Drag nodes to rearrange, pinch to zoom, and use the
 * controls to freeze the layout, change density, relabel, or recolour by time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    viewModel: GraphViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val breadcrumbs by viewModel.breadcrumbs.collectAsStateWithLifecycle()
    val window by viewModel.window.collectAsStateWithLifecycle()
    val hiddenTypes by viewModel.hiddenTypes.collectAsStateWithLifecycle()
    val selectedNodeId by viewModel.selectedNodeId.collectAsStateWithLifecycle()
    val detailNodeId by viewModel.detailNodeId.collectAsStateWithLifecycle()
    val labelMode by viewModel.labelMode.collectAsStateWithLifecycle()
    val colorMode by viewModel.colorMode.collectAsStateWithLifecycle()
    val frozen by viewModel.physicsFrozen.collectAsStateWithLifecycle()
    val density by viewModel.density.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    var searchOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var recenterSignal by remember { mutableIntStateOf(0) }
    var focusTarget by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Grafo de vida") },
                actions = {
                    BarIcon(Icons.Filled.Search, "Buscar", active = searchOpen) { searchOpen = !searchOpen }
                    BarIcon(Icons.Filled.Tune, "Ajustes de vista", active = settingsOpen) {
                        settingsOpen = true
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            TimeWindowSelector(selected = window, onSelect = viewModel::setWindow)
            if (breadcrumbs.size > 1) {
                BreadcrumbBar(breadcrumbs = breadcrumbs, onJumpTo = viewModel::jumpTo)
            }
            when (val state = uiState) {
                is GraphUiState.Loading -> LoadingState(modifier = Modifier.fillMaxSize())
                is GraphUiState.Content -> {
                    if (searchOpen) {
                        SearchPanel(
                            query = searchQuery,
                            nodes = state.snapshot.nodes,
                            onQueryChange = viewModel::setSearchQuery,
                            onPick = { node ->
                                viewModel.selectNode(node.id)
                                focusTarget = node.id
                                searchOpen = false
                                viewModel.setSearchQuery("")
                            },
                        )
                    }
                    TypeFilterRow(
                        types = state.availableTypes,
                        hiddenTypes = hiddenTypes,
                        onToggle = viewModel::toggleType,
                    )
                    if (state.snapshot.nodes.isEmpty()) {
                        EmptyState(
                            title = "Tu grafo está vacío",
                            message = "A medida que registres experiencias, las personas, lugares y " +
                                "emociones de tu vida aparecerán conectadas aquí." +
                                if (window != GraphTimeWindow.ALL) {
                                    "\n\nPrueba a ampliar el periodo de tiempo."
                                } else {
                                    ""
                                },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            GraphCanvas(
                                snapshot = state.snapshot,
                                selectedNodeId = selectedNodeId,
                                colorMode = colorMode,
                                labelMode = labelMode,
                                density = density,
                                frozen = frozen,
                                recenterSignal = recenterSignal,
                                focusTarget = focusTarget,
                                onFocusHandled = { focusTarget = null },
                                onSelect = { viewModel.selectNode(it.id) },
                                onDive = viewModel::explore,
                                onTapEmpty = viewModel::clearSelection,
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                            )
                            Legend(
                                types = state.availableTypes,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp),
                            )
                            FilledTonalButton(
                                onClick = { recenterSignal++ },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CenterFocusStrong,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text("Centrar")
                            }
                        }
                    }

                    val detailNode = detailNodeId
                        ?.let { id -> state.snapshot.nodes.firstOrNull { it.id == id } }
                    if (detailNode != null) {
                        NodeDetailSheet(
                            node = detailNode,
                            snapshot = state.snapshot,
                            onDismiss = viewModel::dismissDetail,
                            onDive = viewModel::explore,
                        )
                    }
                }
            }
        }
    }

    if (settingsOpen) {
        GraphSettingsSheet(
            frozen = frozen,
            colorMode = colorMode,
            labelMode = labelMode,
            density = density,
            onToggleAnimation = viewModel::togglePhysicsFrozen,
            onColorMode = viewModel::setColorMode,
            onLabelMode = viewModel::setLabelMode,
            onDensity = viewModel::setDensity,
            onDismiss = { settingsOpen = false },
        )
    }
}

@Composable
private fun BarIcon(icon: ImageVector, description: String, active: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Small colour swatch standing in for an entity type in lists and the legend. */
@Composable
private fun TypeDot(type: String) {
    Box(modifier = Modifier.size(10.dp).background(nodeColor(type), CircleShape))
}

@Composable
private fun TimeWindowSelector(
    selected: GraphTimeWindow,
    onSelect: (GraphTimeWindow) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        GraphTimeWindow.entries.forEach { window ->
            FilterChip(
                selected = window == selected,
                onClick = { onSelect(window) },
                label = { Text(window.label) },
            )
        }
    }
}

/**
 * View settings, gathered behind a single labelled "Ajustes" entry so the canvas
 * controls read as plain words instead of cryptic toolbar glyphs. Every option
 * spells out what it does and its current value.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GraphSettingsSheet(
    frozen: Boolean,
    colorMode: GraphColorMode,
    labelMode: GraphLabelMode,
    density: Float,
    onToggleAnimation: () -> Unit,
    onColorMode: (GraphColorMode) -> Unit,
    onLabelMode: (GraphLabelMode) -> Unit,
    onDensity: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Ajustes de vista", style = MaterialTheme.typography.titleMedium)

            // Animation: a labelled switch beats a play/pause glyph nobody decodes.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Animación", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (frozen) "Pausada · nodos quietos" else "En movimiento · se reordena sola",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = !frozen, onCheckedChange = { onToggleAnimation() })
            }

            SettingSection(
                title = "Color de los nodos",
                hint = "Cómo se pinta cada círculo",
            ) {
                ChoiceChip("Por tipo", colorMode == GraphColorMode.TYPE) {
                    onColorMode(GraphColorMode.TYPE)
                }
                ChoiceChip("Por antigüedad", colorMode == GraphColorMode.TIME) {
                    onColorMode(GraphColorMode.TIME)
                }
            }

            SettingSection(
                title = "Etiquetas",
                hint = "Cuántos nombres se muestran sobre el grafo",
            ) {
                ChoiceChip("Solo clave", labelMode == GraphLabelMode.IMPORTANT) {
                    onLabelMode(GraphLabelMode.IMPORTANT)
                }
                ChoiceChip("Todas", labelMode == GraphLabelMode.ALL) {
                    onLabelMode(GraphLabelMode.ALL)
                }
                ChoiceChip("Ninguna", labelMode == GraphLabelMode.NONE) {
                    onLabelMode(GraphLabelMode.NONE)
                }
            }

            Column {
                Text("Separación", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Juntos ↔ aireados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = density,
                    onValueChange = onDensity,
                    valueRange = 0.4f..1.8f,
                )
            }
        }
    }
}

@Composable
private fun SettingSection(
    title: String,
    hint: String,
    content: @Composable () -> Unit,
) {
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

@Composable
private fun SearchPanel(
    query: String,
    nodes: List<GraphNode>,
    onQueryChange: (String) -> Unit,
    onPick: (GraphNode) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Buscar nodo…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (query.isNotBlank()) {
            val matches = nodes
                .filter { it.label.contains(query, ignoreCase = true) }
                .sortedByDescending { it.weight }
                .take(6)
            matches.forEach { node ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(node) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TypeDot(node.type)
                    Text(node.label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun BreadcrumbBar(
    breadcrumbs: List<GraphCrumb>,
    onJumpTo: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        breadcrumbs.forEachIndexed { index, crumb ->
            if (index > 0) {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { onJumpTo(index) }) {
                Text(
                    text = crumb.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (index == breadcrumbs.lastIndex) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun TypeFilterRow(
    types: List<String>,
    hiddenTypes: Set<String>,
    onToggle: (String) -> Unit,
) {
    if (types.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        types.forEach { type ->
            val color = nodeColor(type)
            FilterChip(
                selected = type !in hiddenTypes,
                onClick = { onToggle(type) },
                label = { Text(typeLabel(type)) },
                leadingIcon = { Text(text = "●", color = color, fontSize = 10.sp) },
            )
        }
    }
}

@Composable
private fun Legend(types: List<String>, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(8.dp).clickable { expanded = !expanded }) {
            Text(
                text = if (expanded) "Leyenda ▾" else "Leyenda ▸",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (expanded) {
                Spacer(Modifier.height(4.dp))
                types.forEach { type ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 1.dp),
                    ) {
                        TypeDot(type)
                        Text(typeLabel(type), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodeDetailSheet(
    node: GraphNode,
    snapshot: GraphSnapshot,
    onDismiss: () -> Unit,
    onDive: (GraphNode) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val byId = remember(snapshot) { snapshot.nodes.associateBy { it.id } }
    val connections = remember(snapshot, node.id) {
        snapshot.edges.mapNotNull { edge ->
            when (node.id) {
                edge.sourceNodeId -> byId[edge.targetNodeId]?.let { relationLabel(edge.type) to it }
                edge.targetNodeId -> byId[edge.sourceNodeId]?.let { relationLabel(edge.type) to it }
                else -> null
            }
        }.distinctBy { it.first + it.second.id }
    }
    val mentions = node.properties["mentionCount"]?.toIntOrNull()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.size(20.dp).background(nodeColor(node.type), CircleShape))
                Column {
                    Text(node.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        buildString {
                            append(typeLabel(node.type))
                            if (mentions != null) append(" · $mentions menciones")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (node.entityId != null) {
                AssistChip(
                    onClick = { onDive(node) },
                    label = { Text("Explorar aquí") },
                    leadingIcon = {
                        Icon(Icons.Filled.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
            if (connections.isNotEmpty()) {
                Text(
                    "Conexiones (${connections.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                connections.take(20).forEach { (relation, other) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TypeDot(other.type)
                        Text(other.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "· $relation",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            } else {
                Text(
                    "Sin conexiones registradas todavía.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val DOUBLE_TAP_MS = 320L

@Composable
private fun GraphCanvas(
    snapshot: GraphSnapshot,
    selectedNodeId: String?,
    colorMode: GraphColorMode,
    labelMode: GraphLabelMode,
    density: Float,
    frozen: Boolean,
    recenterSignal: Int,
    focusTarget: String?,
    onFocusHandled: () -> Unit,
    onSelect: (GraphNode) -> Unit,
    onDive: (GraphNode) -> Unit,
    onTapEmpty: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurface
    // Opaque label chips: a translucent plate let edges and neighbours bleed
    // through and was the main reason dense areas turned to mush. A solid fill
    // plus a faint outline keeps each name readable however crowded the canvas.
    val labelBackground = MaterialTheme.colorScheme.surface
    val labelBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val edgeLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val ringColor = MaterialTheme.colorScheme.surface
    // Canvas background, used as a "moat" so edges and neighbours don't bleed
    // into a node's fill; plus a faint definition stroke around every node.
    val canvasBackground = MaterialTheme.colorScheme.background
    val nodeOutline = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    // Re-key the camera on the centre, not the whole snapshot: navigating to a
    // new node reframes the view, but a live data refresh, a filter or a window
    // change must not yank the user's zoom/pan back to the origin.
    var scale by remember(snapshot.centerNodeId) { mutableFloatStateOf(1f) }
    var offset by remember(snapshot.centerNodeId) { mutableStateOf(Offset.Zero) }
    // Drives recomposition as the simulation advances each frame.
    var tick by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    // Bumped to wake the parked frame loop after a reheat that no observed
    // state (drag/freeze) already covers — currently only the density change.
    var wakeSignal by remember { mutableIntStateOf(0) }

    // Positions persist across snapshots so window/filter changes don't reshuffle.
    val positionMemory = remember { mutableMapOf<String, Pair<Float, Float>>() }
    val nodesById = remember(snapshot) { snapshot.nodes.associateBy { it.id } }

    // Recency normalisation for the space–time colour mode.
    val (minSeen, maxSeen) = remember(snapshot) {
        val seen = snapshot.nodes.mapNotNull { it.properties["lastSeenAt"]?.toLongOrNull() }
        (seen.minOrNull() ?: 0L) to (seen.maxOrNull() ?: 1L)
    }

    // Adjacency for ego-network highlighting.
    val neighborsOf = remember(snapshot) {
        val map = mutableMapOf<String, MutableSet<String>>()
        snapshot.edges.forEach { e ->
            map.getOrPut(e.sourceNodeId) { mutableSetOf() } += e.targetNodeId
            map.getOrPut(e.targetNodeId) { mutableSetOf() } += e.sourceNodeId
        }
        map
    }

    val sim = remember(snapshot, canvasSize) {
        if (canvasSize.width == 0 || canvasSize.height == 0) {
            null
        } else {
            // Drop remembered positions of nodes that are no longer present so
            // the map can't grow without bound across a long exploration session.
            positionMemory.keys.retainAll(snapshot.nodes.mapTo(HashSet()) { it.id })
            buildSimulation(snapshot, canvasSize, positionMemory, density)
        }
    }

    // Keep params in sync with the density control without rebuilding the layout.
    LaunchedEffect(sim, density) {
        sim?.let {
            it.params = paramsFor(density)
            it.reheat(0.7f)
            wakeSignal++ // nudge the parked loop back to life
        }
    }
    val frozenState = rememberUpdatedState(frozen)
    val draggingState = rememberUpdatedState(dragging)

    // Frame driver: steps the sim while hot or being dragged, then parks — no
    // frame callbacks at all — until an observed change (wake/freeze/drag)
    // re-emits. This is what stops the graph screen from pinning the display
    // pipeline at full frame rate once the layout has settled.
    LaunchedEffect(sim) {
        val s = sim ?: return@LaunchedEffect
        snapshotFlow { Triple(wakeSignal, frozenState.value, draggingState.value) }
            .collectLatest {
                while (!frozenState.value && (!s.isSettled || draggingState.value)) {
                    withFrameNanos { }
                    if (!s.isSettled) {
                        s.step()
                        s.bodies.forEach { body -> positionMemory[body.id] = body.x to body.y }
                    }
                    tick++
                }
            }
    }

    LaunchedEffect(recenterSignal) {
        if (recenterSignal > 0) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(focusTarget) {
        val id = focusTarget ?: return@LaunchedEffect
        val body = sim?.body(id) ?: return@LaunchedEffect
        val c = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
        scale = scale.coerceAtLeast(1.5f)
        offset = (c - Offset(body.x, body.y)) * scale
        onFocusHandled()
    }

    // Highlight set: the selected node plus its direct neighbours.
    val highlightIds = remember(selectedNodeId, snapshot) {
        selectedNodeId?.let { setOf(it) + (neighborsOf[it] ?: emptySet()) }
    }

    Box(
        modifier = modifier
            .onSizeChanged { canvasSize = it }
            .pointerInput(sim) {
                val s = sim ?: return@pointerInput
                var lastTapId: String? = null
                var lastTapAt = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val downContent = c + (down.position - c - offset) / scale
                    val hitId = hitTest(s, downContent)
                    var dragBody = hitId?.let { s.body(it) }
                    if (dragBody != null) {
                        dragBody.pinned = true
                        dragging = true
                    }
                    var moved = 0f
                    var zoomed = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            // Two fingers: pinch-zoom + pan, cancel any node drag.
                            dragBody?.let { if (it.id != s.centerId) it.pinned = false }
                            dragBody = null
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(0.4f, 4.5f)
                            offset += pan
                            zoomed = true
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = pressed.first()
                            val delta = change.positionChange()
                            moved += hypot(delta.x, delta.y)
                            val body = dragBody
                            if (body != null) {
                                body.x += delta.x / scale
                                body.y += delta.y / scale
                                body.vx = 0f
                                body.vy = 0f
                                s.reheat(0.5f)
                                change.consume()
                            } else if (moved > viewConfiguration.touchSlop) {
                                offset += delta
                                change.consume()
                            }
                        }
                    }
                    dragBody?.let { if (it.id != s.centerId) it.pinned = false }
                    dragging = false
                    s.reheat(0.4f)
                    // A near-stationary press is a tap: select, or dive on a quick re-tap.
                    if (!zoomed && moved < viewConfiguration.touchSlop) {
                        val node = hitId?.let { nodesById[it] }
                        if (node == null) {
                            onTapEmpty()
                        } else {
                            val now = System.currentTimeMillis()
                            if (node.id == lastTapId && now - lastTapAt < DOUBLE_TAP_MS) {
                                onDive(node)
                            } else {
                                onSelect(node)
                            }
                            lastTapId = node.id
                            lastTapAt = now
                        }
                    }
                }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        ) {
            tick // observe the frame tick so the canvas redraws as the sim moves
            val s = sim ?: return@Canvas

            fun pos(id: String): Offset? = s.body(id)?.let { Offset(it.x, it.y) }

            // Edges first, under the nodes.
            snapshot.edges.forEach { edge ->
                val start = pos(edge.sourceNodeId) ?: return@forEach
                val end = pos(edge.targetNodeId) ?: return@forEach
                val highlighted = highlightIds?.let {
                    edge.sourceNodeId in it && edge.targetNodeId in it
                } ?: false
                val dimmed = highlightIds != null && !highlighted
                val weight = edge.weight.coerceIn(0f, 1f)
                val dx = end.x - start.x
                val dy = end.y - start.y
                val length = hypot(dx, dy)
                if (length < 1f) return@forEach
                val nx = -dy / length
                val ny = dx / length
                val bend = length * 0.12f
                val ctrl = Offset((start.x + end.x) / 2f + nx * bend, (start.y + end.y) / 2f + ny * bend)
                val path = Path().apply {
                    moveTo(start.x, start.y)
                    quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
                }
                val cStart = nodeColor(nodesById[edge.sourceNodeId]?.type ?: "")
                val cEnd = nodeColor(nodesById[edge.targetNodeId]?.type ?: "")
                val alpha = when {
                    dimmed -> 0.06f
                    highlighted -> 0.92f
                    // Steeper ramp: faint hairlines for weak links so they recede
                    // into the background, bolder strokes for the strong ones.
                    else -> 0.16f + 0.55f * weight
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(cStart.copy(alpha = alpha), cEnd.copy(alpha = alpha)),
                        start = start,
                        end = end,
                    ),
                    style = Stroke(width = (1f + 2.6f * weight)),
                )
                // Arrowhead at the target edge, pointing along the curve tangent.
                val endRadius = (s.body(edge.targetNodeId)?.radius ?: 12f)
                drawArrowhead(end, ctrl, endRadius, cEnd.copy(alpha = (alpha + 0.1f).coerceAtMost(1f)))
                // Relationship label only on the highlighted ego-network, or when zoomed in.
                if ((highlighted || scale >= 1.9f) && labelMode != GraphLabelMode.NONE) {
                    val mid = Offset(
                        0.25f * start.x + 0.5f * ctrl.x + 0.25f * end.x,
                        0.25f * start.y + 0.5f * ctrl.y + 0.25f * end.y,
                    )
                    val rel = textMeasurer.measure(
                        relationLabel(edge.type),
                        style = TextStyle(fontSize = 8.sp, color = edgeLabelColor),
                    )
                    drawText(
                        textLayoutResult = rel,
                        topLeft = Offset(mid.x - rel.size.width / 2f, mid.y - rel.size.height / 2f),
                    )
                }
            }

            // Nodes.
            val drawnLabels = mutableListOf<androidx.compose.ui.geometry.Rect>()
            val orderedForLabels = snapshot.nodes.sortedByDescending { node ->
                var p = node.weight
                if (node.id == s.centerId) p += 100f
                if (highlightIds?.contains(node.id) == true) p += 50f
                p
            }
            snapshot.nodes.forEach { node ->
                val position = pos(node.id) ?: return@forEach
                val isFocus = node.id == s.centerId
                val isSelected = node.id == selectedNodeId
                val dimmed = highlightIds != null && node.id !in highlightIds
                val radius = s.body(node.id)?.radius ?: 12f

                val baseColor = when (colorMode) {
                    GraphColorMode.TYPE -> nodeColor(node.type)
                    GraphColorMode.TIME -> {
                        val seen = node.properties["lastSeenAt"]?.toLongOrNull()
                        val recency = if (seen == null || maxSeen <= minSeen) {
                            1f
                        } else {
                            (seen - minSeen).toFloat() / (maxSeen - minSeen).toFloat()
                        }
                        timeColor(node.type, recency)
                    }
                }
                val fill = baseColor.copy(alpha = if (dimmed) 0.4f else 1f)

                // Glow halo on the focus / selected node.
                if ((isFocus || isSelected) && !dimmed) {
                    drawCircle(
                        color = baseColor.copy(alpha = 0.28f),
                        radius = radius + 9f,
                        center = position,
                    )
                }
                // Background "moat": a ring of canvas colour that carves a gap
                // between the node and any edge/neighbour drawn behind it, so the
                // dot always reads as a clean disc instead of merging with lines.
                drawCircle(
                    color = canvasBackground.copy(alpha = if (dimmed) 0.5f else 1f),
                    radius = radius + 2.5f,
                    center = position,
                )
                drawCircle(color = fill, radius = radius, center = position)
                // Faint definition stroke gives every node a crisp edge.
                if (!dimmed) {
                    drawCircle(
                        color = nodeOutline,
                        radius = radius,
                        center = position,
                        style = Stroke(width = 1.25f),
                    )
                }
                if (isSelected) {
                    drawCircle(
                        color = ringColor,
                        radius = radius + 2.5f,
                        center = position,
                        style = Stroke(width = 2.5f),
                    )
                }
            }

            // Labels in a second pass, priority-ordered, with overlap suppression.
            orderedForLabels.forEach { node ->
                val position = pos(node.id) ?: return@forEach
                val isFocus = node.id == s.centerId
                val isHighlighted = highlightIds?.contains(node.id) == true
                val show = when (labelMode) {
                    GraphLabelMode.NONE -> isFocus || isHighlighted
                    GraphLabelMode.ALL -> true
                    GraphLabelMode.IMPORTANT -> isFocus || isHighlighted || node.weight >= 2.4f || scale >= 1.6f
                }
                if (!show) return@forEach
                val radius = s.body(node.id)?.radius ?: 12f
                val text = node.label.take(20) + if (node.label.length > 20) "…" else ""
                val label = textMeasurer.measure(text, style = TextStyle(fontSize = 11.sp, color = labelColor))
                val pad = 3f
                val topLeft = Offset(position.x - label.size.width / 2f, position.y + radius + 4f)
                val rect = androidx.compose.ui.geometry.Rect(
                    left = topLeft.x - pad,
                    top = topLeft.y - pad,
                    right = topLeft.x + label.size.width + pad,
                    bottom = topLeft.y + label.size.height + pad,
                )
                // Skip if it would collide with a higher-priority label already drawn.
                if (!isFocus && !isHighlighted && drawnLabels.any { it.overlaps(rect) }) return@forEach
                drawnLabels += rect
                drawRoundRect(
                    color = labelBackground,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                drawRoundRect(
                    color = labelBorder,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 1f),
                )
                drawText(textLayoutResult = label, topLeft = topLeft)
            }
        }
    }
}

/** Builds a fresh simulation, reusing remembered positions for persisting nodes. */
private fun buildSimulation(
    snapshot: GraphSnapshot,
    size: IntSize,
    positionMemory: Map<String, Pair<Float, Float>>,
    density: Float,
): ForceSimulation {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val spread = min(size.width, size.height) / 2.4f
    val seeds = ForceSimulation.seedPositions(
        ids = snapshot.nodes.map { it.id },
        centerX = cx,
        centerY = cy,
        spread = spread,
        previous = positionMemory,
    )
    val centerId = snapshot.centerNodeId.takeIf { id -> snapshot.nodes.any { it.id == id } }
    val bodies = snapshot.nodes.map { node ->
        val (x, y) = seeds.getValue(node.id)
        NodeBody(id = node.id, x = x, y = y, radius = nodeRadius(node))
    }
    val edges = snapshot.edges.map { ForceEdge(it.sourceNodeId, it.targetNodeId, it.weight.coerceIn(0f, 1f)) }
    return ForceSimulation(bodies, edges, centerId, cx, cy, paramsFor(density))
}

private fun paramsFor(density: Float): ForceParams = ForceParams(
    repulsion = 34_000f * density,
    restLength = 130f * density,
)

private fun nodeRadius(node: GraphNode): Float = 13f + 4.5f * node.weight.coerceIn(0f, 4f)

/** Nearest node within a generous touch radius, in content coordinates. */
private fun hitTest(sim: ForceSimulation, content: Offset): String? {
    var bestId: String? = null
    var bestDist = Float.MAX_VALUE
    sim.bodies.forEach { body ->
        val d = hypot(content.x - body.x, content.y - body.y)
        if (d < body.radius + 16f && d < bestDist) {
            bestDist = d
            bestId = body.id
        }
    }
    return bestId
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArrowhead(
    tip: Offset,
    from: Offset,
    targetRadius: Float,
    color: Color,
) {
    val angle = atan2(tip.y - from.y, tip.x - from.x)
    // Pull the tip back to the node's edge so the arrow touches, not overlaps.
    val base = Offset(tip.x - cos(angle) * targetRadius, tip.y - sin(angle) * targetRadius)
    val size = 7f
    val left = Offset(
        base.x - cos(angle - 0.5f) * size,
        base.y - sin(angle - 0.5f) * size,
    )
    val right = Offset(
        base.x - cos(angle + 0.5f) * size,
        base.y - sin(angle + 0.5f) * size,
    )
    val path = Path().apply {
        moveTo(base.x, base.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path, color)
}
