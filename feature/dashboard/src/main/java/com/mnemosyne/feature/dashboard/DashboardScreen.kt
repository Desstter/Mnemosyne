package com.mnemosyne.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mnemosyne.core.designsystem.component.LoadingState
import com.mnemosyne.core.designsystem.component.MnemosyneCard
import com.mnemosyne.core.designsystem.component.SectionHeader
import com.mnemosyne.core.designsystem.component.StatTile
import com.mnemosyne.core.designsystem.theme.NegativeMood
import com.mnemosyne.core.designsystem.theme.PositiveMood
import com.mnemosyne.core.domain.model.AppUsageSummary
import com.mnemosyne.core.domain.model.DashboardSnapshot
import com.mnemosyne.core.domain.model.EntityMentionCount
import com.mnemosyne.core.domain.model.MetricPoint
import com.mnemosyne.core.ui.format.formatDurationMinutes

/** Derived metrics. Everything here is reconstructible from the timeline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Panel") }) },
    ) { padding ->
        when (val state = uiState) {
            is DashboardUiState.Loading -> LoadingState(modifier = Modifier.padding(padding))
            is DashboardUiState.Content -> DashboardContent(
                snapshot = state.snapshot,
                deviceUsageHint = state.deviceUsageHint,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }
}

@Composable
private fun DashboardContent(
    snapshot: DashboardSnapshot,
    deviceUsageHint: DeviceUsageHint,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                label = "Experiencias",
                value = snapshot.totalEntries.toString(),
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.AutoStories,
            )
            StatTile(
                label = "Esta semana",
                value = snapshot.entriesLast7Days.toString(),
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.CalendarMonth,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                label = "Ánimo (7 días)",
                value = snapshot.avgMoodValence7d?.let { moodLabel(it) } ?: "—",
                modifier = Modifier.weight(1f),
                accent = moodColor(snapshot.avgMoodValence7d),
                icon = Icons.Filled.Mood,
            )
            StatTile(
                label = "Sueño promedio",
                value = snapshot.avgSleepHours7d?.let { "%.1f h".format(it) } ?: "—",
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Bedtime,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                label = "Social",
                value = formatMinutes(snapshot.socialMinutes7d),
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Groups,
            )
            StatTile(
                label = "Ocio",
                value = formatMinutes(snapshot.leisureMinutes7d),
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.SportsEsports,
            )
            StatTile(
                label = "Ejercicio",
                value = formatMinutes(snapshot.workoutMinutes7d),
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.FitnessCenter,
            )
        }

        when (deviceUsageHint) {
            DeviceUsageHint.NONE -> Unit
            DeviceUsageHint.COLLECTING -> {
                SectionHeader("Uso del teléfono")
                MnemosyneCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = "Recolectando el uso del teléfono… Los datos del último día " +
                                "aparecen tras la primera recolección.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            DeviceUsageHint.NO_DATA -> {
                SectionHeader("Uso del teléfono")
                MnemosyneCard {
                    Text(
                        text = "No se encontró uso reciente del teléfono. Revisa en Ajustes que " +
                            "Mnemosyne tenga el permiso de acceso al uso y, en Xiaomi/MIUI, permite " +
                            "el autoarranque y desactiva el ahorro de batería para la app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        if (snapshot.screenTimeMinutes7d > 0 || snapshot.phoneUnlocks7d > 0) {
            SectionHeader("Uso del teléfono (7 días)")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    label = "Pantalla",
                    value = formatMinutes(snapshot.screenTimeMinutes7d),
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.PhoneAndroid,
                )
                StatTile(
                    label = "Nocturno (23-6h)",
                    value = formatMinutes(snapshot.nightScreenMinutes7d),
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.DarkMode,
                )
                StatTile(
                    label = "Desbloqueos",
                    value = snapshot.phoneUnlocks7d.toInt().toString(),
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.LockOpen,
                )
            }
            TopAppsSection(snapshot.topApps)
        }

        if (snapshot.moodSeries.size >= 2) {
            SectionHeader("Evolución emocional (14 días)")
            MnemosyneCard {
                MoodChart(
                    points = snapshot.moodSeries,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .padding(16.dp),
                )
            }
        }

        TopEntitiesSection("Personas más presentes", snapshot.topPeople)
        TopEntitiesSection("Lugares más visitados", snapshot.topPlaces)
        TopEntitiesSection("Temas más frecuentes", snapshot.topThemes)
    }
}

@Composable
private fun TopAppsSection(apps: List<AppUsageSummary>) {
    if (apps.isEmpty()) return
    MnemosyneCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            apps.forEach { app ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.appName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = app.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${formatMinutes(app.minutes)} · ${app.opens.toInt()} aperturas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopEntitiesSection(
    title: String,
    items: List<EntityMentionCount>,
) {
    if (items.isEmpty()) return
    SectionHeader(title)
    val maxMentions = items.maxOf { it.mentions }.coerceAtLeast(1)
    MnemosyneCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items.forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.entity.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "${item.mentions} menciones",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MentionBar(fraction = item.mentions.toFloat() / maxMentions)
                }
            }
        }
    }
}

@Composable
private fun MentionBar(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
        )
    }
}

@Composable
private fun MoodChart(
    points: List<MetricPoint>,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minTime = points.minOf { it.timestamp }
        val maxTime = points.maxOf { it.timestamp }
        val span = (maxTime - minTime).coerceAtLeast(1)

        fun toOffset(point: MetricPoint): Offset {
            val x = (point.timestamp - minTime).toFloat() / span * size.width
            // valence -1..1 -> bottom..top
            val y = (1f - ((point.value.toFloat() + 1f) / 2f)) * size.height
            return Offset(x, y)
        }

        // Zero line.
        drawLine(
            color = Color.Gray.copy(alpha = 0.4f),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
        )

        val path = Path()
        points.forEachIndexed { index, point ->
            val offset = toOffset(point)
            if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
        }

        // Soft gradient fill under the curve.
        val fillPath = Path().apply {
            addPath(path)
            lineTo(toOffset(points.last()).x, size.height)
            lineTo(toOffset(points.first()).x, size.height)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.25f), lineColor.copy(alpha = 0f)),
            ),
        )

        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        points.forEach { point ->
            drawCircle(
                color = if (point.value >= 0) PositiveMood else NegativeMood,
                radius = 4.dp.toPx(),
                center = toOffset(point),
            )
        }
    }
}

private fun formatMinutes(minutes: Double): String =
    if (minutes <= 0.0) "—" else formatDurationMinutes(minutes.toLong())

private fun moodLabel(valence: Double): String = when {
    valence > 0.4 -> "😊 +%.1f".format(valence)
    valence > 0.1 -> "🙂 +%.1f".format(valence)
    valence > -0.1 -> "😐 %.1f".format(valence)
    valence > -0.4 -> "😕 %.1f".format(valence)
    else -> "😢 %.1f".format(valence)
}

private fun moodColor(valence: Double?): Color = when {
    valence == null -> Color.Gray
    valence > 0.1 -> PositiveMood
    valence < -0.1 -> NegativeMood
    else -> Color.Gray
}
