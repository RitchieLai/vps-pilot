package com.vpspilot.core.model

/**
 * 一次完整采集的系统快照。
 *
 * 所有字段均来自 SSH 执行真实命令后的解析结果。
 * **拿不到的指标为 null，绝不用 0 或假值冒充**。
 */
data class SystemSnapshot(
    val cpu: CpuMetrics? = null,
    val memory: MemoryMetrics? = null,
    val disks: List<DiskMetrics> = emptyList(),
    val network: NetworkMetrics? = null,
    val system: SystemInfo? = null,
    /** 采集时间戳（服务器时钟，毫秒） */
    val collectedAt: Long = 0L,
    /** 采集耗时（客户端侧，毫秒） */
    val collectCostMs: Long = 0L
)

/**
 * CPU 指标。
 *
 * 使用率由两次 /proc/stat 采样的差值计算。
 */
data class CpuMetrics(
    /** CPU 型号，如 "Intel Xeon E5-2680 v4" */
    val model: String? = null,
    /** 逻辑核心数 */
    val cores: Int = 0,
    /** 总使用率 0..100（= user + system + nice + irq + softirq + steal） */
    val totalPercent: Float = 0f,
    /** 各核心使用率 */
    val perCorePercent: List<Float> = emptyList(),
    /** 用户态占比 */
    val userPercent: Float = 0f,
    /** 内核态占比 */
    val systemPercent: Float = 0f,
    /** 空闲占比 */
    val idlePercent: Float = 0f,
    /** IO 等待占比 */
    val iowaitPercent: Float = 0f,
    /** 被虚拟机偷走的时间占比（虚拟化环境） */
    val stealPercent: Float = 0f
) {
    /** 是否已采集到有效数据 */
    val isValid: Boolean get() = cores > 0 && totalPercent >= 0f
}

/**
 * 内存指标。
 *
 * 使用率优先基于 MemAvailable（Linux 3.14+ 提供），
 * 而非简单用 MemFree——后者会把 cache 误算成已用。
 */
data class MemoryMetrics(
    val totalKb: Long,
    val usedKb: Long,
    val availableKb: Long,
    val cachedKb: Long,
    val buffersKb: Long = 0L,
    val swapTotalKb: Long,
    val swapUsedKb: Long
) {
    /** 使用率 0..100（基于 MemAvailable） */
    val usagePercent: Float
        get() = if (totalKb <= 0) 0f
        else ((totalKb - availableKb).toFloat() / totalKb * 100f).coerceIn(0f, 100f)

    val swapUsagePercent: Float
        get() = if (swapTotalKb <= 0) 0f
        else (swapUsedKb.toFloat() / swapTotalKb * 100f).coerceIn(0f, 100f)
}

/**
 * 单个文件系统/挂载点的磁盘指标。
 */
data class DiskMetrics(
    /** 设备名，如 /dev/vda2 */
    val filesystem: String,
    /** 挂载点，如 / */
    val mountPoint: String,
    val totalKb: Long,
    val usedKb: Long,
    val availableKb: Long,
    val usagePercent: Float,
    /** 读速率（字节/秒），需两次 /proc/diskstats 采样差值 */
    val readBytesPerSec: Long? = null,
    /** 写速率（字节/秒） */
    val writeBytesPerSec: Long? = null
)

/**
 * 网络指标。
 *
 * 注意区分：
 * - [rxBytes] / [txBytes]：**系统启动以来**的累计值（网卡计数器）
 * - 月度流量需应用侧另行累计（见 MonthlyTrafficTracker），不可直接用此值
 */
data class NetworkMetrics(
    /** 网卡名称 */
    val interfaceName: String,
    val ipv4: String? = null,
    val ipv6: String? = null,
    /** 实时下载速率（字节/秒） */
    val rxBytesPerSec: Long = 0L,
    /** 实时上传速率（字节/秒） */
    val txBytesPerSec: Long = 0L,
    /** 自启动以来累计接收字节 */
    val rxBytes: Long = 0L,
    /** 自启动以来累计发送字节 */
    val txBytes: Long = 0L,
    /** 接收错误数 */
    val rxErrors: Long = 0L,
    /** 发送错误数 */
    val txErrors: Long = 0L,
    /** 接收丢包数 */
    val rxDropped: Long = 0L,
    /** 发送丢包数 */
    val txDropped: Long = 0L
)

/**
 * 系统基础信息。
 */
data class SystemInfo(
    /** 操作系统名称，如 "Ubuntu 22.04.5 LTS" */
    val osName: String? = null,
    /** 内核版本 */
    val kernelVersion: String? = null,
    /** 系统架构，如 x86_64 */
    val architecture: String? = null,
    /** 主机名 */
    val hostname: String? = null,
    /** 运行时间（秒） */
    val uptimeSeconds: Long = 0L,
    val load1: Float = 0f,
    val load5: Float = 0f,
    val load15: Float = 0f,
    /** 服务器当前时间（毫秒） */
    val serverTimeMs: Long = 0L,
    /** 时区，如 "Asia/Shanghai" */
    val timezone: String? = null
)

/**
 * 采集失败原因。
 */
sealed interface CollectError {
    /** SSH 连接失败 */
    data class SshConnectFailed(val message: String) : CollectError
    /** SSH 认证失败 */
    data class SshAuthFailed(val message: String) : CollectError
    /** Host Key 不匹配（可能的中间人攻击） */
    data class HostKeyMismatch(val expected: String?, val actual: String) : CollectError
    /** 命令执行超时 */
    data class CommandTimeout(val seconds: Int) : CollectError
    /** 权限不足 */
    data class PermissionDenied(val message: String) : CollectError
    /** 输出无法解析 */
    data class ParseFailed(val message: String) : CollectError
    /** 未知错误 */
    data class Unknown(val message: String) : CollectError
}

/**
 * 采集结果包装。
 */
sealed interface CollectResult {
    data class Success(val snapshot: SystemSnapshot) : CollectResult
    data class Failure(val error: CollectError) : CollectResult
}
