package com.vpspilot.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.vpspilot.data.db.entity.AlertEventEntity
import kotlinx.coroutines.flow.Flow

/**
 * 告警事件 DAO。
 */
@Dao
interface AlertEventDao {

    @Insert
    suspend fun insert(event: AlertEventEntity): Long

    @Query("SELECT * FROM alert_event ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<AlertEventEntity>>

    @Query(
        """
        SELECT * FROM alert_event
        WHERE type = :type ORDER BY timestamp DESC LIMIT 1
        """
    )
    suspend fun getLatestByType(type: String): AlertEventEntity?

    @Query("DELETE FROM alert_event WHERE timestamp < :cutoff")
    suspend fun deleteBefore(cutoff: Long): Int
}
