package com.vpspilot.core.model

/**
 * 测速模式。
 * 三个来源对应需求中的 A / B / C 三类测试。
 */
enum class TestMode {
    /** 手机到 VPS 的基础连接质量（TCP 握手 / SSH 延迟） */
    VPS_PING,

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

    // ── 分阶段耗时（null 表示该阶段不可观测，**绝不用 0 冒充**）──
    val dnsMs: Int? = null,
    val connectMs: Int? = null,
    val tlsMs: Int? = null,
    /** 代理协商耗时（仅经代理时可能观测到） */
    val proxyNegotiationMs: Int? = null,
    val ttfbMs: Int? = null,
    val totalMs: Int,

    val statusCode: Int? = null,
    /** 响应体字节数 */
    val responseSize: Long? = null,
    /** 重定向次数 */
    val redirectCount: Int? = null,

    val success: Boolean,

    /** 错误类型（见 [TestErrorType]）；success 为 true 时为 null */
    val errorType: TestErrorType? = null,
    val errorMessage: String? = null,

    /** 测试时所处网络类型：WIFI / CELLULAR / OTHER */
    val networkType: String? = null,
    /** 节点协议（经代理时记录） */
    val protocol: String? = null,
    /** 仅测「网络可达性」时可为 false 而 success 仍为 true（如 HTTP 403） */
    val reachable: Boolean = success
) {
    /** 是否为 HTTP 层错误（有响应但状态码异常） */
    val isHttpError: Boolean
        get() = errorType == TestErrorType.HTTP_4XX || errorType == TestErrorType.HTTP_5XX
}

/**
 * 测试失败/异常类型。
 *
 * 需求要求区分：DNS 失败 / TCP 失败 / TLS 失败 / 超时 / 代理认证 /
 * HTTP 3xx/4xx/5xx / 其他。
 */
enum class TestErrorType(val displayName: String) {
    DNS_FAIL("DNS 解析失败"),
    TCP_FAIL("TCP 连接失败"),
    TLS_FAIL("TLS 握手失败"),
    TIMEOUT("请求超时"),
    PROXY_AUTH("代理认证失败"),
    HTTP_4XX("HTTP 4xx"),
    HTTP_5XX("HTTP 5xx"),
    TOO_MANY_REDIRECTS("重定向过多"),
    UNKNOWN("其他错误")
}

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

        val timeoutFraction = results.count { it.errorType == TestErrorType.TIMEOUT }.toDouble() / results.size
        val successful = results.filter { it.success }
        if (successful.isEmpty()) {
            return TestSummary(
                samples = results.size,
                successCount = 0,
                avgMs = 0.0, minMs = 0, maxMs = 0,
                p50Ms = 0.0, p95Ms = 0.0, jitterMs = 0.0,
                timeoutRate = timeoutFraction
            )
        }

        val latencies = successful.map { it.totalMs }.sorted()
        val n = latencies.size

        val avg = latencies.average()
        val jitter = if (n < 2) 0.0 else {
            successful.zipWithNext { a, b -> kotlin.math.abs(b.totalMs - a.totalMs) }.average()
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
            timeoutRate = timeoutFraction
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
