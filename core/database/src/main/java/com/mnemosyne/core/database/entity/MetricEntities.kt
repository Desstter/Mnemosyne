package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "metrics",
    indices = [Index("key"), Index("recordedAt"), Index("sourceEntryId")],
)
data class MetricEntity(
    @PrimaryKey val id: String,
    val key: String,
    val value: Double,
    val unit: String,
    val recordedAt: Long,
    val sourceEntryId: String?,
    val properties: Map<String, String>,
)

@Entity(
    tableName = "daily_summaries",
    indices = [Index(value = ["epochDay"], unique = true)],
)
data class DailySummaryEntity(
    @PrimaryKey val id: String,
    val epochDay: Long,
    val summaryText: String,
    val entryCount: Int,
    val dominantMood: String?,
    val moodValenceAvg: Double?,
    val highlights: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
)
