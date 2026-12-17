package com.vpspilot.data.net.diagnostics

import com.vpspilot.data.net.ErrorClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * 网站诊断的分步结果。
 *
 * 需求要求按以下顺序展示：
 * 域名解析 → 网络连接 → TLS → HTTPS 响应 → 状态码 → 重定向 → 服务限制提示
 *
 * 每一步都记录**事实**，诊断建议只能基于能观察到的事实。
 */
data class SiteDiagnosis(
    val host: String,

    // 1. DNS
    val dnsOk: Boolean = false,
    val dnsAddresses: List<String> = emptyList(),
    val dnsError: String? = null,

    // 2. TCP 连接
    val tcpOk: Boolean = false,
    val tcpError: String? = null,

    // 3. TLS
    val tlsOk: Boolean = false,
    val tlsError: String? = null,
    /** TLS 证书主体 */
    val certSubject: String? = null,
    /** 证书签发者 */
    val certIssuer: String? = null,
    /** 证书过期时间戳 */
    val certNotAfter: Long? = null,

    // 4. HTTPS 响应
    val httpsOk: Boolean = false,
    val httpStatus: Int? = null,
    val redirectLocation: String? = null,
    val httpsError: String? = null,

    val checkedAt: Long = System.currentTimeMillis()
) {
    /**
     * 服务限制提示。
     *
     * 需求要求：**不得仅根据 HTTP 403 推断 IP 一定被封禁**。
     * 这里只做「观察到的现象」描述，不下结论。
     */
    val serviceRestrictionHint: String?
        get() = when (httpStatus) {
            403 -> "服务器返回 403（拒绝访问）—— 可能是地区限制、风控或需要登录，具体原因无法仅凭状态码判定"
            429 -> "服务器返回 429（请求过多）—— 触发频率限制"
            451 -> "服务器返回 451（因法律原因不可用）"
            else -> null
        }

    /** 网络可达性（能建立 TCP） */
    val networkReachable: Boolean get() = tcpOk

    /** 服务是否可用（仅 2xx 才算） */
    val serviceUsable: Boolean get() = ErrorClassifier.isServiceUsable(httpStatus)
}

/**
 * 网站诊断器。
 *
 * **只根据能观察到的事实给出诊断建议**，
 * 不做「IP 被封」之类的推断（需求明确禁止）。
 */
class SiteDiagnostics(
    private val timeoutMs: Int = 8_000
) {

    /**
     * 对目标站点做分步诊断。
     *
     * @param host 主机名，如 "gemini.google.com"
     * @param httpsPort 端口，默认 443
     */
    suspend fun diagnose(host: String, httpsPort: Int = 443): SiteDiagnosis =
        withContext(Dispatchers.IO) {

            // ── 1. DNS ──
            val addresses = try {
                java.net.InetAddress.getAllByName(host).mapNotNull { it.hostAddress }
            } catch (e: Exception) {
                return@withContext SiteDiagnosis(
                    host = host, dnsOk = false,
                    dnsError = e.message ?: "解析失败"
                )
            }
            if (addresses.isEmpty()) {
                return@withContext SiteDiagnosis(
                    host = host, dnsOk = false, dnsError = "无解析结果"
                )
            }

            // ── 2. TCP ──
            var socket: Socket? = null
            var tlsSocket: SSLSocket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(addresses.first(), httpsPort), timeoutMs)

                // ── 3. TLS ──
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                tlsSocket = factory.createSocket(socket, host, httpsPort, true) as SSLSocket
                tlsSocket.soTimeout = timeoutMs
                tlsSocket.startHandshake()

                val session = tlsSocket.session
                val cert = session?.peerCertificates?.firstOrNull() as? java.security.cert.X509Certificate

                return@withContext SiteDiagnosis(
                    host = host,
                    dnsOk = true,
                    dnsAddresses = addresses,
                    tcpOk = true,
                    tlsOk = true,
                    certSubject = cert?.subjectDN?.name,
                    certIssuer = cert?.issuerDN?.name,
                    certNotAfter = cert?.notAfter?.time,
                    // HTTPS 层的探测（是否收到 HTTP 响应）交由 WebsiteTester 补全
                    httpsOk = true
                )
            } catch (e: javax.net.ssl.SSLException) {
                return@withContext SiteDiagnosis(
                    host = host, dnsOk = true, dnsAddresses = addresses,
                    tcpOk = true, tlsOk = false,
                    tlsError = e.message ?: "TLS 握手失败"
                )
            } catch (e: Exception) {
                val tcpReachedOrNot = socket?.isConnected == true
                return@withContext SiteDiagnosis(
                    host = host, dnsOk = true, dnsAddresses = addresses,
                    tcpOk = tcpReachedOrNot,
                    tcpError = if (!tcpReachedOrNot) (e.message ?: "连接失败") else null,
                    tlsError = if (tcpReachedOrNot) (e.message ?: "错误") else null
                )
            } finally {
                runCatching { tlsSocket?.close() }
                runCatching { socket?.close() }
            }
        }

    /**
     * 基于事实的简要结论。
     *
     * 需求要求：**不得仅根据公网 IP 所在国家推断服务一定可用**。
     * 只描述观察到的事实。
     */
    fun summarize(d: SiteDiagnosis): String = when {
        !d.dnsOk -> "域名无法解析：${d.dnsError ?: "未知原因"}"
        !d.tcpOk -> "无法建立 TCP 连接：${d.tcpError ?: "未知原因"}"
        !d.tlsOk -> "TLS 握手失败：${d.tlsError ?: "未知原因"}"
        d.httpStatus != null -> "收到 HTTP ${d.httpStatus} 响应"
        d.httpsOk -> "TCP 与 TLS 均成功，但未取得 HTTP 状态码"
        else -> "状态未知"
    }
}
