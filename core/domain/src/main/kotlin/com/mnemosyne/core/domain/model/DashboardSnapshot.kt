package com.mnemosyne.core.domain.model

/** Derived metrics shown on the dashboard. Everything here is reconstructible from the timeline. */
data class DashboardSnapshot(
    val totalEntries: Int = 0,
    val entriesLast7Days: Int = 0,
    val avgMoodValence7d: Double? = null,
    val avgEnergy7d: Double? = null,
    val avgSleepHours7d: Double? = null,
    val socialMinutes7d: Double = 0.0,
    val leisureMinutes7d: Double = 0.0,
    val workoutMinutes7d: Double = 0.0,
    /** Passive device telemetry (opt-in); 0 while capture is disabled. */
    val screenTimeMinutes7d: Double = 0.0,
    val phoneUnlocks7d: Double = 0.0,
    /** Screen minutes between 23:00 and 06:00 in the last 7 days. */
    val nightScreenMinutes7d: Double = 0.0,
    val topApps: List<AppUsageSummary> = emptyList(),
    val topPeople: List<EntityMentionCount> = emptyList(),
    val topPlaces: List<EntityMentionCount> = emptyList(),
    val topThemes: List<EntityMentionCount> = emptyList(),
    val moodSeries: List<MetricPoint> = emptyList(),
)

data class EntityMentionCount(
    val entity: KnowledgeEntity,
    val mentions: Int,
)

/** 7-day digest of one app's usage for the dashboard. */
data class AppUsageSummary(
    val appName: String,
    val category: String,
    val minutes: Double,
    val opens: Double,
)
