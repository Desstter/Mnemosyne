package com.mnemosyne.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mnemosyne.core.designsystem.component.EmotionPill
import com.mnemosyne.core.designsystem.component.MnemosyneCard
import com.mnemosyne.core.designsystem.component.MnemosynePill
import com.mnemosyne.core.domain.model.EntryKind
import com.mnemosyne.core.domain.model.ProcessingState
import com.mnemosyne.core.domain.model.TimelineEntry
import com.mnemosyne.core.ui.format.formatTimeOfDay

/** Rich timeline card: hour, content, detected emotions, people and tags. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LifeEntryCard(
    item: TimelineEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MnemosyneCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = item.entry.kind.icon(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = formatTimeOfDay(item.entry.capturedAt),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.entry.processingState == ProcessingState.RAW ||
                    item.entry.processingState == ProcessingState.PROCESSING
                ) {
                    MnemosynePill(text = "procesando…")
                }
                Spacer(modifier = Modifier.weight(1f))
                if (item.hasAudio) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = "Audio",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            val text = item.entry.summary ?: item.entry.rawText
            if (!text.isNullOrBlank()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            item.checkIn?.let { checkIn ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mood,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${checkIn.mood} · energía ${checkIn.energy}/5",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val pills = buildList {
                item.emotions.take(3).forEach { emotion ->
                    add(PillData(emotion.name, emotion.properties["valence"]?.toFloatOrNull(), true))
                }
                item.people.take(3).forEach { person ->
                    add(PillData(person.name, null, false))
                }
                item.tags.take(3).forEach { tag ->
                    add(PillData("#${tag.name}", null, false))
                }
            }
            val showEvents = item.events.isNotEmpty()
            if (pills.isNotEmpty() || showEvents) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pills.take(6).forEach { pill ->
                        if (pill.isEmotion) {
                            EmotionPill(label = pill.label, valence = pill.valence)
                        } else {
                            MnemosynePill(text = pill.label)
                        }
                    }
                    if (showEvents) {
                        MnemosynePill(
                            text = if (item.events.size == 1) {
                                "1 evento"
                            } else {
                                "${item.events.size} eventos"
                            },
                            leadingIcon = Icons.Filled.Event,
                            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f),
                            contentColor = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

private data class PillData(val label: String, val valence: Float?, val isEmotion: Boolean)

private fun EntryKind.icon(): ImageVector = when (this) {
    EntryKind.AUDIO -> Icons.Filled.GraphicEq
    EntryKind.TEXT -> Icons.Filled.Notes
    EntryKind.CHECK_IN -> Icons.Filled.Mood
    EntryKind.MIXED -> Icons.Filled.Edit
}
