package com.vpspilot.data.net.dns

/**
 * 一次 DNS 解析的结果。
 */
data class DnsLookupResult(
    val hostname: String,
    val ipv4: List<String> = emptyList(),
    val ipv6: List<String> = emptyList(),
    /** 解析耗时（毫秒）；失败时为 null */
    val elapsedMs: Int? = null,
    val success: Boolean,
    val errorMessage: String? = null,
    /** 是否走了代理 DNS（无法从 Android API 直接观测时为 null） */
    val usedProxyDns: Boolean? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * DNS 诊断器。
 *
 * 需求支持：
 * - 目标域名 A 记录
 * - 目标域名 AAAA 记录
 * - DNS 解析耗时
 * - DNS 查询错误
 * - 可观测的解析路径
 *
 * ⚠️ 诚实性说明：
 * Android 的 InetAddress API **不暴露**「走的是哪个 DNS 服务器」，
 * 因此 `usedProxyDns` 保持 null —— **不编造**。
 */
class DnsDiagnostics(
    /** 注入解析器，便于测试 */
    private val resolver: suspend (String) -> Array<java.net.InetAddress> =
        { host -> java.net.InetAddress.getAllByName(host) }
) {

    /**
     * 解析域名。
     *
     * @param hostname 目标域名
     */
    suspend fun lookup(hostname: String): DnsLookupResult {
        val start = System.nanoTime()
        return try {
            val addresses = resolver(hostname)
            val elapsed = ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(0)

            val v4 = addresses.mapNotNull {
                runCatching { it.hostAddress }
                    .getOrNull()
                    ?.takeIf { a -> a.contains('.') }
            }.distinct()

            val v6 = addresses.mapNotNull {
                runCatching { it.hostAddress }
                    .getOrNull()
                    ?.takeIf { a -> a.contains(':') }
            }.distinct()

            DnsLookupResult(
                hostname = hostname,
                ipv4 = v4,
                ipv6 = v6,
                elapsedMs = elapsed,
                success = addresses.isNotEmpty()
            )
        } catch (e: Exception) {
            DnsLookupResult(
                hostname = hostname,
                success = false,
                errorMessage = e.message ?: "解析失败"
            )
        }
    }

    /**
     * 批量解析多个域名。
     */
    suspend fun lookupAll(hostnames: List<String>): List<DnsLookupResult> =
        hostnames.map { lookup(it) }

    /**
     * 从系统的 network 信息里取当前 DNS 服务器。
     *
     * 注：Android 上通过 ConnectivityManager 或 LinkProperties 获取，
     * 需 Context。此方法只是数据模型，实际采集在 Android 侧完成。
     */
    data class SystemDnsInfo(
        val servers: List<String>,
        val searchDomains: List<String> = emptyList()
    )
}
