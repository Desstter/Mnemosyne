package com.mnemosyne.feature.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.ConfirmDialog
import com.mnemosyne.core.designsystem.component.EmotionPill
import com.mnemosyne.core.designsystem.component.EmptyState
import com.mnemosyne.core.designsystem.component.LoadingState
import com.mnemosyne.core.designsystem.component.MnemosyneCard
import com.mnemosyne.core.designsystem.component.MnemosynePill
import com.mnemosyne.core.designsystem.component.SectionHeader
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.LifeEntryDetails
import com.mnemosyne.core.ui.format.formatDayHeader
import com.mnemosyne.core.ui.format.formatDurationMinutes
import com.mnemosyne.core.ui.format.formatTimeOfDay

/** Full exploration of a single experience: original data + derived knowledge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    onBack: () -> Unit,
    viewModel: EntryDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showReprocessDialog by remember { mutableStateOf(false) }

    LaunchedEffect(deleted) {
        if (deleted) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Experiencia") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { showReprocessDialog = true }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Re-procesar")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Eliminar")
                    }
                },
            )
        },
    ) { padding ->
        when (val state = uiState) {
            is EntryDetailUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
            is EntryDetailUiState.NotFound -> EmptyState(
                title = "No encontrada",
                message = "Esta experiencia ya no existe.",
                modifier = Modifier.padding(padding),
            )
            is EntryDetailUiState.Content -> DetailContent(
                details = state.details,
                isPlaying = isPlaying,
                onTogglePlayback = viewModel::togglePlayback,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }

    if (showReprocessDialog) {
        ConfirmDialog(
            title = "Re-procesar experiencia",
            message = "Se volverán a extraer entidades, relaciones, eventos y métricas con la IA actual, " +
                "reemplazando lo derivado anteriormente. El texto y audio originales no cambian.",
            confirmLabel = "Re-procesar",
            onConfirm = {
                showReprocessDialog = false
                viewModel.reprocess()
            },
            onDismiss = { showReprocessDialog = false },
        )
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "Eliminar experiencia",
            message = "La entrada se ocultará de tu timeline. Los datos originales se conservan hasta que borres todos tus datos.",
            confirmLabel = "Eliminar",
            onConfirm = {
                showDeleteDialog = false
                viewModel.delete()
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

@Composable
private fun DetailContent(
    details: LifeEntryDetails,
    isPlaying: Boolean,
    onTogglePlayback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "${formatDayHeader(details.entry.capturedAt)} · ${formatTimeOfDay(details.entry.capturedAt)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        details.audioAsset?.let { audio ->
            item {
                SectionHeader("Audio original")
                MnemosyneCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalIconButton(onClick = { onTogglePlayback(audio.uri) }) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Detener" else "Reproducir",
                            )
                        }
                        Column {
                            Text("Nota de voz", style = MaterialTheme.typography.titleMedium)
                            audio.durationMillis?.let { duration ->
                                Text(
                                    text = formatDurationMinutes((duration / 60_000).coerceAtLeast(0)) +
                                        if (duration < 60_000) " (${duration / 1000} s)" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        details.entry.rawText?.let { rawText ->
            item {
                SectionHeader("Texto original")
                MnemosyneCard {
                    Text(
                        text = rawText,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        details.transcript?.let { transcript ->
            item {
                SectionHeader("Transcripción")
                MnemosyneCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(transcript.text, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "motor: ${transcript.engine}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        details.entry.summary?.let { summary ->
            item {
                SectionHeader("Resumen")
                Text(summary, style = MaterialTheme.typography.bodyLarge)
            }
        }

        if (details.events.isNotEmpty()) {
            item { SectionHeader("Eventos detectados") }
            items(details.events.size) { index ->
                val event = details.events[index]
                MnemosyneCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MnemosynePill(text = event.type.value)
                            event.durationMinutes?.let {
                                MnemosynePill(text = formatDurationMinutes(it))
                            }
                        }
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        if (details.entities.isNotEmpty()) {
            item {
                SectionHeader("Entidades")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    details.entities.forEach { entity ->
                        if (entity.type == EntityType.EMOTION) {
                            EmotionPill(
                                label = entity.name,
                                valence = entity.properties["valence"]?.toFloatOrNull(),
                            )
                        } else {
                            MnemosynePill(text = "${entity.type.value}: ${entity.name}")
                        }
                    }
                }
            }
        }

        if (details.relationships.isNotEmpty()) {
            item { SectionHeader("Relaciones") }
            items(details.relationships.size) { index ->
                val relationship = details.relationships[index]
                val names = details.entities.associateBy({ it.id }, { it.name })
                Text(
                    text = "${names[relationship.sourceEntityId] ?: "?"} — ${relationship.type.value} → " +
                        "${names[relationship.targetEntityId] ?: "?"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (details.insights.isNotEmpty()) {
            item { SectionHeader("Insights asociados") }
            items(details.insights.size) { index ->
                val insight = details.insights[index]
                MnemosyneCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(insight.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = insight.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
