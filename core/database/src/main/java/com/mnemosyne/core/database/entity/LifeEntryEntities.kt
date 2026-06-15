package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The core table of Mnemosyne. Original data is never overwritten: derived
 * knowledge lives in its own tables and soft deletion preserves history.
 */
@Entity(
    tableName = "life_entries",
    indices = [
        Index("userId"),
        Index("capturedAt"),
        Index("isDeleted"),
        Index("processingState"),
    ],
)
data class LifeEntryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val kind: String,
    val capturedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val rawText: String?,
    val summary: String?,
    val processingState: String,
    val isDeleted: Boolean = false,
)

/** Full-text index over original text and summaries, kept in sync by Room triggers. */
@Fts4(contentEntity = LifeEntryEntity::class)
@Entity(tableName = "life_entries_fts")
data class LifeEntryFtsEntity(
    val rawText: String?,
    val summary: String?,
)

@Entity(
    tableName = "entry_assets",
    indices = [Index("entryId")],
)
data class EntryAssetEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val type: String,
    val uri: String,
    val mimeType: String,
    val durationMillis: Long?,
    val sizeBytes: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "transcripts",
    indices = [Index("entryId")],
)
data class TranscriptEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val text: String,
    val language: String?,
    val confidence: Float,
    val engine: String,
    val createdAt: Long,
)

@Entity(
    tableName = "attachments",
    indices = [Index("entryId")],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val uri: String,
    val mimeType: String,
    val label: String?,
    val sizeBytes: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "check_ins",
    indices = [Index("entryId"), Index("createdAt")],
)
data class CheckInEntity(
    @PrimaryKey val id: String,
    val entryId: String?,
    val mood: String,
    val moodValence: Float,
    val energy: Int,
    val note: String?,
    val createdAt: Long,
)
