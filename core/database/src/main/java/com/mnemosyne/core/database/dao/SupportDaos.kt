package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnemosyne.core.database.entity.CheckInEntity
import com.mnemosyne.core.database.entity.DailySummaryEntity
import com.mnemosyne.core.database.entity.GraphEdgeEntity
import com.mnemosyne.core.database.entity.GraphNodeEntity
import com.mnemosyne.core.database.entity.TagEntity
import com.mnemosyne.core.database.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {

    @Query("SELECT * FROM users LIMIT 1")
    suspend fun getUser(): UserEntity?

    @Query("SELECT * FROM users LIMIT 1")
    fun observeUser(): Flow<UserEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(user: UserEntity)
}

@Dao
interface CheckInDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(checkIn: CheckInEntity)

    @Query("SELECT * FROM check_ins WHERE createdAt >= :since ORDER BY createdAt DESC")
    fun observeSince(since: Long): Flow<List<CheckInEntity>>

    @Query("DELETE FROM check_ins WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}

@Dao
interface SummaryDao {

    @Query("SELECT * FROM daily_summaries WHERE epochDay = :epochDay LIMIT 1")
    suspend fun getByDay(epochDay: Long): DailySummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: DailySummaryEntity)

    @Query("SELECT * FROM daily_summaries ORDER BY epochDay DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DailySummaryEntity>>
}

@Dao
interface TagDao {

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity)
}

@Dao
interface GraphDao {

    @Query("DELETE FROM graph_nodes")
    suspend fun clearNodes()

    @Query("DELETE FROM graph_edges")
    suspend fun clearEdges()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNodes(nodes: List<GraphNodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEdges(edges: List<GraphEdgeEntity>)

    @Query("SELECT * FROM graph_nodes")
    suspend fun getNodes(): List<GraphNodeEntity>

    @Query("SELECT * FROM graph_edges")
    suspend fun getEdges(): List<GraphEdgeEntity>
}
