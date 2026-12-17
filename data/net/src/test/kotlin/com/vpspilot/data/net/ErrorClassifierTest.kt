package com.vpspilot.data.net

import com.vpspilot.core.model.TestErrorType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

/**
 * ErrorClassifier 单元测试。
 *
 * 覆盖需求要求严格区分的全部错误类型。
 */
class ErrorClassifierTest {

    @Test
    fun `DNS 解析失败归类正确`() {
        assertEquals(
            TestErrorType.DNS_FAIL,
            ErrorClassifier.classify(UnknownHostException("chatgpt.com"))
        )
    }

    @Test
    fun `TCP 连接失败归类正确`() {
        assertEquals(
            TestErrorType.TCP_FAIL,
            ErrorClassifier.classify(ConnectException("Connection refused"))
        )
        assertEquals(
            TestErrorType.TCP_FAIL,
            ErrorClassifier.classify(NoRouteToHostException("No route to host"))
        )
    }

    @Test
    fun `TLS 握手失败归类正确`() {
        assertEquals(
            TestErrorType.TLS_FAIL,
            ErrorClassifier.classify(SSLHandshakeException("certificate verify failed"))
        )
    }

    @Test
    fun `超时归类正确`() {
        assertEquals(
            TestErrorType.TIMEOUT,
            ErrorClassifier.classify(SocketTimeoutException("timeout"))
        )
        // 消息里含 timeout 的普通 IOException 也归为超时
        assertEquals(
            TestErrorType.TIMEOUT,
            ErrorClassifier.classify(IOException("read timeout exceeded"))
        )
    }

    @Test
    fun `代理认证失败需要经代理才判定`() {
        val e = IOException("HTTP 407 Proxy Authentication Required")
        // 经代理：判定为代理认证失败
        assertEquals(TestErrorType.PROXY_AUTH, ErrorClassifier.classify(e, isProxy = true))
        // 不经代理：不应判为代理认证
        assertEquals(TestErrorType.UNKNOWN, ErrorClassifier.classify(e, isProxy = false))
    }

    @Test
    fun `未知异常归类为 UNKNOWN`() {
        assertEquals(TestErrorType.UNKNOWN, ErrorClassifier.classify(RuntimeException("?")))
    }

    @Test
    fun `HTTP 状态码分类`() {
        assertNull(ErrorClassifier.classifyHttpStatus(200))
        assertNull(ErrorClassifier.classifyHttpStatus(301))
        assertNull(ErrorClassifier.classifyHttpStatus(304))
        assertEquals(TestErrorType.HTTP_4XX, ErrorClassifier.classifyHttpStatus(403))
        assertEquals(TestErrorType.HTTP_4XX, ErrorClassifier.classifyHttpStatus(404))
        assertEquals(TestErrorType.HTTP_4XX, ErrorClassifier.classifyHttpStatus(429))
        assertEquals(TestErrorType.HTTP_5XX, ErrorClassifier.classifyHttpStatus(500))
        assertEquals(TestErrorType.HTTP_5XX, ErrorClassifier.classifyHttpStatus(503))
    }

    @Test
    fun `403 表示可达但不代表服务可用`() {
        // 需求：HTTP 403 能说明收到响应，但不能直接认定网站服务可正常使用
        assertTrue(ErrorClassifier.isReachable(403))
        assertFalse(ErrorClassifier.isServiceUsable(403))
    }

    @Test
    fun `只有 2xx 才算服务可用`() {
        assertTrue(ErrorClassifier.isServiceUsable(200))
        assertTrue(ErrorClassifier.isServiceUsable(204))
        assertFalse(ErrorClassifier.isServiceUsable(301))
        assertFalse(ErrorClassifier.isServiceUsable(404))
        assertFalse(ErrorClassifier.isServiceUsable(500))
        assertFalse(ErrorClassifier.isServiceUsable(null))
    }

    @Test
    fun `无响应即不可达`() {
        assertFalse(ErrorClassifier.isReachable(null))
    }
}
