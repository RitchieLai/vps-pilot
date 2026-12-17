package com.vpspilot.data.net

import com.vpspilot.core.model.TestErrorType
import com.vpspilot.core.model.TestMode
import com.vpspilot.core.model.TestResult
import com.vpspilot.data.net.timing.StageTimingListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 单次网站访问测速执行器。
 *
 * 两种模式（需求要求）：
 * - **Cold Test**：每次用全新连接池，避免复用影响结果
 * - **Warm Test**：允许连接复用，模拟连续使用体验
 *
 * 所有耗时用 OkHttp EventListener 采集（单调时钟）。
 */
class WebsiteTester(
    /** 是否允许连接复用（Warm Test） */
    private val allowReuse: Boolean = false,
    private val connectTimeoutMs: Long = 8_000,
    private val readTimeoutMs: Long = 12_000,
    /** 可选：代理（用于「经节点测速」） */
    private val proxy: java.net.Proxy? = null
) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(readTimeoutMs + 3_000, TimeUnit.MILLISECONDS)
            // Cold Test：连接池不保留连接
            .connectionPool(
                if (allowReuse) ConnectionPool(5, 5, TimeUnit.MINUTES)
                else ConnectionPool(0, 1, TimeUnit.SECONDS)
            )
            .retryOnConnectionFailure(false)
            .followRedirects(true)
            .apply {
                if (proxy != null) proxy(proxy)
            }
            .build()
    }

    /**
     * 测试一个 URL。
     *
     * @param url 目标地址
     * @param name 显示名
     * @param mode 测试模式
     * @param nodeId 节点 id（经代理时）
     * @param protocol 节点协议
     * @param networkType 当前网络类型
     */
    suspend fun test(
        url: String,
        name: String,
        mode: TestMode,
        nodeId: Long? = null,
        protocol: String? = null,
        networkType: String? = null,
        serverId: Long? = null
    ): TestResult = withContext(Dispatchers.IO) {

        val listener = StageTimingListener()
        val request = try {
            Request.Builder()
                // 禁用缓存：防止命中缓存导致测出「零延迟」（需求要求）
                .cacheControl(okhttp3.CacheControl.Builder().noCache().build())
                .header("User-Agent", "VPSPilot/1.0")
                .url(url)
                .build()
        } catch (e: IllegalArgumentException) {
            // URL 非法
            return@withContext TestResult(
                nodeId = nodeId, serverId = serverId,
                targetUrl = url, targetName = name, mode = mode,
                totalMs = 0, success = false,
                errorType = TestErrorType.UNKNOWN,
                errorMessage = e.message ?: "URL 无效",
                networkType = networkType, protocol = protocol
            )
        }

        val c = client.newBuilder().eventListener(listener).build()

        try {
            val response = c.newCall(request).execute()
            val code = response.code
            val size = response.use { resp ->
                val stream = resp.body.byteStream()
                val buffer = ByteArray(8192)
                var read = 0L
                while (read < 65536L) {
                    val n = stream.read(buffer, 0, minOf(buffer.size, (65536L - read).toInt()))
                    if (n <= 0) break
                    read += n
                }
                read
            }
            listener.addResponseBytes(size)
            run {
                val timings = listener.result()
                val httpErr = ErrorClassifier.classifyHttpStatus(code)

                TestResult(
                    nodeId = nodeId, serverId = serverId,
                    targetUrl = url, targetName = name, mode = mode,
                    timestamp = System.currentTimeMillis(),
                    dnsMs = timings.dnsMs,
                    connectMs = timings.connectMs,
                    tlsMs = timings.tlsMs,
                    ttfbMs = timings.ttfbMs,
                    totalMs = timings.totalMs,
                    statusCode = code,
                    responseSize = size,
                    redirectCount = timings.redirectCount,
                    // 收到响应即算网络可达；但应用层可用性由 isServiceUsable 判断
                    success = httpErr == null,
                    reachable = ErrorClassifier.isReachable(code),
                    errorType = httpErr,
                    errorMessage = httpErr?.let { "HTTP $code" },
                    networkType = networkType,
                    protocol = protocol
                )
            }
        } catch (e: IOException) {
            val timings = listener.result()
            val type = ErrorClassifier.classify(e, isProxy = proxy != null)

            TestResult(
                nodeId = nodeId, serverId = serverId,
                targetUrl = url, targetName = name, mode = mode,
                timestamp = System.currentTimeMillis(),
                dnsMs = timings.dnsMs,
                connectMs = timings.connectMs,
                tlsMs = timings.tlsMs,
                ttfbMs = timings.ttfbMs,
                totalMs = timings.totalMs,
                statusCode = null,
                success = false,
                reachable = false,
                errorType = type,
                errorMessage = e.message ?: type.displayName,
                networkType = networkType,
                protocol = protocol
            )
        }
    }
}
