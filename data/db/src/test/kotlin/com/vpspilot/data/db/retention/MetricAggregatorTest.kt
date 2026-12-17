package com.vpspilot.data.db.retention

import com.vpspilot.data.db.entity.Granularity
import com.vpspilot.data.db.entity.ServerMetricEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MetricAggregator 单元测试。
 *
 * 重点验证：
 * - 桶分组正确
 * - 均值 / 最大值计算
 * - **服务器重启导致的计数器归零处理**（需求明确要求）
 * - 空输入 / 边界
 */
class MetricAggregatorTest {

    private fun sample(
        ts: Long,
        cpu: Float = 10f,
        memUsed: Long = 1_000,
        memTotal: Long = 4_000,
        diskUsed: Long = 5_000,
        diskTotal: Long = 10_000,
        rx: Long = 0,
        tx: Long = 0
    ) = ServerMetricEntity(
        serverId = 1L,
        timestamp = ts,
        cpuPercent = cpu,
        memUsedKb = memUsed,
        memTotalKb = memTotal,
        diskUsedKb = diskUsed,
        diskTotalKb = diskTotal,
        rxBytes = rx,
        txBytes = tx
    )

    @Test
    fun `空样本返回空列表`() {
        val result = MetricAggregator.aggregate(emptyList(), 60_000, 1L, Granularity.MINUTE)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `单桶内正确计算均值与最大值`() {
        val samples = listOf(
            sample(0, cpu = 10f),
            sample(20_000, cpu = 30f),
            sample(40_000, cpu = 20f)
        )
        val result = MetricAggregator.aggregate(samples, 60_000, 1L, Granularity.MINUTE)

        assertEquals(1, result.size)
        val agg = result[0]
        assertEquals(3, agg.sampleCount)
        assertEquals(20f, agg.cpuAvg, 0.01f)   // (10+30+20)/3
        assertEquals(30f, agg.cpuMax, 0.01f)
    }

    @Test
    fun `跨桶正确分组`() {
        // 0~59999 属于桶0，60000~119999 属于桶60000
        val samples = listOf(
            sample(0, cpu = 10f),
            sample(30_000, cpu = 10f),
            sample(60_000, cpu = 50f),
            sample(90_000, cpu = 50f)
        )
        val result = MetricAggregator.aggregate(samples, 60_000, 1L, Granularity.MINUTE)

        assertEquals(2, result.size)
        assertEquals(0L, result[0].bucketStart)
        assertEquals(60_000L, result[1].bucketStart)
        assertEquals(10f, result[0].cpuAvg, 0.01f)
        assertEquals(50f, result[1].cpuAvg, 0.01f)
    }

    @Test
    fun `计数器归零_服务器重启时跳过负差值`() {
        // 模拟：正常增长 → 重启归零 → 继续增长
        val samples = listOf(
            sample(0, rx = 1_000),
            sample(60_000, rx = 2_000),
            sample(120_000, rx = 100),    // 重启，计数器归零
            sample(180_000, rx = 600)
        )
        val result = MetricAggregator.aggregate(samples, 60_000, 1L, Granularity.MINUTE)

        // 每段各一桶
        assertEquals(4, result.size)

        // 桶0：只有 1 个样本，无相邻差值 → 增量 0
        assertEquals(0L, result[0].rxBytesDelta)

        // 桶1：2000 - 1000 = 1000
        assertEquals(1_000L, result[1].rxBytesDelta)

        // 桶2：100 - 2000 = -1900（负值）→ 跳过，记为 0
        assertEquals(0L, result[2].rxBytesDelta)

        // 桶3：600 - 100 = 500
        assertEquals(500L, result[3].rxBytesDelta)
    }

    @Test
    fun `同桶内计数器归零不影响其他桶`() {
        val samples = listOf(
            sample(0, rx = 5_000),
            sample(10_000, rx = 6_000),
            sample(20_000, rx = 100),     // 重启归零（仍在同一桶）
            sample(30_000, rx = 400)
        )
        val result = MetricAggregator.aggregate(samples, 60_000, 1L, Granularity.MINUTE)

        assertEquals(1, result.size)
        // 增量 6000-5000=1000（正向）+ 100-6000 跳过 + 400-100=300
        assertEquals(1_300L, result[0].rxBytesDelta)
    }

    @Test
    fun `内存与磁盘使用率由实体推导`() {
        val s = sample(0, memUsed = 2_000, memTotal = 4_000, diskUsed = 8_000, diskTotal = 10_000)
        assertEquals(50f, s.memUsagePercent, 0.01f)
        assertEquals(80f, s.diskUsagePercent, 0.01f)
    }

    @Test
    fun `总量为零时不产生除零异常`() {
        val s = sample(0, memUsed = 100, memTotal = 0, diskUsed = 100, diskTotal = 0)
        assertEquals(0f, s.memUsagePercent, 0.01f)
        assertEquals(0f, s.diskUsagePercent, 0.01f)
    }

    @Test
    fun `保留策略的过期时间正确`() {
        val policy = RetentionPolicy()
        val now = 1_700_000_000_000L

        // 原始数据 24 小时
        assertEquals(now - 24 * 3_600_000L, policy.cutoffFor(Granularity.RAW, now))
        // 分钟聚合 7 天
        assertEquals(now - 7 * 86_400_000L, policy.cutoffFor(Granularity.MINUTE, now))
        // 小时聚合 90 天
        assertEquals(now - 90 * 86_400_000L, policy.cutoffFor(Granularity.HOUR, now))
        // 日聚合 365 天
        assertEquals(now - 365 * 86_400_000L, policy.cutoffFor(Granularity.DAY, now))
    }

    @Test
    fun `时间范围对应的聚合层级选择正确`() {
        val policy = RetentionPolicy()
        val hour = 3_600_000L
        val day = 86_400_000L

        assertEquals(Granularity.RAW, policy.granularityFor(hour))
        assertEquals(Granularity.MINUTE, policy.granularityFor(6 * hour))
        assertEquals(Granularity.MINUTE, policy.granularityFor(24 * hour))
        assertEquals(Granularity.HOUR, policy.granularityFor(7 * day))
        assertEquals(Granularity.HOUR, policy.granularityFor(30 * day))
        // 超过 30 天走日聚合
        assertEquals(Granularity.DAY, policy.granularityFor(365 * day))
    }

    @Test
    fun `自定义保留期限生效`() {
        val custom = RetentionPolicy(rawHours = 6, minuteDays = 3)
        val now = 1_700_000_000_000L
        assertEquals(now - 6 * 3_600_000L, custom.cutoffFor(Granularity.RAW, now))
        assertEquals(now - 3 * 86_400_000L, custom.cutoffFor(Granularity.MINUTE, now))
    }
}
