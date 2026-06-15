package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.mnemosyne.core.database.entity.RelationshipEntity
import com.mnemosyne.core.database.entity.RelationshipObservationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RelationshipDao {

    @Query(
        "SELECT * FROM relationships WHERE sourceEntityId = :sourceId " +
            "AND targetEntityId = :targetId AND type = :type",
    )
    suspend fun getByTriple(sourceId: String, targetId: String, type: String): RelationshipEntity?

    @Query("SELECT * FROM relationships WHERE id = :id")
    suspend fun getById(id: String): RelationshipEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(relationship: RelationshipEntity): Long

    @Update
    suspend fun update(relationship: RelationshipEntity)

    @Query("SELECT * FROM relationships WHERE sourceEntityId = :entityId OR targetEntityId = :entityId")
    suspend fun getForEntity(entityId: String): List<RelationshipEntity>

    @Query("SELECT * FROM relationships WHERE entryId = :entryId")
    suspend fun getForEntry(entryId: String): List<RelationshipEntity>

    @Query("SELECT * FROM relationships")
    suspend fun getAll(): List<RelationshipEntity>

    @Query("DELETE FROM relationships WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM relationships WHERE sourceEntityId = :entityId OR targetEntityId = :entityId")
    suspend fun countForEntity(entityId: String): Int

    @Query("DELETE FROM relationships WHERE sourceEntityId = :entityId OR targetEntityId = :entityId")
    suspend fun deleteForEntity(entityId: String)

    @Query("SELECT * FROM relationships")
    fun observeAll(): Flow<List<RelationshipEntity>>

    // --- Per-entry provenance (relationship_observations) ---

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertObservation(observation: RelationshipObservationEntity)

    @Query("SELECT * FROM relationship_observations WHERE entryId = :entryId")
    suspend fun getObservationsForEntry(entryId: String): List<RelationshipObservationEntity>

    @Query("DELETE FROM relationship_observations WHERE entryId = :entryId")
    suspend fun deleteObservationsForEntry(entryId: String)

    @Query("DELETE FROM relationship_observations WHERE relationshipId = :relationshipId")
    suspend fun deleteObservationsForRelationship(relationshipId: String)

    @Query("SELECT COUNT(*) FROM relationship_observations WHERE relationshipId = :relationshipId")
    suspend fun countObservations(relationshipId: String): Int

    @Query("SELECT entryId FROM relationship_observations WHERE relationshipId = :relationshipId LIMIT 1")
    suspend fun anyObservationEntryId(relationshipId: String): String?
}
