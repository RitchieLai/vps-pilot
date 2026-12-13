package com.vpspilot.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LogSanitizer 单元测试。
 *
 * 重点验证各类敏感信息都被正确脱敏。
 */
class LogSanitizerTest {

    // ---- UUID ----
    @Test
    fun `UUID 被脱敏`() {
        val input = "Connecting with uuid 11111111-2222-4333-8444-555555555555 to server"
        val output = LogSanitizer.sanitize(input)

        assertFalse("UUID 不应残留", output.contains("11111111"))
        assertTrue("应包含脱敏标记", output.contains("***REDACTED***"))
        assertTrue("非敏感内容应保留", output.contains("Connecting with uuid"))
    }

    // ---- 代理 URI ----
    @Test
    fun `VLESS URI 被整体脱敏`() {
        val input = "Import: vless://abc-123@192.0.2.10:443?type=tcp&security=reality#Node"
        val output = LogSanitizer.sanitize(input)

        assertFalse("不应暴露服务器地址", output.contains("192.0.2.10"))
        assertFalse("不应暴露凭据", output.contains("abc-123"))
    }

    @Test
    fun `Hysteria2 URI 被脱敏`() {
        val input = "hysteria2://mypassword@example.com:443/?sni=x.com#Node"
        val output = LogSanitizer.sanitize(input)

        assertFalse(output.contains("mypassword"))
        assertFalse(output.contains("example.com:443"))
    }

    @Test
    fun `SS URI 被脱敏`() {
        val input = "ss://YWVzLTI1Ni1nY206cGFzcw==@192.0.2.1:8388#SS"
        val output = LogSanitizer.sanitize(input)
        assertFalse(output.contains("YWVzLTI1Ni1nY206cGFzcw=="))
    }

    // ---- PEM 私钥 ----
    @Test
    fun `SSH 私钥块被脱敏`() {
        val input = """
            Loading key:
            -----BEGIN OPENSSH PRIVATE KEY-----
            b3BlbnNzaC1rZXktdjEAAAAABG5vbmUAAAAEbm9uZQAAAAAAAAABAAAAMwAAAAtzc2gt
            ZWQyNTUxOQAAACBtest1234567890abcdefghij
            -----END OPENSSH PRIVATE KEY-----
            done
        """.trimIndent()

        val output = LogSanitizer.sanitize(input)

        assertFalse("私钥正文不应残留", output.contains("b3BlbnNzaC1rZXktdjE"))
        assertTrue("应保留开头内容", output.contains("Loading key"))
        assertTrue("应保留结尾内容", output.contains("done"))
    }

    @Test
    fun `RSA 私钥块被脱敏`() {
        val input = "-----BEGIN RSA PRIVATE KEY-----\nMIIEowIBAAKCAQEA\n-----END RSA PRIVATE KEY-----"
        val output = LogSanitizer.sanitize(input)
        assertFalse(output.contains("MIIEowIBAAKCAQEA"))
    }

    // ---- key=value ----
    @Test
    fun `password 键值被脱敏`() {
        val cases = listOf(
            "password=mySecret123",
            "passwd: hunter2",
            "token=abc123def456",
            "secret=topsecret",
            "api_key=sk-1234567890",
            "passphrase=keypass"
        )
        cases.forEach { input ->
            val output = LogSanitizer.sanitize(input)
            assertTrue("应脱敏: $input → $output", output.contains("***REDACTED***"))
        }
    }

    @Test
    fun `password 带引号也被脱敏`() {
        val input = """{"password": "my secret pass"}"""
        val output = LogSanitizer.sanitize(input)
        assertFalse(output.contains("my secret pass"))
    }

    // ---- Bearer ----
    @Test
    fun `Bearer token 被脱敏`() {
        val input = "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        val output = LogSanitizer.sanitize(input)
        assertFalse(output.contains("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"))
        assertTrue(output.contains("Bearer ***REDACTED***"))
    }

    // ---- 边界 ----
    @Test
    fun `空输入返回空串`() {
        assertEquals("", LogSanitizer.sanitize(null))
        assertEquals("", LogSanitizer.sanitize(""))
    }

    @Test
    fun `普通文本不受影响`() {
        val input = "Connected to server in 45ms, load average 0.15 0.10 0.05"
        val output = LogSanitizer.sanitize(input)
        assertEquals(input, output)
    }

    @Test
    fun `多个敏感项同时脱敏`() {
        val input = """
            uuid=11111111-2222-4333-8444-555555555555
            password=secret123
            uri=vless://abc@192.0.2.10:443
        """.trimIndent()

        val output = LogSanitizer.sanitize(input)
        assertFalse(output.contains("11111111"))
        assertFalse(output.contains("secret123"))
        assertFalse(output.contains("192.0.2.10"))
    }

    // ---- IP 掩码 ----
    @Test
    fun `IPv4 掩码保留首尾`() {
        assertEquals("192.***.***.138", LogSanitizer.maskIp("192.0.2.138"))
    }

    @Test
    fun `IPv4 可只保留首段`() {
        assertEquals("10.***.***.***", LogSanitizer.maskIp("10.0.0.1", 1, 0))
    }

    @Test
    fun `IPv6 掩码`() {
        val result = LogSanitizer.maskIp("2001:db8:85a3:0:0:8a2e:370:7334")
        assertTrue("应以 2001 开头", result.startsWith("2001:"))
        assertTrue("应含掩码", result.contains("***"))
        assertTrue("应以 7334 结尾", result.endsWith("7334"))
    }

    @Test
    fun `非法IP返回掩码`() {
        assertEquals("***", LogSanitizer.maskIp("not-an-ip"))
    }

    // ---- 检测辅助 ----
    @Test
    fun `containsSensitive 正确识别`() {
        assertTrue(LogSanitizer.containsSensitive("uuid 11111111-2222-4333-8444-555555555555"))
        assertTrue(LogSanitizer.containsSensitive("vless://abc@192.0.2.1:443"))
        assertFalse(LogSanitizer.containsSensitive("just a normal log line"))

        // 脱敏后不应再被识别为敏感
        val sanitized = LogSanitizer.sanitize("vless://abc@192.0.2.1:443")
        assertFalse(LogSanitizer.containsSensitive(sanitized))
    }
}
