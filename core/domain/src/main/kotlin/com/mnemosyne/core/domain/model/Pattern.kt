package com.mnemosyne.core.domain.model

/** A recurring structure detected across experiences. */
data class Pattern(
    val id: String,
    val name: String,
    val description: String,
    /** How many independent observations support this pattern. */
    val supportCount: Int,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val entityIds: List<String> = emptyList(),
    /** Metric this pattern is about, if quantitative. */
    val metricKey: String? = null,
)
