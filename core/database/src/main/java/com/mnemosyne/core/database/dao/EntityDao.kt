package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.mnemosyne.core.database.entity.KnowledgeEntityEntity
import com.mnemosyne.core.database.relation.EntityMentionRow
import com.mnemosyne.core.database.relation.EntityWithMentions
import kotlinx.coroutines.flow.Flow

@Dao
interface EntityDao {

    @Query("SELECT * FROM knowledge_entities WHERE isArchived = 0 ORDER BY mentionCount DESC")
    fun observeAll(): Flow<List<KnowledgeEntityEntity>>

    @Query("SELECT * FROM knowledge_entities WHERE isArchived = 0 AND type = :type ORDER BY mentionCount DESC")
    fun observeByType(type: String): Flow<List<KnowledgeEntityEntity>>

    @Query("SELECT * FROM knowledge_entities WHERE isArchived = 0")
    suspend fun getAll(): List<KnowledgeEntityEntity>

    @Query("SELECT * FROM knowledge_entities WHERE id = :id")
    suspend fun getById(id: String): KnowledgeEntityEntity?

    @Query("SELECT * FROM knowledge_entities WHERE canonicalKey = :canonicalKey")
    suspend fun getByCanonicalKey(canonicalKey: String): KnowledgeEntityEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: KnowledgeEntityEntity): Long

    @Update
    suspend fun update(entity: KnowledgeEntityEntity)

    @Query(
        "SELECT e.*, COUNT(x.entryId) AS mentions FROM knowledge_entities e " +
            "JOIN entry_entity_cross_ref x ON e.id = x.entityId " +
            "JOIN life_entries le ON le.id = x.entryId " +
            "WHERE le.isDeleted = 0 AND e.isArchived = 0 " +
            "AND (:type IS NULL OR e.type = :type) " +
            "AND (:since IS NULL OR le.capturedAt >= :since) " +
            "GROUP BY e.id ORDER BY mentions DESC LIMIT :limit",
    )
    suspend fun topMentioned(type: String?, since: Long?, limit: Int): List<EntityWithMentions>

    @Query(
        "SELECT e.*, COUNT(x.entryId) AS mentions FROM knowledge_entities e " +
            "JOIN entry_entity_cross_ref x ON e.id = x.entityId " +
            "JOIN life_entries le ON le.id = x.entryId " +
            "WHERE le.isDeleted = 0 AND e.isArchived = 0 " +
            "AND (:type IS NULL OR e.type = :type) " +
            "GROUP BY e.id ORDER BY mentions DESC LIMIT :limit",
    )
    fun observeTopMentioned(type: String?, limit: Int): Flow<List<EntityWithMentions>>

    @Query("DELETE FROM knowledge_entities WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Moves mention provenance to the surviving entity of a merge; duplicates collapse. */
    @Query("UPDATE OR IGNORE entry_entity_cross_ref SET entityId = :newEntityId WHERE entityId = :oldEntityId")
    suspend fun retargetCrossRefs(oldEntityId: String, newEntityId: String)

    @Query("DELETE FROM entry_entity_cross_ref WHERE entityId = :entityId")
    suspend fun deleteCrossRefs(entityId: String)

    @Query("SELECT entityId FROM entry_entity_cross_ref WHERE entryId = :entryId")
    suspend fun entityIdsForEntry(entryId: String): List<String>

    @Query("DELETE FROM entry_entity_cross_ref WHERE entryId = :entryId")
    suspend fun deleteCrossRefsForEntry(entryId: String)

    @Query("SELECT COUNT(*) FROM entry_entity_cross_ref WHERE entityId = :entityId")
    suspend fun crossRefCount(entityId: String): Int

    @Query(
        "UPDATE knowledge_entities SET mentionCount = " +
            "CASE WHEN mentionCount > 1 THEN mentionCount - 1 ELSE 1 END WHERE id = :entityId",
    )
    suspend fun decrementMentionCount(entityId: String)

    /**
     * Full mention history (entity, capture time) for active entities of the
     * given types. Feeds the inference engine's cadence/disappearance scan.
     */
    @Query(
        "SELECT x.entityId AS entityId, le.capturedAt AS capturedAt FROM entry_entity_cross_ref x " +
            "JOIN knowledge_entities e ON e.id = x.entityId " +
            "JOIN life_entries le ON le.id = x.entryId " +
            "WHERE le.isDeleted = 0 AND e.isArchived = 0 AND e.type IN (:types)",
    )
    suspend fun mentionTimestamps(types: List<String>): List<EntityMentionRow>

    /** Entries that mention any entity of the given types (for filtered search). */
    @Query(
        "SELECT DISTINCT x.entryId FROM entry_entity_cross_ref x " +
            "JOIN knowledge_entities e ON e.id = x.entityId WHERE e.type IN (:types)",
    )
    suspend fun entryIdsForEntityTypes(types: List<String>): List<String>
}
