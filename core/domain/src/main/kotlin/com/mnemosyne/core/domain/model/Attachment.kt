package com.mnemosyne.core.domain.model

/** Generic file reference associated with an entry (documents, links to media...). */
data class Attachment(
    val id: String,
    val entryId: String,
    val uri: String,
    val mimeType: String,
    val label: String? = null,
    val sizeBytes: Long = 0L,
    val createdAt: Long,
)
