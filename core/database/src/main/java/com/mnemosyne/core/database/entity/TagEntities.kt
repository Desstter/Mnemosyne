package com.mnemosyne.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tags",
    indices = [Index(value = ["name"], unique = true)],
)
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: String?,
    val createdAt: Long,
)

@Entity(
    tableName = "entry_tag_cross_ref",
    primaryKeys = ["entryId", "tagId"],
    indices = [Index("tagId")],
)
data class EntryTagCrossRef(
    val entryId: String,
    val tagId: String,
)
