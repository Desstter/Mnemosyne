package com.mnemosyne.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnemosyne.core.database.entity.MetricEntity
import com.mnemosyne.core.database.relation.MetricPointRow
import kotlinx.coroutines.flow.Flow

@Dao
interface MetricDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(metric: MetricEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(metrics: List<MetricEntity>)

    @Query("SELECT * FROM metrics WHERE recordedAt >= :since ORDER BY recordedAt")
    suspend fun getAllSince(since: Long): List<MetricEntity>

    @Query("SELECT recordedAt, value FROM metrics WHERE `key` = :key AND recordedAt >= :since ORDER BY recordedAt")
    suspend fun seriesSince(key: String, since: Long): List<MetricPointRow>

    @Query("SELECT recordedAt, value FROM metrics WHERE `key` = :key AND recordedAt >= :since ORDER BY recordedAt")
    fun observeSeriesSince(key: String, since: Long): Flow<List<MetricPointRow>>

    @Query("SELECT AVG(value) FROM metrics WHERE `key` = :key AND recordedAt >= :since")
    fun observeAvgSince(key: String, since: Long): Flow<Double?>

    @Query("SELECT SUM(value) FROM metrics WHERE `key` = :key AND recordedAt >= :since")
    fun observeSumSince(key: String, since: Long): Flow<Double?>

    @Query("SELECT * FROM metrics WHERE `key` = :key AND recordedAt >= :since ORDER BY recordedAt")
    fun observeByKeySince(key: String, since: Long): Flow<List<MetricEntity>>

    @Query("DELETE FROM metrics WHERE sourceEntryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}
