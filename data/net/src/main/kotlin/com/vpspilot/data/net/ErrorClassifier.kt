package com.vpspilot.data.net

import com.vpspilot.core.model.TestErrorType
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * 异常 → TestErrorType 的分类器。
 *
 * 需求要求把以下情况**严格区分**：
 * DNS 解析失败 / TCP 连接失败 / TLS 握手失败 / 请求超时 /
 * 代理认证失败 / HTTP 4xx / HTTP 5xx / 其他。
 *
 * 纯函数，可单元测试。
 */
object ErrorClassifier {

    /**
     * 把网络异常归类。
     *
     * @param e 捕获到的异常
     * @param isProxy 本次请求是否经过代理（影响「代理认证失败」的判定）
     */
    fun classify(e: Throwable, isProxy: Boolean = false): TestErrorType = when {

        // DNS：UnknownHostException
        e is UnknownHostException -> TestErrorType.DNS_FAIL

        // 超时：SocketTimeoutException（连接超时 / 读取超时）
        e is SocketTimeoutException -> TestErrorType.TIMEOUT

        // TLS：SSLHandshakeException / SSLException
        e is SSLHandshakeException -> TestErrorType.TLS_FAIL
        e is SSLException -> TestErrorType.TLS_FAIL

        // 代理认证：407 在 OkHttp 表现为 IOException 且带 407 信息
        isProxy && looksLikeProxyAuth(e) -> TestErrorType.PROXY_AUTH

        // TCP：连接被拒 / 无路由
        e is ConnectException -> TestErrorType.TCP_FAIL
        e is NoRouteToHostException -> TestErrorType.TCP_FAIL

        // 其他 IOException 若消息里含 timeout 也归为超时
        e is IOException && e.message?.contains("timeout", ignoreCase = true) == true ->
            TestErrorType.TIMEOUT

        else -> TestErrorType.UNKNOWN
    }

    /**
     * 按 HTTP 状态码判定错误类型。
     *
     * 返回 null 表示状态码正常（2xx/3xx）。
     */
    fun classifyHttpStatus(code: Int): TestErrorType? = when {
        code in 400..499 -> TestErrorType.HTTP_4XX
        code in 500..599 -> TestErrorType.HTTP_5XX
        else -> null
    }

    /**
     * 状态码是否网络可达（收到服务器响应即算可达，哪怕 403）。
     */
    fun isReachable(code: Int?): Boolean = code != null

    /**
     * 状态码是否代表应用层「服务可用」。
     *
     * 需求要求：**HTTP 403 能说明收到响应，但不能认定服务可用**。
     * 只有 2xx 才算服务可用。
     */
    fun isServiceUsable(code: Int?): Boolean = code != null && code in 200..299

    private fun looksLikeProxyAuth(e: Throwable): Boolean {
        val msg = e.message ?: ""
        return msg.contains("407", ignoreCase = false) ||
            msg.contains("Proxy Authentication", ignoreCase = true) ||
            msg.contains("proxy_auth", ignoreCase = true)
    }
}
