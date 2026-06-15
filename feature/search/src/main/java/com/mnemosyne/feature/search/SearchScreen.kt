package com.mnemosyne.feature.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.EmptyState
import com.mnemosyne.core.designsystem.component.LoadingState
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.ui.component.LifeEntryCard

/** Search across original text, transcripts and summaries, filtered by entity type. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onEntryClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Buscar en tu memoria") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                label = { Text("Personas, sueños, emociones, lugares…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TYPE_FILTERS.forEach { (type, label) ->
                    FilterChip(
                        selected = type in uiState.selectedTypes,
                        onClick = { viewModel.toggleType(type) },
                        label = { Text(label) },
                    )
                }
            }

            when {
                uiState.isSearching -> LoadingState()
                uiState.hasSearched && uiState.results.isEmpty() -> EmptyState(
                    title = "Sin resultados",
                    message = "Ninguna experiencia coincide con tu búsqueda. " +
                        "Prueba con otras palabras o quita algún filtro.",
                    icon = Icons.Filled.Search,
                )
                !uiState.hasSearched -> EmptyState(
                    title = "Explora tu vida",
                    message = "Busca por texto libre o filtra por el tipo de entidad que recuerdas.",
                    icon = Icons.Filled.TravelExplore,
                )
                else -> {
                    Text(
                        text = if (uiState.results.size == 1) {
                            "1 recuerdo encontrado"
                        } else {
                            "${uiState.results.size} recuerdos encontrados"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(uiState.results.size) { index ->
                            val item = uiState.results[index]
                            LifeEntryCard(
                                item = item,
                                onClick = {
                                    keyboard?.hide()
                                    onEntryClick(item.entry.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val TYPE_FILTERS = listOf(
    EntityType.PERSON to "Personas",
    EntityType.LOCATION to "Lugares",
    EntityType.EMOTION to "Emociones",
    EntityType.DREAM to "Sueños",
    EntityType.ACTIVITY to "Actividades",
    EntityType.TOPIC to "Temas",
)
