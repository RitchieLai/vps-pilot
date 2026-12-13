package com.vpspilot.core.model

/**
 * 测速模式。
 * 三个来源对应需求中的 A / B / C 三类测试。
 */
enum class TestMode {
    /** A. 手机直连目标网站（绕过 VPN） */
    DIRECT,

    /** B. 手机经指定代理节点访问目标网站 */
    VIA_NODE,

    /** C. 由 VPS 自身访问目标网站（经 SSH 执行） */
    VIA_VPS
}

/**
 * 单次网络测试的完整分阶段耗时。
 *
 * 所有时间单位为毫秒。null 表示该阶段未发生
 * （例如 HTTP 明文请求无 TLS 握手）。
 */
data class TestResult(
    val id: Long = 0L,
    /** 来源节点 id；DIRECT / VIA_VPS 时为 null */
    val nodeId: Long? = null,
    /** VIA_VPS 模式下的服务器 id */
    val serverId: Long? = null,
    val targetUrl: String,
    val targetName: String,
    val mode: TestMode,
    val timestamp: Long = System.currentTimeMillis(),

    val dnsMs: Int? = null,
    val connectMs: Int? = null,
    val tlsMs: Int? = null,
    val ttfbMs: Int? = null,
    val totalMs: Int,
    val statusCode: Int? = null,
    val success: Boolean,
    val errorMessage: String? = null
)

/**
 * 一组同类测试的统计摘要。
 * 由 [TestStatistics] 根据样本列表计算得出。
 */
data class TestSummary(
    val samples: Int,
    val successCount: Int,
    val avgMs: Double,
    val minMs: Int,
    val maxMs: Int,
    val p50Ms: Double,
    val p95Ms: Double,
    /** 相邻样本延迟差的平均绝对值 */
    val jitterMs: Double,
    val timeoutRate: Double
) {
    val successRate: Double
        get() = if (samples > 0) successCount.toDouble() / samples else 0.0
}

/**
 * 统计计算工具。
 *
 * 纯 Kotlin 实现，不依赖任何第三方库，便于单元测试。
 */
object TestStatistics {

    /**
     * 根据样本计算统计摘要。
     *
     * @param results 按时间顺序排列的测试结果
     * @return 摘要；样本为空时返回全零
     */
    fun summarize(results: List<TestResult>): TestSummary {
        if (results.isEmpty()) {
            return TestSummary(0, 0, 0.0, 0, 0, 0.0, 0.0, 0.0, 0.0)
        }

        val successful = results.filter { it.success }
        if (successful.isEmpty()) {
            return TestSummary(
                samples = results.size,
                successCount = 0,
                avgMs = 0.0, minMs = 0, maxMs = 0,
                p50Ms = 0.0, p95Ms = 0.0, jitterMs = 0.0,
                timeoutRate = 1.0
            )
        }

        val latencies = successful.map { it.totalMs }.sorted()
        val n = latencies.size

        val avg = latencies.average()
        val jitter = if (n < 2) 0.0 else {
            latencies.zipWithNext { a, b -> kotlin.math.abs(b - a) }.average()
        }

        return TestSummary(
            samples = results.size,
            successCount = successful.size,
            avgMs = avg,
            minMs = latencies.first(),
            maxMs = latencies.last(),
            p50Ms = percentile(latencies, 50.0),
            p95Ms = percentile(latencies, 95.0),
            jitterMs = jitter,
            timeoutRate = (results.size - successful.size).toDouble() / results.size
        )
    }

    /**
     * 线性插值分位数。
     *
     * @param sorted 已升序排列的数值列表（非空）
     * @param p 百分位，取值 0..100
     */
    fun percentile(sorted: List<Int>, p: Double): Double {
        require(sorted.isNotEmpty()) { "样本不能为空" }
        if (sorted.size == 1) return sorted[0].toDouble()

        val rank = (p / 100.0) * (sorted.size - 1)
        val lower = rank.toInt()
        val upper = kotlin.math.min(lower + 1, sorted.size - 1)
        val frac = rank - lower

        return sorted[lower] * (1 - frac) + sorted[upper] * frac
    }
}
