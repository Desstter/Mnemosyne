package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnemosyne.core.database.entity.AttachmentEntity
import com.mnemosyne.core.database.entity.EmbeddingReferenceEntity
import com.mnemosyne.core.database.entity.EntryAssetEntity
import com.mnemosyne.core.database.entity.TranscriptEntity

@Dao
interface EntryAssetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(assets: List<EntryAssetEntity>)

    @Query("SELECT * FROM entry_assets WHERE entryId = :entryId")
    suspend fun getForEntry(entryId: String): List<EntryAssetEntity>

    @Query("SELECT uri FROM entry_assets")
    suspend fun getAllUris(): List<String>

    @Query("DELETE FROM entry_assets WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}

@Dao
interface TranscriptDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transcript: TranscriptEntity)

    @Query("SELECT * FROM transcripts WHERE entryId = :entryId LIMIT 1")
    suspend fun getForEntry(entryId: String): TranscriptEntity?

    @Query("SELECT DISTINCT entryId FROM transcripts WHERE text LIKE '%' || :text || '%'")
    suspend fun searchEntryIds(text: String): List<String>

    @Query("DELETE FROM transcripts WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}

@Dao
interface AttachmentDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(attachments: List<AttachmentEntity>)

    @Query("SELECT * FROM attachments WHERE entryId = :entryId")
    suspend fun getForEntry(entryId: String): List<AttachmentEntity>
}

@Dao
interface EmbeddingDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reference: EmbeddingReferenceEntity)

    @Query("SELECT * FROM embedding_references WHERE ownerId = :ownerId")
    suspend fun getForOwner(ownerId: String): List<EmbeddingReferenceEntity>

    @Query(
        "SELECT * FROM embedding_references " +
            "WHERE ownerId = :ownerId AND ownerType = :ownerType AND model = :model LIMIT 1",
    )
    suspend fun getForOwnerInModel(ownerId: String, ownerType: String, model: String): EmbeddingReferenceEntity?

    @Query("SELECT * FROM embedding_references WHERE ownerType = :ownerType AND model = :model")
    suspend fun getAllForType(ownerType: String, model: String): List<EmbeddingReferenceEntity>

    @Query("SELECT ownerId FROM embedding_references WHERE ownerType = :ownerType AND model = :model")
    suspend fun ownerIdsForType(ownerType: String, model: String): List<String>

    @Query("DELETE FROM embedding_references WHERE ownerId = :ownerId AND ownerType = :ownerType")
    suspend fun deleteForOwner(ownerId: String, ownerType: String)
}
