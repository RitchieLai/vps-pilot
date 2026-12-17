package com.vpspilot.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vpspilot.data.db.entity.AlertRuleEntity
import com.vpspilot.data.db.entity.LatencyPoint
import com.vpspilot.data.db.entity.MetricPoint
import com.vpspilot.data.db.entity.NetworkTrafficEntity
import com.vpspilot.data.db.entity.QuietHoursEntity
import com.vpspilot.data.db.entity.ServerMetricAggEntity
import com.vpspilot.data.db.entity.TestResultEntity
import com.vpspilot.data.db.entity.TestSessionEntity
import com.vpspilot.data.db.entity.TestTargetEntity
import kotlinx.coroutines.flow.Flow

/**
 * 历史聚合数据 DAO。
 */
@Dao
interface HistoryDao {

    // ── 聚合数据写入 ──

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgg(agg: ServerMetricAggEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAggs(list: List<ServerMetricAggEntity>)

    /**
     * 查询某服务器指定层级、时间范围内的聚合数据（升序，用于图表）。
     */
    @Query(
        """
        SELECT bucket_start AS timestamp, cpu_avg AS cpuAvg, cpu_max AS cpuMax,
               mem_avg AS memAvg, disk_avg AS diskAvg,
               rx_bps_avg AS rxBpsAvg, tx_bps_avg AS txBpsAvg,
               sample_count AS sampleCount
        FROM server_metric_agg
        WHERE server_id = :serverId AND granularity = :granularity
          AND bucket_start >= :from AND bucket_start <= :to
        ORDER BY bucket_start ASC
        """
    )
    suspend fun getMetricSeries(
        serverId: Long,
        granularity: String,
        from: Long,
        to: Long
    ): List<MetricPoint>

    /** 实时观察某服务器最近一段时间的聚合点 */
    @Query(
        """
        SELECT bucket_start AS timestamp, cpu_avg AS cpuAvg, cpu_max AS cpuMax,
               mem_avg AS memAvg, disk_avg AS diskAvg,
               rx_bps_avg AS rxBpsAvg, tx_bps_avg AS txBpsAvg,
               sample_count AS sampleCount
        FROM server_metric_agg
        WHERE server_id = :serverId AND granularity = :granularity AND bucket_start >= :from
        ORDER BY bucket_start ASC
        """
    )
    fun observeMetricSeries(serverId: Long, granularity: String, from: Long): Flow<List<MetricPoint>>

    // ── 分层清理 ──

    @Query("DELETE FROM server_metric_agg WHERE granularity = :granularity AND bucket_start < :cutoff")
    suspend fun deleteAggsBefore(granularity: String, cutoff: Long): Int

    @Query("DELETE FROM server_metric WHERE timestamp < :cutoff")
    suspend fun deleteRawBefore(cutoff: Long): Int

    // ── 网络流量 ──

    @Insert
    suspend fun insertTraffic(t: NetworkTrafficEntity): Long

    @Query(
        """
        SELECT * FROM network_traffic
        WHERE server_id = :serverId AND timestamp >= :from
        ORDER BY timestamp ASC
        """
    )
    suspend fun getTraffic(serverId: Long, from: Long): List<NetworkTrafficEntity>

    // ── 测试目标 ──

    @Query("SELECT * FROM test_target ORDER BY sort_order ASC, id ASC")
    fun observeTargets(): Flow<List<TestTargetEntity>>

    @Query("SELECT * FROM test_target WHERE enabled = 1 ORDER BY sort_order ASC")
    suspend fun getEnabledTargets(): List<TestTargetEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTarget(target: TestTargetEntity): Long

    @Query("UPDATE test_target SET name = :name, url = :url, category = :category, enabled = :enabled WHERE id = :id")
    suspend fun updateTarget(id: Long, name: String, url: String, category: String, enabled: Boolean)

    @Query("DELETE FROM test_target WHERE id = :id AND builtin = 0")
    suspend fun deleteTarget(id: Long): Int

    // ── 测试会话与结果 ──

    @Insert
    suspend fun insertSession(session: TestSessionEntity): Long

    @Query(
        """
        UPDATE test_session
        SET finished_at = :finishedAt, status = :status,
            completed_count = :completed, success_count = :success
        WHERE id = :id
        """
    )
    suspend fun updateSession(
        id: Long, finishedAt: Long, status: String, completed: Int, success: Int
    )

    @Insert
    suspend fun insertResult(result: TestResultEntity): Long

    @Insert
    suspend fun insertResults(results: List<TestResultEntity>)

    @Query(
        """
        SELECT * FROM test_result
        WHERE node_id = :nodeId AND target_id = :targetId AND timestamp >= :from
        ORDER BY timestamp ASC
        """
    )
    suspend fun getResults(nodeId: Long, targetId: Long, from: Long): List<TestResultEntity>

    @Query("SELECT * FROM test_result WHERE session_id = :sessionId ORDER BY timestamp ASC")
    suspend fun getSessionResults(sessionId: Long): List<TestResultEntity>

    /**
     * 延迟历史（按日聚合，用于折线图）。
     * 仅统计成功样本，失败样本不计入平均（但单独记录成功率）。
     */
    @Query(
        """
        SELECT (timestamp / 3600000) * 3600000 AS timestamp,
               AVG(total_ms) AS avgMs,
               COUNT(*) AS sampleCount,
               SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END) * 1.0 / COUNT(*) AS successRate
        FROM test_result
        WHERE node_id = :nodeId AND target_id = :targetId AND timestamp >= :from
        GROUP BY (timestamp / 3600000)
        ORDER BY timestamp ASC
        """
    )
    suspend fun getLatencySeries(
        nodeId: Long, targetId: Long, from: Long
    ): List<LatencyPoint>

    @Query("DELETE FROM test_result WHERE timestamp < :cutoff")
    suspend fun deleteResultsBefore(cutoff: Long): Int

    // ── 告警规则 ──

    @Query("SELECT * FROM alert_rule ORDER BY id ASC")
    fun observeAlertRules(): Flow<List<AlertRuleEntity>>

    @Query("SELECT * FROM alert_rule WHERE enabled = 1")
    suspend fun getEnabledAlertRules(): List<AlertRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlertRule(rule: AlertRuleEntity): Long

    @Query("DELETE FROM alert_rule WHERE id = :id")
    suspend fun deleteAlertRule(id: Long)

    // ── 免打扰时段 ──

    @Query("SELECT * FROM alert_quiet_hours WHERE id = 1")
    suspend fun getQuietHours(): QuietHoursEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setQuietHours(hours: QuietHoursEntity)
}
