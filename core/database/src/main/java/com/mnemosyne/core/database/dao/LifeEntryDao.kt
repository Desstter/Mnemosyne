package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.mnemosyne.core.database.entity.EntryEntityCrossRef
import com.mnemosyne.core.database.entity.EntryTagCrossRef
import com.mnemosyne.core.database.entity.LifeEntryEntity
import com.mnemosyne.core.database.relation.LifeEntryWithRelations
import kotlinx.coroutines.flow.Flow

@Dao
interface LifeEntryDao {

    @Transaction
    @Query("SELECT * FROM life_entries WHERE isDeleted = 0 ORDER BY capturedAt DESC")
    fun observeTimeline(): Flow<List<LifeEntryWithRelations>>

    @Transaction
    @Query("SELECT * FROM life_entries WHERE isDeleted = 0 ORDER BY capturedAt DESC")
    suspend fun getTimeline(): List<LifeEntryWithRelations>

    @Transaction
    @Query("SELECT * FROM life_entries WHERE id = :entryId")
    fun observeById(entryId: String): Flow<LifeEntryWithRelations?>

    @Transaction
    @Query("SELECT * FROM life_entries WHERE id = :entryId")
    suspend fun getById(entryId: String): LifeEntryWithRelations?

    @Query("SELECT * FROM life_entries WHERE id = :entryId")
    suspend fun getRaw(entryId: String): LifeEntryEntity?

    @Query("SELECT * FROM life_entries WHERE isDeleted = 0 ORDER BY capturedAt DESC")
    suspend fun getAllActive(): List<LifeEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LifeEntryEntity)

    @Update
    suspend fun update(entry: LifeEntryEntity)

    @Query("UPDATE life_entries SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :entryId")
    suspend fun softDelete(entryId: String, updatedAt: Long)

    @Query(
        "UPDATE life_entries SET summary = :summary, processingState = :state, updatedAt = :updatedAt " +
            "WHERE id = :entryId",
    )
    suspend fun setSummary(entryId: String, summary: String, state: String, updatedAt: Long)

    @Query("UPDATE life_entries SET processingState = :state, updatedAt = :updatedAt WHERE id = :entryId")
    suspend fun setProcessingState(entryId: String, state: String, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryEntityCrossRefs(refs: List<EntryEntityCrossRef>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryTagCrossRefs(refs: List<EntryTagCrossRef>)

    @Query("DELETE FROM entry_tag_cross_ref WHERE entryId = :entryId")
    suspend fun deleteTagCrossRefsForEntry(entryId: String)

    @Query("SELECT COUNT(*) FROM life_entries WHERE isDeleted = 0")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM life_entries WHERE isDeleted = 0 AND capturedAt >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    /** Full-text search over original text and summaries. */
    @Transaction
    @Query(
        "SELECT * FROM life_entries WHERE isDeleted = 0 AND rowid IN " +
            "(SELECT rowid FROM life_entries_fts WHERE life_entries_fts MATCH :match) " +
            "ORDER BY capturedAt DESC",
    )
    suspend fun searchFts(match: String): List<LifeEntryWithRelations>

    @Transaction
    @Query("SELECT * FROM life_entries WHERE isDeleted = 0 AND id IN (:ids) ORDER BY capturedAt DESC")
    suspend fun getByIds(ids: List<String>): List<LifeEntryWithRelations>

    /** Voice notes still waiting for a transcription engine (Whisper backlog). */
    @Query(
        "SELECT DISTINCT le.id FROM life_entries le " +
            "JOIN entry_assets a ON a.entryId = le.id AND a.type = 'AUDIO' " +
            "LEFT JOIN transcripts t ON t.entryId = le.id " +
            "WHERE le.isDeleted = 0 AND t.id IS NULL",
    )
    suspend fun audioEntryIdsWithoutTranscript(): List<String>
}
