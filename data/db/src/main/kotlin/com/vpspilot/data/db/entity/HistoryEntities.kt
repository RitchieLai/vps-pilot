package com.vpspilot.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 监控数据的聚合层级。
 *
 * 分层存储策略（需求要求）：
 * - RAW    原始高频，保留 24 小时
 * - MINUTE 分钟级聚合，保留 7 天
 * - HOUR   小时级聚合，保留 90 天
 * - DAY    日级聚合，保留 1 年
 */
enum class Granularity(val bucketMs: Long) {
    RAW(0L),
    MINUTE(60_000L),
    HOUR(3_600_000L),
    DAY(86_400_000L)
}

/**
 * 服务器监控聚合数据。
 *
 * 与 [ServerMetricEntity]（原始采样）互补：
 * - 原始表存每次采集的完整指标（24 小时）
 * - 本表存桶聚合（均值/最大），覆盖更长时间跨度
 *
 * 设计要点：用 `bucket_start` 作为桶起点，配合
 * `(server_id, granularity, bucket_start)` 唯一索引。
 */
@Entity(
    tableName = "server_metric_agg",
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["server_id", "granularity", "bucket_start"],
            unique = true
        )
    ]
)
data class ServerMetricAggEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    @ColumnInfo(name = "server_id")
    val serverId: Long,

    /** Granularity 名称：MINUTE / HOUR / DAY */
    val granularity: String,

    /** 桶起始时间戳（毫秒） */
    @ColumnInfo(name = "bucket_start")
    val bucketStart: Long,

    /** 该桶内的样本数 */
    @ColumnInfo(name = "sample_count")
    val sampleCount: Int,

    @ColumnInfo(name = "cpu_avg")
    val cpuAvg: Float,
    @ColumnInfo(name = "cpu_max")
    val cpuMax: Float,

    @ColumnInfo(name = "mem_avg")
    val memAvg: Float,
    @ColumnInfo(name = "mem_max")
    val memMax: Float,

    @ColumnInfo(name = "disk_avg")
    val diskAvg: Float,
    @ColumnInfo(name = "disk_max")
    val diskMax: Float,

    /** 上下行速率均值（字节/秒） */
    @ColumnInfo(name = "rx_bps_avg")
    val rxBpsAvg: Long = 0,
    @ColumnInfo(name = "tx_bps_avg")
    val txBpsAvg: Long = 0,

    /** 上下行流量增量（字节） */
    @ColumnInfo(name = "rx_bytes_delta")
    val rxBytesDelta: Long = 0,
    @ColumnInfo(name = "tx_bytes_delta")
    val txBytesDelta: Long = 0
)

/**
 * 网络流量明细（按时间桶累计）。
 *
 * 用于「上传流量 / 下载流量」历史曲线。
 * 与网卡累计值不同，这里记录的是**区间增量**。
 */
@Entity(
    tableName = "network_traffic",
    indices = [Index("timestamp")]
)
data class NetworkTrafficEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    /** 关联服务器；null 表示本机流量 */
    @ColumnInfo(name = "server_id")
    val serverId: Long? = null,

    /** 来源：NODE / VPS / LOCAL */
    val scope: String,

    val timestamp: Long,

    /** 网卡名 */
    @ColumnInfo(name = "interface_name")
    val interfaceName: String? = null,

    @ColumnInfo(name = "rx_bytes")
    val rxBytes: Long,
    @ColumnInfo(name = "tx_bytes")
    val txBytes: Long,

    /** 该区间时长（毫秒），用于换算速率 */
    @ColumnInfo(name = "interval_ms")
    val intervalMs: Long
)

/**
 * 测试目标网站（用户可增删改）。
 */
@Entity(
    tableName = "test_target",
    indices = [Index(value = ["url"], unique = true)]
)
data class TestTargetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    /** 显示名，如 "ChatGPT" */
    val name: String,

    /** 测试 URL */
    val url: String,

    /** 分组：AI / Google / 开发 / 社交 / 流媒体 / 基础网络 */
    val category: String = "其他",

    /** 是否启用 */
    val enabled: Boolean = true,

    /** 排序 */
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,

    /** 是否内置（内置项不允许删除，只能禁用） */
    val builtin: Boolean = false
)

/**
 * 一次测试会话（批量测速的父记录）。
 *
 * 例如「测试 5 个节点 × 8 个网站，每项 3 次」为一次会话。
 */
@Entity(
    tableName = "test_session",
    indices = [Index("started_at")]
)
data class TestSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    @ColumnInfo(name = "started_at")
    val startedAt: Long,

    @ColumnInfo(name = "finished_at")
    val finishedAt: Long? = null,

    /** RUNNING / COMPLETED / CANCELLED / FAILED */
    val status: String = "RUNNING",

    /** 设计的总测试数 */
    @ColumnInfo(name = "total_count")
    val totalCount: Int = 0,

    /** 已完成数 */
    @ColumnInfo(name = "completed_count")
    val completedCount: Int = 0,

    /** 成功数 */
    @ColumnInfo(name = "success_count")
    val successCount: Int = 0,

    /** 测试模式：DIRECT / VIA_NODE / VIA_VPS */
    val mode: String = "VIA_NODE",

    /** 每项重复次数 */
    @ColumnInfo(name = "repeat_count")
    val repeatCount: Int = 1,

    /** 触发的节点 id 列表（逗号分隔） */
    @ColumnInfo(name = "node_ids")
    val nodeIds: String? = null,

    /** 触发的站点 id 列表 */
    @ColumnInfo(name = "target_ids")
    val targetIds: String? = null
)

/**
 * 单条测试结果明细。
 */
@Entity(
    tableName = "test_result",
    indices = [
        Index(value = ["session_id"]),
        Index(value = ["node_id", "timestamp"]),
        Index(value = ["target_id", "timestamp"]),
        Index("timestamp")
    ]
)
data class TestResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    @ColumnInfo(name = "session_id")
    val sessionId: Long? = null,

    /** 节点 id；DIRECT 时为 null */
    @ColumnInfo(name = "node_id")
    val nodeId: Long? = null,

    @ColumnInfo(name = "target_id")
    val targetId: Long? = null,

    /** VPS 测速时的服务器 id */
    @ColumnInfo(name = "server_id")
    val serverId: Long? = null,

    /** DIRECT / VIA_NODE / VIA_VPS / VPS_PING */
    val mode: String,

    val timestamp: Long,

    // ── 分阶段耗时（毫秒，null 表示不可观测）──
    @ColumnInfo(name = "dns_ms")
    val dnsMs: Int? = null,
    @ColumnInfo(name = "connect_ms")
    val connectMs: Int? = null,
    @ColumnInfo(name = "tls_ms")
    val tlsMs: Int? = null,
    /** 代理协商耗时 */
    @ColumnInfo(name = "proxy_negotiation_ms")
    val proxyNegotiationMs: Int? = null,
    @ColumnInfo(name = "ttfb_ms")
    val ttfbMs: Int? = null,
    @ColumnInfo(name = "total_ms")
    val totalMs: Int,

    @ColumnInfo(name = "status_code")
    val statusCode: Int? = null,
    @ColumnInfo(name = "response_size")
    val responseSize: Long? = null,
    @ColumnInfo(name = "redirect_count")
    val redirectCount: Int? = null,

    /** 是否成功（网络层 + 应用层都成功才为 true） */
    val success: Boolean,

    /** 错误类型：DNS_FAIL / TCP_FAIL / TLS_FAIL / TIMEOUT / PROXY_AUTH / HTTP_5XX ... */
    @ColumnInfo(name = "error_type")
    val errorType: String? = null,

    /** 网络类型：WIFI / CELLULAR / ETHERNET */
    @ColumnInfo(name = "network_type")
    val networkType: String? = null,

    /** 协议（节点测速时记录） */
    val protocol: String? = null
)

/**
 * 告警规则（用户可配置）。
 */
@Entity(tableName = "alert_rule")
data class AlertRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    /** 规则类型：SERVER_OFFLINE / CPU_HIGH / MEMORY_HIGH ... */
    val type: String,

    /** 是否启用 */
    val enabled: Boolean = true,

    /** 阈值（百分比或次数，依类型而定） */
    val threshold: Float = 0f,

    /** 连续满足次数（如连续 3 次失败） */
    @ColumnInfo(name = "consecutive_count")
    val consecutiveCount: Int = 1,

    /** 冷却时间（分钟） */
    @ColumnInfo(name = "cooldown_min")
    val cooldownMin: Int = 30,

    /** 是否发送恢复通知 */
    @ColumnInfo(name = "notify_on_recovery")
    val notifyOnRecovery: Boolean = true,

    /** 关联的服务器/节点 id（可空 = 全局规则） */
    @ColumnInfo(name = "target_id")
    val targetId: Long? = null
)

/**
 * 告警静默时段（夜间免打扰）。
 */
@Entity(tableName = "alert_quiet_hours")
data class QuietHoursEntity(
    @PrimaryKey val id: Int = 1,
    val enabled: Boolean = false,
    /** 起始小时 0..23 */
    @ColumnInfo(name = "start_hour")
    val startHour: Int = 23,
    @ColumnInfo(name = "end_hour")
    val endHour: Int = 7
)

/**
 * 聚合查询结果（用于历史曲线）。
 */
data class MetricPoint(
    val timestamp: Long,
    val cpuAvg: Float,
    val cpuMax: Float,
    val memAvg: Float,
    val diskAvg: Float,
    val rxBpsAvg: Long,
    val txBpsAvg: Long,
    val sampleCount: Int
)

/**
 * 延迟历史点。
 */
data class LatencyPoint(
    val timestamp: Long,
    val avgMs: Double,
    val sampleCount: Int,
    val successRate: Double
)
