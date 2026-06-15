package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnemosyne.core.database.entity.EventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<EventEntity>)

    @Query("SELECT * FROM events WHERE entryId = :entryId ORDER BY createdAt")
    suspend fun getForEntry(entryId: String): List<EventEntity>

    @Query("SELECT * FROM events ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<EventEntity>>

    @Query("SELECT SUM(durationMinutes) FROM events WHERE type = :type AND createdAt >= :since")
    fun observeDurationSum(type: String, since: Long): Flow<Double?>

    @Query("DELETE FROM events WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}
