package com.mnemosyne.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.EmptyState
import com.mnemosyne.core.designsystem.component.LoadingState
import com.mnemosyne.core.designsystem.component.MnemosyneCard
import com.mnemosyne.core.designsystem.component.MnemosynePill
import com.mnemosyne.core.designsystem.component.SectionHeader
import com.mnemosyne.core.designsystem.theme.NegativeMood
import com.mnemosyne.core.designsystem.theme.PositiveMood
import com.mnemosyne.core.domain.model.Hypothesis
import com.mnemosyne.core.domain.model.HypothesisStatus
import com.mnemosyne.core.domain.model.Insight
import com.mnemosyne.core.domain.model.InsightKind
import com.mnemosyne.core.domain.model.MemoryCluster
import com.mnemosyne.core.domain.model.Observation
import com.mnemosyne.core.domain.model.Prediction
import com.mnemosyne.core.domain.model.PredictionStatus
import com.mnemosyne.core.domain.usecase.SelfModelSnapshot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Insights") }) },
    ) { padding ->
        when (val state = uiState) {
            is InsightsUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
            is InsightsUiState.Content -> {
                if (state.isEmpty()) {
                    EmptyState(
                        title = "Aún no hay insights",
                        message = "Cuando registres suficientes experiencias, Mnemosyne empezará a " +
                            "detectar patrones, correlaciones y cambios en tu vida.",
                        icon = Icons.Filled.Psychology,
                        modifier = Modifier.padding(padding),
                    )
                } else {
                    InsightsContent(
                        state = state,
                        padding = padding,
                        onInsightFeedback = viewModel::onInsightFeedback,
                        onHypothesisFeedback = viewModel::onHypothesisFeedback,
                    )
                }
            }
        }
    }
}

private fun InsightsUiState.Content.isEmpty(): Boolean =
    selfModel.isEmpty && insights.isEmpty() && clusters.isEmpty() && hypotheses.isEmpty() &&
        pendingPredictions.isEmpty() && verifiedPredictions.isEmpty() && observations.isEmpty()

@Composable
private fun InsightsContent(
    state: InsightsUiState.Content,
    padding: PaddingValues,
    onInsightFeedback: (String, Boolean) -> Unit,
    onHypothesisFeedback: (String, Boolean) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!state.selfModel.isEmpty) {
            item { SectionHeader(title = "Tu modelo de identidad") }
            item { SelfModelCard(state.selfModel) }
        }
        items(state.insights.size) { index ->
            val insight = state.insights[index]
            InsightCard(
                insight = insight,
                onFeedback = { positive -> onInsightFeedback(insight.id, positive) },
            )
        }
        if (state.hypotheses.isNotEmpty()) {
            item { SectionHeader(title = "Hipótesis en evaluación") }
            items(state.hypotheses.size) { index ->
                val hypothesis = state.hypotheses[index]
                HypothesisCard(
                    hypothesis = hypothesis,
                    onFeedback = { positive -> onHypothesisFeedback(hypothesis.id, positive) },
                )
            }
        }
        if (state.pendingPredictions.isNotEmpty() || state.verifiedPredictions.isNotEmpty()) {
            item {
                val rate = state.predictionHitRate
                SectionHeader(
                    title = if (rate != null) {
                        "Predicciones · ${(rate * 100).toInt()} % de acierto"
                    } else {
                        "Predicciones"
                    },
                )
            }
            items(state.pendingPredictions.size) { index ->
                PredictionCard(state.pendingPredictions[index])
            }
            items(state.verifiedPredictions.size) { index ->
                PredictionCard(state.verifiedPredictions[index])
            }
        }
        if (state.observations.isNotEmpty()) {
            item { SectionHeader(title = "Observaciones") }
            items(state.observations.size) { index ->
                ObservationCard(state.observations[index])
            }
        }
        if (state.clusters.isNotEmpty()) {
            item { SectionHeader(title = "Memorias agrupadas") }
            items(state.clusters.size) { index ->
                ClusterCard(state.clusters[index])
            }
        }
    }
}

@Composable
private fun InsightCard(insight: Insight, onFeedback: (Boolean) -> Unit) {
    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = insight.kind.icon(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                MnemosynePill(text = insight.kind.label())
            }
            Text(insight.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = insight.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ConfidenceRow(insight.confidence)
            FeedbackRow(onFeedback = onFeedback)
        }
    }
}

@Composable
private fun HypothesisCard(hypothesis: Hypothesis, onFeedback: (Boolean) -> Unit) {
    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Science,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                MnemosynePill(text = hypothesis.status.label())
                if (hypothesis.supportCount + hypothesis.contradictionCount > 0) {
                    Text(
                        text = "${hypothesis.supportCount} a favor · ${hypothesis.contradictionCount} en contra",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(hypothesis.statement, style = MaterialTheme.typography.titleMedium)
            if (hypothesis.rationale.isNotBlank()) {
                Text(
                    text = hypothesis.rationale,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ConfidenceRow(hypothesis.confidence)
            FeedbackRow(onFeedback = onFeedback)
        }
    }
}

/**
 * 👍/👎 on a card: the user's verdict feeds back as evidence (recalibrates a
 * hypothesis, hides an insight). Once tapped, the choice is reflected by
 * tinting the chosen thumb.
 */
@Composable
private fun FeedbackRow(onFeedback: (Boolean) -> Unit) {
    var choice by remember { mutableStateOf<Boolean?>(null) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        IconButton(onClick = {
            choice = true
            onFeedback(true)
        }) {
            Icon(
                imageVector = Icons.Outlined.ThumbUp,
                contentDescription = "Útil",
                tint = if (choice == true) PositiveMood else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = {
            choice = false
            onFeedback(false)
        }) {
            Icon(
                imageVector = Icons.Outlined.ThumbDown,
                contentDescription = "No útil",
                tint = if (choice == false) NegativeMood else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PredictionCard(prediction: Prediction) {
    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.TrendingUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                MnemosynePill(text = prediction.status.label())
            }
            Text(prediction.statement, style = MaterialTheme.typography.bodyLarge)
            prediction.outcomeNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (prediction.status == PredictionStatus.PENDING) {
                ConfidenceRow(prediction.confidence)
            }
        }
    }
}

@Composable
private fun ObservationCard(observation: Observation) {
    MnemosyneCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = observation.statement,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ConfidenceRow(confidence: Float) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "confianza",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(
            progress = { confidence.coerceIn(0f, 1f) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ClusterCard(cluster: MemoryCluster) {
    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                MnemosynePill(text = "${cluster.entryIds.size} experiencias")
            }
            Text(cluster.label, style = MaterialTheme.typography.titleMedium)
            cluster.description?.let { description ->
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SelfModelCard(selfModel: SelfModelSnapshot) {
    MnemosyneCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Face,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text("Quién eres ahora", style = MaterialTheme.typography.titleMedium)
            }
            selfModel.profile?.narrative?.takeIf { it.isNotBlank() }?.let { narrative ->
                Text(narrative, style = MaterialTheme.typography.bodyMedium)
            }
            val values = selfModel.profile?.coreValues.orEmpty()
            if (values.isNotEmpty()) {
                Text(
                    text = "Valores: ${values.joinToString(" · ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selfModel.themes.isNotEmpty()) {
                Text("Temas de vida", style = MaterialTheme.typography.labelLarge)
                selfModel.themes.forEach { theme ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MnemosynePill(text = theme.name)
                        theme.description?.takeIf { it.isNotBlank() }?.let { description ->
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (selfModel.beliefs.isNotEmpty()) {
                Text("Creencias", style = MaterialTheme.typography.labelLarge)
                selfModel.beliefs.forEach { belief ->
                    Text("• ${belief.statement}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private fun HypothesisStatus.label(): String = when (this) {
    HypothesisStatus.OPEN -> "en evaluación"
    HypothesisStatus.SUPPORTED -> "respaldada"
    HypothesisStatus.REFUTED -> "refutada"
}

private fun PredictionStatus.label(): String = when (this) {
    PredictionStatus.PENDING -> "pendiente"
    PredictionStatus.HIT -> "acertada"
    PredictionStatus.MISS -> "fallada"
    PredictionStatus.UNVERIFIABLE -> "no verificable"
}

private fun InsightKind.icon(): ImageVector = when (this) {
    InsightKind.OBSERVATION -> Icons.Filled.Insights
    InsightKind.PATTERN -> Icons.Filled.QueryStats
    InsightKind.CORRELATION -> Icons.Filled.QueryStats
    InsightKind.HYPOTHESIS -> Icons.Filled.Psychology
    InsightKind.INTERPRETATION -> Icons.Filled.Psychology
    InsightKind.BEHAVIOR_SHIFT -> Icons.Filled.TrendingUp
    InsightKind.EMOTIONAL_SHIFT -> Icons.Filled.TrendingUp
    InsightKind.EVOLUTION -> Icons.Filled.AutoAwesome
}

private fun InsightKind.label(): String = when (this) {
    InsightKind.OBSERVATION -> "observación"
    InsightKind.PATTERN -> "patrón"
    InsightKind.CORRELATION -> "correlación"
    InsightKind.HYPOTHESIS -> "hipótesis"
    InsightKind.INTERPRETATION -> "interpretación"
    InsightKind.BEHAVIOR_SHIFT -> "cambio de comportamiento"
    InsightKind.EMOTIONAL_SHIFT -> "cambio emocional"
    InsightKind.EVOLUTION -> "evolución"
}
