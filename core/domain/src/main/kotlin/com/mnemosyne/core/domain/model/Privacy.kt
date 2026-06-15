package com.mnemosyne.core.domain.model

/** Result of a full local data export. */
data class ExportResult(
    val path: String,
    val sizeBytes: Long,
    val entryCount: Int,
    val exportedAt: Long,
)
