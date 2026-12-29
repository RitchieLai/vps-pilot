package com.vpspilot.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.vpspilot.data.db.entity.AlertEventEntity
import com.vpspilot.data.db.entity.IpHistoryEntity
import com.vpspilot.data.db.entity.NodeEntity
import com.vpspilot.data.db.entity.NodeGroupEntity
import com.vpspilot.data.db.entity.NodeProbeEntity
import com.vpspilot.data.db.entity.ServerEntity
import com.vpspilot.data.db.entity.ServerGroupEntity
import com.vpspilot.data.db.entity.ServerMetricEntity
import com.vpspilot.data.db.entity.SubscriptionEntity
import kotlinx.coroutines.flow.Flow

/**
 * 服务器相关 DAO。
 */
@Dao
interface ServerDao {
    @androidx.room.Delete
    suspend fun removeSelected(rows: List<ServerEntity>): Int

    @Query("UPDATE server SET host_key_fingerprint = NULL WHERE id = :id AND host = :host AND port = :port AND host_key_fingerprint = :expected")
    suspend fun clearVerifiedPin(id: Long, host: String, port: Int, expected: String): Int


    // ---- 服务器 CRUD ----

    @Query("SELECT * FROM server ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM server ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<ServerEntity>

    @Query("SELECT * FROM server WHERE id = :id")
    fun observeById(id: Long): Flow<ServerEntity?>

    @Query("SELECT * FROM server WHERE id = :id")
    suspend fun getById(id: Long): ServerEntity?

    @Query("SELECT * FROM server WHERE group_id = :groupId ORDER BY sortOrder ASC")
    fun observeByGroup(groupId: Long): Flow<List<ServerEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(server: ServerEntity): Long

    @Update
    suspend fun update(server: ServerEntity): Int

    @Query("DELETE FROM server WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE server SET host_key_fingerprint = :fingerprint, updated_at = :now WHERE id = :id")
    suspend fun updateHostKeyFingerprint(id: Long, fingerprint: String, now: Long)

    @Query("UPDATE server SET credential_alias = :alias, updated_at = :now WHERE id = :id")
    suspend fun updateCredentialAlias(id: Long, alias: String, now: Long)

    @Query("SELECT COUNT(*) FROM server")
    suspend fun count(): Int

    // ---- 分组 ----

    @Query("SELECT * FROM server_group ORDER BY sortOrder ASC, id ASC")
    fun observeGroups(): Flow<List<ServerGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: ServerGroupEntity): Long

    @Query("DELETE FROM server_group WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    // ---- 监控指标 ----

    @Insert
    suspend fun insertMetric(metric: ServerMetricEntity): Long

    @Query(
        """
        SELECT * FROM server_metric
        WHERE server_id = :serverId AND timestamp >= :from AND timestamp <= :to
        ORDER BY timestamp ASC
        """
    )
    suspend fun getMetrics(serverId: Long, from: Long, to: Long): List<ServerMetricEntity>

    @Query(
        """
        SELECT * FROM server_metric
        WHERE server_id = :serverId
        ORDER BY timestamp DESC LIMIT 1
        """
    )
    fun observeLatestMetric(serverId: Long): Flow<ServerMetricEntity?>

    @Query(
        """
        SELECT * FROM server_metric
        WHERE server_id = :serverId
        ORDER BY timestamp DESC LIMIT 1
        """
    )
    suspend fun getLatestMetric(serverId: Long): ServerMetricEntity?

    /** 清理超期数据，返回删除行数 */
    @Query("DELETE FROM server_metric WHERE timestamp < :cutoff")
    suspend fun deleteMetricsBefore(cutoff: Long): Int

    // ---- 告警 ----

    @Insert
    suspend fun insertAlert(alert: AlertEventEntity): Long

    @Query("SELECT * FROM alert_event ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentAlerts(limit: Int = 50): Flow<List<AlertEventEntity>>

    @Query("DELETE FROM alert_event WHERE timestamp < :cutoff")
    suspend fun deleteAlertsBefore(cutoff: Long): Int

    /** 删除服务器时一并清理其指标（外键已设 CASCADE，此处为显式保险） */
    @Transaction
    suspend fun deleteServerCascade(id: Long) {
        deleteById(id)
    }
}

/**
 * 节点相关 DAO。
 */
@Dao
interface NodeDao {
    @androidx.room.Delete
    suspend fun removeSelected(rows: List<NodeEntity>): Int


    @Query("SELECT * FROM node ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<NodeEntity>>

    @Query("SELECT * FROM node ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<NodeEntity>

    @Query("SELECT * FROM node WHERE id = :id")
    fun observeById(id: Long): Flow<NodeEntity?>

    @Query("SELECT * FROM node WHERE id = :id")
    suspend fun getById(id: Long): NodeEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(node: NodeEntity): Long

    @Update
    suspend fun update(node: NodeEntity): Int

    @Query("DELETE FROM node WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM node")
    suspend fun count(): Int

    @Query("SELECT * FROM node WHERE server = :host AND port = :port LIMIT 1")
    suspend fun findByEndpoint(host: String, port: Int): NodeEntity?

    // ---- 分组 ----

    @Query("SELECT * FROM node_group ORDER BY sortOrder ASC, id ASC")
    fun observeGroups(): Flow<List<NodeGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: NodeGroupEntity): Long

    // ---- 测速记录 ----

    @Insert
    suspend fun insertProbe(probe: NodeProbeEntity): Long

    @Query(
        """
        SELECT * FROM node_probe
        WHERE node_id = :nodeId AND timestamp >= :from
        ORDER BY timestamp DESC
        """
    )
    suspend fun getProbes(nodeId: Long, from: Long): List<NodeProbeEntity>

    @Query(
        """
        SELECT * FROM node_probe
        WHERE timestamp >= :from ORDER BY timestamp DESC LIMIT :limit
        """
    )
    fun observeRecentProbes(from: Long, limit: Int = 200): Flow<List<NodeProbeEntity>>

    @Query("DELETE FROM node_probe WHERE timestamp < :cutoff")
    suspend fun deleteProbesBefore(cutoff: Long): Int

    // ---- 订阅 ----

    @Query("SELECT * FROM subscription ORDER BY id ASC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(sub: SubscriptionEntity): Long

    @Query("DELETE FROM subscription WHERE id = :id")
    suspend fun deleteSubscription(id: Long)

    @Query("UPDATE subscription SET last_updated = :now WHERE id = :id")
    suspend fun updateSubscriptionTime(id: Long, now: Long)
}

/**
 * 出口 IP 历史 DAO。
 */
@Dao
interface IpHistoryDao {

    @Insert
    suspend fun insert(record: IpHistoryEntity): Long

    @Query("SELECT * FROM ip_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<IpHistoryEntity>>

    @Query(
        """
        SELECT * FROM ip_history
        WHERE mode = :mode ORDER BY timestamp DESC LIMIT 1
        """
    )
    suspend fun getLatest(mode: String): IpHistoryEntity?

    @Query("DELETE FROM ip_history WHERE timestamp < :cutoff")
    suspend fun deleteBefore(cutoff: Long): Int
}
