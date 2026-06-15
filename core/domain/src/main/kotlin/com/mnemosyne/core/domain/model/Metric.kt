package com.mnemosyne.core.domain.model

/**
 * Derived quantitative observation (sleep hours, mood valence, social minutes...).
 * Keys are open strings: new metrics never require schema changes.
 */
data class Metric(
    val id: String,
    val key: MetricKey,
    val value: Double,
    val unit: String,
    val recordedAt: Long,
    /** Provenance: entry this metric was derived from, if any. */
    val sourceEntryId: String? = null,
    val properties: Map<String, String> = emptyMap(),
)

@JvmInline
value class MetricKey(val value: String) {
    companion object {
        val SLEEP_HOURS = MetricKey("sleep_hours")
        val MOOD_VALENCE = MetricKey("mood_valence")
        val ENERGY_LEVEL = MetricKey("energy_level")
        val SOCIAL_MINUTES = MetricKey("social_minutes")
        val LEISURE_MINUTES = MetricKey("leisure_minutes")
        val WORKOUT_MINUTES = MetricKey("workout_minutes")
        val ENTRY_COUNT = MetricKey("entry_count")
        val SCREEN_TIME_MINUTES = MetricKey("screen_time_minutes")
        val PHONE_UNLOCKS = MetricKey("phone_unlocks")
        val APP_USAGE_MINUTES = MetricKey("app_usage_minutes")
        /** Times each app was brought to the foreground in a day (properties: appName). */
        val APP_OPENS = MetricKey("app_opens")
        /** Screen minutes between 23:00 and 06:00 — the slice that competes with sleep. */
        val NIGHT_SCREEN_TIME_MINUTES = MetricKey("night_screen_time_minutes")
        /** Daily minutes per app category (properties: category). */
        val APP_CATEGORY_MINUTES = MetricKey("app_category_minutes")
    }
}

data class MetricPoint(
    val timestamp: Long,
    val value: Double,
)
