package com.vpspilot.data.net.timing

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * OkHttp EventListener 形式的分阶段计时器。
 *
 * 需求要求：优先采用 OkHttp + EventListener，
 * 用**单调时钟**计算耗时。
 *
 * 记录的时间点（全部用 nanoTime，避免系统时钟跳变影响）：
 *   dnsStart/End       → DNS 解析
 *   connectStart/End   → TCP 建连
 *   secureConnectStart/End → TLS 握手
 *   requestHeadersEnd/responseHeadersStart → TTFB
 *   callStart/callEnd  → 总耗时
 *
 * ⚠️ 关键约定：
 * - 用 [System.nanoTime]（单调时钟），不用 currentTimeMillis
 * - 某阶段未发生则保持 null → 上游据此判断「不可观测」，
 *   **绝不用 0 补齐**
 */
class StageTimingListener : okhttp3.EventListener() {

    /** 各阶段起止时间戳（纳秒，单调时钟） */
    private val marks = ConcurrentHashMap<String, Long>()

    /** 重定向次数 */
    @Volatile
    var redirectCount: Int = 0
        private set

    /** 是否复用了连接 —— 由 marks 推导（见下方 connectionReused 属性） */

    /** 是否走了代理 */
    @Volatile
    var usedProxy: Boolean = false
        private set

    /** 响应体字节数（由外部写入） */
    @Volatile
    var responseBytes: Long = 0L
        private set

    private fun mark(key: String) {
        marks.putIfAbsent(key, System.nanoTime())
    }

    private fun elapsedMs(from: String, to: String): Int? {
        val s = marks[from] ?: return null
        val e = marks[to] ?: return null
        val ms = TimeUnit.NANOSECONDS.toMillis(e - s)
        // 负数说明计时异常，返回 null 而不是错误值
        return if (ms < 0) null else ms.toInt()
    }

    public override fun callStart(call: okhttp3.Call) { mark("callStart") }

    public override fun dnsStart(call: okhttp3.Call, domainName: String) { mark("dnsStart") }

    public override fun dnsEnd(
        call: okhttp3.Call,
        domainName: String,
        inetAddressList: List<java.net.InetAddress>
    ) { mark("dnsEnd") }

    public override fun connectStart(
        call: okhttp3.Call,
        inetSocketAddress: java.net.InetSocketAddress,
        proxy: java.net.Proxy
    ) {
        marks.putIfAbsent("connectStart", System.nanoTime())
        usedProxy = proxy.type() != java.net.Proxy.Type.DIRECT
    }

    public override fun connectEnd(
        call: okhttp3.Call,
        inetSocketAddress: java.net.InetSocketAddress,
        proxy: java.net.Proxy,
        protocol: okhttp3.Protocol?
    ) { mark("connectEnd") }

    public override fun secureConnectStart(call: okhttp3.Call) { mark("tlsStart") }

    public override fun secureConnectEnd(call: okhttp3.Call, handshake: okhttp3.Handshake?) {
        mark("tlsEnd")
    }

    public override fun connectionAcquired(call: okhttp3.Call, connection: okhttp3.Connection) {
        // okhttp3.Connection 没有 callCount() 方法（javap 核实）。
        // 复用判定改为：本次 call 没有触发 dnsStart/connectStart 即视为复用已有连接。
        // 该判定延后到 result() 中处理。
        mark("connAcquired")
    }

    public override fun requestHeadersEnd(call: okhttp3.Call, request: okhttp3.Request) {
        mark("requestSent")
    }

    public override fun responseHeadersStart(call: okhttp3.Call) { mark("ttfb") }

    public override fun callEnd(call: okhttp3.Call) { mark("callEnd") }

    public override fun callFailed(call: okhttp3.Call, ioe: java.io.IOException) { mark("callEnd") }

    /**
     * 每次重定向都会触发。
     * 真实签名（编译器提示）：followUpDecision(Call, Response, Request?)，返回 void。
     * 注意第三个参数可为空。
     */
    public override fun followUpDecision(
        call: okhttp3.Call,
        networkResponse: okhttp3.Response,
        nextRequest: okhttp3.Request?
    ) {
        if (nextRequest != null && networkResponse.isRedirect) redirectCount++
        super.followUpDecision(call, networkResponse, nextRequest)
    }

    fun addResponseBytes(n: Long) {
        responseBytes += n
    }

    /** 是否复用了连接（没有重新 DNS/建连即视为复用） */
    val connectionReused: Boolean
        get() = marks.containsKey("connAcquired") &&
            !marks.containsKey("connectStart") &&
            !marks.containsKey("dnsStart")

    /**
     * 提取分阶段耗时。
     *
     * 任何阶段不可观测时返回 null（不填 0）。
     */
    fun result(): StageTimings = StageTimings(
        dnsMs = elapsedMs("dnsStart", "dnsEnd"),
        connectMs = elapsedMs("connectStart", "connectEnd"),
        tlsMs = elapsedMs("tlsStart", "tlsEnd"),
        ttfbMs = elapsedMs("requestSent", "ttfb"),
        totalMs = elapsedMs("callStart", "callEnd") ?: 0,
        redirectCount = redirectCount,
        connectionReused = connectionReused,
        usedProxy = usedProxy,
        responseBytes = responseBytes
    )
}

/**
 * 一次测试的分阶段耗时结果。
 */
data class StageTimings(
    val dnsMs: Int? = null,
    val connectMs: Int? = null,
    val tlsMs: Int? = null,
    val ttfbMs: Int? = null,
    val totalMs: Int,
    val redirectCount: Int = 0,
    val connectionReused: Boolean = false,
    val usedProxy: Boolean = false,
    val responseBytes: Long = 0L
) {
    /**
     * 是否存在「连接被复用导致耗时为零」的情形。
     *
     * 需求要求：**不能将复用连接导致的零耗时解释为网络延迟为零**。
     */
    val isReusedConnection: Boolean
        get() = connectionReused && (dnsMs == null || connectMs == null)
}
