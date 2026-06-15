package com.mnemosyne.core.domain.model

/** Aggregated view of a single day, always reconstructible from the timeline. */
data class DailySummary(
    val id: String,
    /** Days since epoch (UTC), the canonical day key. */
    val epochDay: Long,
    val summaryText: String,
    val entryCount: Int,
    val dominantMood: String? = null,
    val moodValenceAvg: Double? = null,
    val highlights: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
)
