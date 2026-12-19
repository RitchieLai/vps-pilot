package com.vpspilot.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 服务器分组。
 */
@Entity(tableName = "server_group")
data class ServerGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sortOrder: Int = 0
)

/**
 * VPS 服务器配置。
 *
 * ⚠️ 安全：此表**不含任何明文凭据**。
 * 密码 / 私钥 / 口令 一律加密存于 Keystore 支持的存储，
 * 此处仅保存 [credentialAlias] 用于检索。
 */
@Entity(
    tableName = "server",
    foreignKeys = [
        ForeignKey(
            entity = ServerGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("group_id")]
)
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val alias: String,
    val host: String,
    val port: Int = 22,
    val username: String,

    /** AuthType 名称：PASSWORD / PRIVATE_KEY */
    val authType: String,

    /** Keystore 别名；明文凭据不在此表 */
    @ColumnInfo(name = "credential_alias")
    val credentialAlias: String,

    /** 首次连接时固定的 Host Key SHA-256 指纹 */
    @ColumnInfo(name = "host_key_fingerprint")
    val hostKeyFingerprint: String? = null,

    @ColumnInfo(name = "group_id")
    val groupId: Long? = null,

    /** 排序权重 */
    val sortOrder: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 服务器监控采样。
 *
 * 复合索引 (server_id, timestamp) 支持按服务器 + 时间范围查询曲线数据。
 */
@Entity(
    tableName = "server_metric",
    foreignKeys = [
        ForeignKey(
            entity = ServerEntity::class,
            parentColumns = ["id"],
            childColumns = ["server_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["server_id", "timestamp"])]
)
data class ServerMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    @ColumnInfo(name = "server_id")
    val serverId: Long,

    val timestamp: Long,

    @ColumnInfo(name = "cpu_percent")
    val cpuPercent: Float,

    @ColumnInfo(name = "mem_used_kb")
    val memUsedKb: Long,

    @ColumnInfo(name = "mem_total_kb")
    val memTotalKb: Long,

    @ColumnInfo(name = "swap_used_kb")
    val swapUsedKb: Long = 0,

    @ColumnInfo(name = "swap_total_kb")
    val swapTotalKb: Long = 0,

    @ColumnInfo(name = "disk_used_kb")
    val diskUsedKb: Long = 0,

    @ColumnInfo(name = "disk_total_kb")
    val diskTotalKb: Long = 0,

    val load1: Float = 0f,
    val load5: Float = 0f,
    val load15: Float = 0f,

    @ColumnInfo(name = "uptime_sec")
    val uptimeSec: Long = 0,

    @ColumnInfo(name = "rx_bytes")
    val rxBytes: Long = 0,

    @ColumnInfo(name = "tx_bytes")
    val txBytes: Long = 0,

    @ColumnInfo(name = "ssh_latency_ms")
    val sshLatencyMs: Int = 0
) {
    /** 内存使用率（由用量与总量推导，不单独存储） */
    val memUsagePercent: Float
        get() = if (memTotalKb > 0) memUsedKb.toFloat() / memTotalKb * 100f else 0f

    /** 磁盘使用率 */
    val diskUsagePercent: Float
        get() = if (diskTotalKb > 0) diskUsedKb.toFloat() / diskTotalKb * 100f else 0f

    /** Swap 使用率 */
    val swapUsagePercent: Float
        get() = if (swapTotalKb > 0) swapUsedKb.toFloat() / swapTotalKb * 100f else 0f
}

/**
 * 节点分组。
 */
@Entity(tableName = "node_group")
data class NodeGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sortOrder: Int = 0
)

/**
 * 代理节点配置。
 *
 * ⚠️ 安全：UUID / 密码存于 Keystore，此表仅存 [credentialAlias]。
 * REALITY 公钥与 shortId 属公开信息，可明文保存。
 */
@Entity(
    tableName = "node",
    foreignKeys = [
        ForeignKey(
            entity = NodeGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("group_id")]
)
data class NodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,

    /** VLESS / HYSTERIA2 / TROJAN / SHADOWSOCKS / TUIC */
    val protocol: String,

    /** TCP / WS / GRPC */
    val transport: String = "TCP",

    /** NONE / TLS / REALITY */
    val security: String = "NONE",

    val server: String,
    val port: Int,

    @ColumnInfo(name = "credential_alias")
    val credentialAlias: String,

    val sni: String? = null,

    @ColumnInfo(name = "reality_public_key")
    val realityPublicKey: String? = null,

    @ColumnInfo(name = "reality_short_id")
    val realityShortId: String? = null,

    @ColumnInfo(name = "reality_fingerprint")
    val realityFingerprint: String = "chrome",

    @ColumnInfo(name = "ws_path")
    val wsPath: String? = null,

    @ColumnInfo(name = "ws_host")
    val wsHost: String? = null,

    @ColumnInfo(name = "grpc_service_name")
    val grpcServiceName: String? = null,
    val vlessFlow: String? = null,

    @ColumnInfo(name = "allow_insecure")
    val allowInsecure: Boolean = false,

    @ColumnInfo(name = "port_hopping")
    val portHopping: String? = null,

    @ColumnInfo(name = "up_mbps")
    val upMbps: Int = 0,

    @ColumnInfo(name = "down_mbps")
    val downMbps: Int = 0,

    @ColumnInfo(name = "group_id")
    val groupId: Long? = null,

    val sortOrder: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 测速历史记录。
 */
@Entity(
    tableName = "node_probe",
    foreignKeys = [
        ForeignKey(
            entity = NodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["node_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["node_id", "timestamp"]), Index("timestamp")]
)
data class NodeProbeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    /** null 表示直连测试 */
    @ColumnInfo(name = "node_id")
    val nodeId: Long? = null,

    @ColumnInfo(name = "target_url")
    val targetUrl: String,

    @ColumnInfo(name = "target_name")
    val targetName: String,

    /** DIRECT / VIA_NODE / VIA_VPS */
    val mode: String,

    val timestamp: Long,

    @ColumnInfo(name = "dns_ms")
    val dnsMs: Int? = null,

    @ColumnInfo(name = "connect_ms")
    val connectMs: Int? = null,

    @ColumnInfo(name = "tls_ms")
    val tlsMs: Int? = null,

    @ColumnInfo(name = "ttfb_ms")
    val ttfbMs: Int? = null,

    @ColumnInfo(name = "total_ms")
    val totalMs: Int,

    @ColumnInfo(name = "status_code")
    val statusCode: Int? = null,

    val success: Boolean,

    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null
)

/**
 * 出口 IP 历史。
 */
@Entity(
    tableName = "ip_history",
    indices = [Index("timestamp"), Index(value = ["mode", "ip_address"])]
)
data class IpHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    val timestamp: Long,

    /** DIRECT / VPN */
    val mode: String,

    @ColumnInfo(name = "ip_address")
    val ipAddress: String,

    val asn: String? = null,
    val isp: String? = null,
    val country: String? = null,
    val city: String? = null
)

/**
 * 告警事件记录。
 */
@Entity(tableName = "alert_event", indices = [Index("timestamp")])
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    val timestamp: Long,

    /** SERVER_OFFLINE / CPU_HIGH / MEMORY_HIGH / DISK_LOW / VPN_DISCONNECTED / LATENCY_DEGRADED */
    val type: String,

    /** 关联实体 id（服务器或节点） */
    @ColumnInfo(name = "target_id")
    val targetId: Long? = null,

    val severity: String,

    val message: String,

    /** 是否已通知用户 */
    val notified: Boolean = false
)

/**
 * 订阅源。
 */
@Entity(tableName = "subscription")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,

    /** 订阅地址（可能含 token，属敏感信息） */
    @ColumnInfo(name = "url_alias")
    val urlAlias: String,

    @ColumnInfo(name = "last_updated")
    val lastUpdated: Long = 0,

    @ColumnInfo(name = "update_interval_hours")
    val updateIntervalHours: Int = 24,

    val enabled: Boolean = true
)
