package com.vpspilot.data.db.retention

import com.vpspilot.data.db.entity.Granularity
import com.vpspilot.data.db.entity.ServerMetricAggEntity
import com.vpspilot.data.db.entity.ServerMetricEntity
import java.util.concurrent.TimeUnit

/**
 * 分层保留策略配置。
 *
 * 需求建议值（用户可修改）：
 * - 原始数据：24 小时
 * - 分钟聚合：7 天
 * - 小时聚合：90 天
 * - 日聚合：1 年
 */
data class RetentionPolicy(
    val rawHours: Int = 24,
    val minuteDays: Int = 7,
    val hourDays: Int = 90,
    val dayDays: Int = 365
) {
    /**
     * 某层级数据的过期时间戳（早于此值的应删除）。
     */
    fun cutoffFor(granularity: Granularity, nowMs: Long): Long = when (granularity) {
        Granularity.RAW -> nowMs - TimeUnit.HOURS.toMillis(rawHours.toLong())
        Granularity.MINUTE -> nowMs - TimeUnit.DAYS.toMillis(minuteDays.toLong())
        Granularity.HOUR -> nowMs - TimeUnit.DAYS.toMillis(hourDays.toLong())
        Granularity.DAY -> nowMs - TimeUnit.DAYS.toMillis(dayDays.toLong())
    }

    /**
     * 时间范围对应应使用的聚合层级。
     *
     * 数据密度与显示宽度的平衡：
     * - 1 小时内 → RAW（最细）
     * - 6 小时 → MINUTE
     * - 24 小时 → MINUTE
     * - 7 天 → HOUR
     * - 30 天 → HOUR
     * - 1 年 → DAY
     */
    fun granularityFor(rangeMs: Long): Granularity = when {
        rangeMs <= TimeUnit.HOURS.toMillis(1) -> Granularity.RAW
        rangeMs <= TimeUnit.DAYS.toMillis(1) -> Granularity.MINUTE
        rangeMs <= TimeUnit.DAYS.toMillis(30) -> Granularity.HOUR
        else -> Granularity.DAY
    }
}

/**
 * 时间范围预设（历史图表用）。
 */
enum class TimeRange(
    val displayName: String,
    val durationMs: Long
) {
    HOUR_1("最近 1 小时", TimeUnit.HOURS.toMillis(1)),
    HOUR_6("最近 6 小时", TimeUnit.HOURS.toMillis(6)),
    HOUR_24("最近 24 小时", TimeUnit.DAYS.toMillis(1)),
    DAY_7("最近 7 天", TimeUnit.DAYS.toMillis(7)),
    DAY_30("最近 30 天", TimeUnit.DAYS.toMillis(30));

    fun startMs(nowMs: Long): Long = nowMs - durationMs
}

/**
 * 聚合器：把原始采样压成时间桶。
 *
 * 纯函数，可单元测试。这是历史数据正确性的核心。
 */
object MetricAggregator {

    /**
     * 把原始采样按桶聚合。
     *
     * 对每个桶计算：样本数、CPU/内存/磁盘 的均值与最大值、
     * 速率均值、流量增量。
     *
     * @param samples 原始采样（须按 timestamp 升序）
     * @param bucketMs 桶大小（毫秒）
     * @param serverId 归属服务器
     */
    fun aggregate(
        samples: List<ServerMetricEntity>,
        bucketMs: Long,
        serverId: Long,
        granularity: Granularity
    ): List<ServerMetricAggEntity> {
        if (samples.isEmpty() || bucketMs <= 0) return emptyList()

        // 按桶起点分组
        val buckets = samples.groupBy { (it.timestamp / bucketMs) * bucketMs }

        // ⚠️ 计数器增量必须跨桶连续累加：
        // 若只在桶内求差，桶内仅 1 个样本时会得到 0，跨桶的真实增量全部丢失。
        // 因此先把每个样本相对前一个样本的增量算好，再按桶汇总。
        val rxPerSample = deltaPerSample(samples) { it.rxBytes }
        val txPerSample = deltaPerSample(samples) { it.txBytes }

        return buckets.entries.sortedBy { it.key }.map { (bucketStart, list) ->
            val n = list.size

            val cpuValues = list.map { it.cpuPercent }
            val memValues = list.map { it.memUsagePercent }
            val diskValues = list.map { it.diskUsagePercent }

            // 该桶内各样本的增量之和
            val rxDelta = list.sumOf { s -> rxPerSample[s.timestamp] ?: 0L }
            val txDelta = list.sumOf { s -> txPerSample[s.timestamp] ?: 0L }

            val spanMs = (list.maxOf { it.timestamp } - list.minOf { it.timestamp })
                .coerceAtLeast(1L)

            val rxBpsAvg = if (spanMs > 0) (rxDelta * 1000L / spanMs) else 0L
            val txBpsAvg = if (spanMs > 0) (txDelta * 1000L / spanMs) else 0L

            ServerMetricAggEntity(
                serverId = serverId,
                granularity = granularity.name,
                bucketStart = bucketStart,
                sampleCount = n,
                cpuAvg = cpuValues.average().toFloat(),
                cpuMax = cpuValues.maxOrNull() ?: 0f,
                memAvg = memValues.average().toFloat(),
                memMax = memValues.maxOrNull() ?: 0f,
                diskAvg = diskValues.average().toFloat(),
                diskMax = diskValues.maxOrNull() ?: 0f,
                rxBpsAvg = rxBpsAvg,
                txBpsAvg = txBpsAvg,
                rxBytesDelta = rxDelta,
                txBytesDelta = txDelta
            )
        }
    }

    /**
     * 计算每个样本相对前一个样本的增量。
     *
     * **正确处理计数器归零（服务器重启）**：
     * 若 curr < prev，说明计数器被重置，该段增量为 0（不计入，也不产生负值）。
     *
     * @return timestamp → 增量（首样本无前驱，不在 map 中）
     */
    private fun deltaPerSample(
        samples: List<ServerMetricEntity>,
        selector: (ServerMetricEntity) -> Long
    ): Map<Long, Long> {
        val result = HashMap<Long, Long>(samples.size)
        for (i in 1 until samples.size) {
            val prev = selector(samples[i - 1])
            val curr = selector(samples[i])
            val delta = curr - prev
            // 负差值视为计数器归零，计 0
            result[samples[i].timestamp] = if (delta > 0) delta else 0L
        }
        return result
    }
}

/**
 * 数据完整性标记。
 *
 * 需求明确要求：**未能采样的时间段必须显示数据缺失，
 * 不得将缺失数据标记为服务器离线**。
 */
enum class DataGapReason(val displayName: String) {
    /** 服务器不可达（SSH 连不上） */
    SERVER_UNREACHABLE("服务器不可达"),
    /** 手机自身未联网 */
    PHONE_OFFLINE("手机未联网"),
    /** 手机后台任务未执行（系统限制） */
    TASK_NOT_EXECUTED("后台任务未执行"),
    /** SSH 认证失败 */
    AUTH_FAILED("认证失败"),
    /** 监控权限不足 */
    PERMISSION_DENIED("权限不足");

    val isServerFault: Boolean
        get() = this == SERVER_UNREACHABLE
}

/**
 * 历史曲线上的一个数据点（含缺失标记）。
 */
data class ChartPoint(
    val timestamp: Long,
    /** null 表示该时段无数据（缺失），**不是 0** */
    val value: Float?,
    val gapReason: DataGapReason? = null
)
