package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnemosyne.core.database.entity.EntityAliasEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EntityAliasDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(alias: EntityAliasEntity): Long

    @Query("SELECT * FROM entity_aliases WHERE aliasKey = :aliasKey")
    suspend fun getByAliasKey(aliasKey: String): EntityAliasEntity?

    @Query("SELECT * FROM entity_aliases WHERE entityId = :entityId ORDER BY createdAt")
    suspend fun getForEntity(entityId: String): List<EntityAliasEntity>

    @Query("SELECT * FROM entity_aliases WHERE entityId = :entityId ORDER BY createdAt")
    fun observeForEntity(entityId: String): Flow<List<EntityAliasEntity>>

    @Query("SELECT * FROM entity_aliases")
    suspend fun getAll(): List<EntityAliasEntity>

    @Query("DELETE FROM entity_aliases WHERE id = :id")
    suspend fun deleteById(id: String)

    /** Re-points the aliases of a merged entity to its canonical survivor. */
    @Query("UPDATE entity_aliases SET entityId = :newEntityId WHERE entityId = :oldEntityId")
    suspend fun retarget(oldEntityId: String, newEntityId: String)

    @Query("DELETE FROM entity_aliases WHERE entityId = :entityId")
    suspend fun deleteForEntity(entityId: String)
}
