package com.vpspilot.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TestStatistics 单元测试。
 *
 * 这些测试可在纯 JVM 环境运行（无需 Android 设备），
 * 是本项目在开发服务器上可实际验证的核心逻辑。
 */
class TestStatisticsTest {

    private fun result(totalMs: Int, success: Boolean = true): TestResult =
        TestResult(
            targetUrl = "https://example.com",
            targetName = "Example",
            mode = TestMode.DIRECT,
            totalMs = totalMs,
            errorType = if (success) null else TestErrorType.TIMEOUT,
            success = success
        )

    @Test
    fun httpFailureIsNotTimeout() {
        val denied = result(10, false).copy(errorType = TestErrorType.HTTP_4XX)
        assertEquals(0.0, TestStatistics.summarize(listOf(denied)).timeoutRate, 0.001)
        assertEquals(0.5, TestStatistics.summarize(listOf(denied, result(0,false))).timeoutRate, 0.001)
    }

    @Test
    fun `空样本返回全零`() {
        val summary = TestStatistics.summarize(emptyList())
        assertEquals(0, summary.samples)
        assertEquals(0.0, summary.avgMs, 0.001)
        assertEquals(0.0, summary.successRate, 0.001)
    }

    @Test
    fun `全部失败时成功率应为零`() {
        val results = listOf(
            result(0, success = false),
            result(0, success = false)
        )
        val summary = TestStatistics.summarize(results)
        assertEquals(2, summary.samples)
        assertEquals(0, summary.successCount)
        assertEquals(0.0, summary.successRate, 0.001)
        assertEquals(1.0, summary.timeoutRate, 0.001)
    }

    @Test
    fun `单一样本的最小最大平均一致`() {
        val summary = TestStatistics.summarize(listOf(result(120)))
        assertEquals(120.0, summary.avgMs, 0.001)
        assertEquals(120, summary.minMs)
        assertEquals(120, summary.maxMs)
        assertEquals(120.0, summary.p50Ms, 0.001)
        assertEquals(1.0, summary.successRate, 0.001)
    }

    @Test
    fun `平均值与极值计算正确`() {
        // 100 + 200 + 300 + 400 = 1000, avg = 250
        val results = listOf(result(100), result(200), result(300), result(400))
        val summary = TestStatistics.summarize(results)

        assertEquals(250.0, summary.avgMs, 0.001)
        assertEquals(100, summary.minMs)
        assertEquals(400, summary.maxMs)
        assertEquals(4, summary.successCount)
    }

    @Test
    fun `P50 对偶数样本取中位插值`() {
        // 已排序 [10, 20, 30, 40]
        // rank = 0.5 * 3 = 1.5 → 20 * 0.5 + 30 * 0.5 = 25
        val results = listOf(result(10), result(20), result(30), result(40))
        val summary = TestStatistics.summarize(results)
        assertEquals(25.0, summary.p50Ms, 0.001)
    }

    @Test
    fun `P95 对尾部敏感`() {
        // 1..100 有序序列，P95 应落在 95 附近
        val results = (1..100).map { result(it) }
        val summary = TestStatistics.summarize(results)

        assertTrue("P95 应 >= P50", summary.p95Ms >= summary.p50Ms)
        assertTrue("P95 应 <= 最大值", summary.p95Ms <= summary.maxMs)
        assertTrue("P95 应接近 95", summary.p95Ms in 94.0..100.0)
    }

    @Test
    fun `抖动为相邻差值的平均绝对值`() {
        // 排序后 [100, 120, 100] → 实际排序 [100, 100, 120]
        // 按采样顺序，两次相邻差都为 20
        val results = listOf(result(100), result(120), result(100))
        val summary = TestStatistics.summarize(results)
        assertEquals(20.0, summary.jitterMs, 0.001)
    }

    @Test
    fun `失败样本不影响延迟统计但计入总数`() {
        val results = listOf(
            result(100),
            result(0, success = false),
            result(200)
        )
        val summary = TestStatistics.summarize(results)

        assertEquals(3, summary.samples)
        assertEquals(2, summary.successCount)
        assertEquals(150.0, summary.avgMs, 0.001)   // 只统计成功的两个
        assertEquals(1.0 / 3.0, summary.timeoutRate, 0.001)
    }

    @Test
    fun `分位数计算边界`() {
        val sorted = listOf(10, 20, 30)
        assertEquals(10.0, TestStatistics.percentile(sorted, 0.0), 0.001)
        assertEquals(30.0, TestStatistics.percentile(sorted, 100.0), 0.001)
        assertEquals(20.0, TestStatistics.percentile(sorted, 50.0), 0.001)
    }
}
