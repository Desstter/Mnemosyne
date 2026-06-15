package com.mnemosyne.core.database.relation

import androidx.room.Embedded
import com.mnemosyne.core.database.entity.KnowledgeEntityEntity

/** Entity plus its mention count within a time window. */
data class EntityWithMentions(
    @Embedded val entity: KnowledgeEntityEntity,
    val mentions: Int,
)

/** Lightweight (timestamp, value) row for metric series. */
data class MetricPointRow(
    val recordedAt: Long,
    val value: Double,
)

/** One entity mention with the moment it was lived (entry capture time). */
data class EntityMentionRow(
    val entityId: String,
    val capturedAt: Long,
)
