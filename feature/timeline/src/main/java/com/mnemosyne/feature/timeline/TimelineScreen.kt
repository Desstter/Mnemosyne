package com.mnemosyne.feature.timeline

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.EmptyState
import com.mnemosyne.core.designsystem.component.LoadingState
import com.mnemosyne.core.ui.component.LifeEntryCard
import com.mnemosyne.core.ui.format.formatDayHeader
import com.mnemosyne.core.ui.format.localDateOf

/**
 * The timeline is Mnemosyne's source of truth: every experience, in order,
 * with the knowledge already extracted from it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(
    onEntryClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    viewModel: TimelineViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mnemosyne") },
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(Icons.Filled.Search, contentDescription = "Buscar")
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Filled.Settings, contentDescription = "Ajustes")
                    }
                },
            )
        },
    ) { padding ->
        when (val state = uiState) {
            is TimelineUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
            is TimelineUiState.Content -> {
                if (state.entries.isEmpty()) {
                    EmptyState(
                        title = "Tu memoria empieza aquí",
                        message = "Registra tu primera experiencia desde la pestaña Capturar. " +
                            "Todo lo que digas o escribas se convertirá en conocimiento.",
                        icon = Icons.Filled.AutoAwesome,
                        modifier = Modifier.padding(padding),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val grouped = state.entries.groupBy { localDateOf(it.entry.capturedAt) }
                        grouped.forEach { (_, dayEntries) ->
                            stickyHeader(key = "header-${dayEntries.first().entry.id}") {
                                DayHeader(
                                    title = formatDayHeader(dayEntries.first().entry.capturedAt),
                                    count = dayEntries.size,
                                )
                            }
                            items(
                                count = dayEntries.size,
                                key = { index -> dayEntries[index].entry.id },
                            ) { index ->
                                val item = dayEntries[index]
                                LifeEntryCard(
                                    item = item,
                                    onClick = { onEntryClick(item.entry.id) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(
    title: String,
    count: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = if (count == 1) "1 registro" else "$count registros",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
