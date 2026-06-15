package com.mnemosyne.core.database.relation

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.mnemosyne.core.database.entity.AttachmentEntity
import com.mnemosyne.core.database.entity.CheckInEntity
import com.mnemosyne.core.database.entity.EntryAssetEntity
import com.mnemosyne.core.database.entity.EntryEntityCrossRef
import com.mnemosyne.core.database.entity.EntryTagCrossRef
import com.mnemosyne.core.database.entity.EventEntity
import com.mnemosyne.core.database.entity.KnowledgeEntityEntity
import com.mnemosyne.core.database.entity.LifeEntryEntity
import com.mnemosyne.core.database.entity.TagEntity
import com.mnemosyne.core.database.entity.TranscriptEntity

/** Aggregate used by the timeline and the entry detail screen. */
data class LifeEntryWithRelations(
    @Embedded val entry: LifeEntryEntity,

    @Relation(parentColumn = "id", entityColumn = "entryId")
    val assets: List<EntryAssetEntity> = emptyList(),

    @Relation(parentColumn = "id", entityColumn = "entryId")
    val transcripts: List<TranscriptEntity> = emptyList(),

    @Relation(parentColumn = "id", entityColumn = "entryId")
    val events: List<EventEntity> = emptyList(),

    @Relation(parentColumn = "id", entityColumn = "entryId")
    val checkIns: List<CheckInEntity> = emptyList(),

    @Relation(parentColumn = "id", entityColumn = "entryId")
    val attachments: List<AttachmentEntity> = emptyList(),

    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = EntryTagCrossRef::class,
            parentColumn = "entryId",
            entityColumn = "tagId",
        ),
    )
    val tags: List<TagEntity> = emptyList(),

    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = EntryEntityCrossRef::class,
            parentColumn = "entryId",
            entityColumn = "entityId",
        ),
    )
    val entities: List<KnowledgeEntityEntity> = emptyList(),
)
