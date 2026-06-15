package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "insights",
    indices = [Index("status"), Index("kind"), Index("createdAt")],
)
data class InsightEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val title: String,
    val body: String,
    val confidence: Float,
    val source: String,
    val status: String,
    val createdAt: Long,
    val periodStart: Long?,
    val periodEnd: Long?,
    val relatedEntityIds: List<String>,
    val relatedEntryIds: List<String>,
)

@Entity(
    tableName = "insight_entry_cross_ref",
    primaryKeys = ["insightId", "entryId"],
    indices = [Index("entryId")],
)
data class InsightEntryCrossRef(
    val insightId: String,
    val entryId: String,
)

@Entity(tableName = "patterns")
data class PatternEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val supportCount: Int,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val entityIds: List<String>,
    val metricKey: String?,
)

@Entity(tableName = "hypotheses")
data class HypothesisEntity(
    @PrimaryKey val id: String,
    val statement: String,
    val rationale: String,
    val confidence: Float,
    val status: String,
    val evidenceEntryIds: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
    val driverMetricKey: String?,
    val outcomeMetricKey: String?,
    val lagDays: Int?,
    val direction: String?,
    val supportCount: Int,
    val contradictionCount: Int,
    val lastEvaluatedAt: Long?,
)

@Entity(
    tableName = "predictions",
    indices = [Index("status"), Index("hypothesisId"), Index("windowEndAt")],
)
data class PredictionEntity(
    @PrimaryKey val id: String,
    val hypothesisId: String?,
    val statement: String,
    val metricKey: String?,
    val comparator: String?,
    val threshold: Double?,
    val conditionMetricKey: String?,
    val conditionComparator: String?,
    val conditionThreshold: Double?,
    val lagDays: Int,
    val windowStartAt: Long,
    val windowEndAt: Long,
    val confidence: Float,
    val status: String,
    val createdAt: Long,
    val verifiedAt: Long?,
    val outcomeNote: String?,
)

@Entity(tableName = "observations")
data class ObservationEntity(
    @PrimaryKey val id: String,
    val statement: String,
    val createdAt: Long,
    val entryIds: List<String>,
    val entityIds: List<String>,
)
