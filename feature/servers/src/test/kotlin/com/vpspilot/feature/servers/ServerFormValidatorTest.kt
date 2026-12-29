package com.vpspilot.feature.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 服务器表单校验器单元测试。
 */
class ServerFormValidatorTest {
    @Test fun editingKeepsOnlyMatchingCredentials() {
        val saved = ServerForm(alias = "A", host = "example.org", username = "user", editingId = 1L,
            originalHost = "example.org", originalAuth = AuthType.PASSWORD)
        assertTrue(ServerFormValidator.validate(saved.copy(alias = "B")).isEmpty())
        assertTrue(FormField.PASSWORD in ServerFormValidator.validate(saved.copy(host = "other.example.org")))
        assertTrue(FormField.PRIVATE_KEY in ServerFormValidator.validate(saved.copy(authType = AuthType.PRIVATE_KEY)))
        val key = saved.copy(authType = AuthType.PRIVATE_KEY, originalAuth = AuthType.PRIVATE_KEY)
        assertTrue(key.reuseCredential)
        assertFalse(key.copy(passphrase = "changed").reuseCredential)
        assertFalse(saved.copy(password = java.util.UUID.randomUUID().toString()).reuseCredential)
    }


    @Test fun escapedClipboardNewlines() {
        val key = "-----BEGIN OPENSSH PRIVATE KEY-----\nYWJj\n-----END OPENSSH PRIVATE KEY-----"
        val pasted = "\uFEFF" + key.replace("\n", "\\r\\n") + "\\n"
        assertEquals(key, ServerFormValidator.readKey(pasted.byteInputStream()))
    }

    private fun valid() = ServerForm(
        alias = "香港-主力",
        host = "192.0.2.10",
        port = "22",
        username = "root",
        password = "secret"
    )

    @Test
    fun `合法表单通过校验`() {
        assertTrue(ServerFormValidator.validate(valid()).isEmpty())
    }

    @Test
    fun `名称不能为空`() {
        val e = ServerFormValidator.validate(valid().copy(alias = ""))
        assertTrue(e.containsKey(FormField.ALIAS))
    }

    @Test
    fun `主机地址不能为空`() {
        val e = ServerFormValidator.validate(valid().copy(host = ""))
        assertTrue(e.containsKey(FormField.HOST))
    }

    @Test
    fun `主机地址不能含空格`() {
        val e = ServerFormValidator.validate(valid().copy(host = "192.0.2.10 extra"))
        assertTrue(e.containsKey(FormField.HOST))
    }

    @Test
    fun `端口越界被拒绝`() {
        assertTrue(ServerFormValidator.validate(valid().copy(port = "0")).containsKey(FormField.PORT))
        assertTrue(ServerFormValidator.validate(valid().copy(port = "70000")).containsKey(FormField.PORT))
        assertTrue(ServerFormValidator.validate(valid().copy(port = "abc")).containsKey(FormField.PORT))
    }

    @Test
    fun `端口边界值合法`() {
        assertTrue(ServerFormValidator.validate(valid().copy(port = "1")).isEmpty())
        assertTrue(ServerFormValidator.validate(valid().copy(port = "65535")).isEmpty())
    }

    @Test
    fun `用户名不能为空`() {
        val e = ServerFormValidator.validate(valid().copy(username = ""))
        assertTrue(e.containsKey(FormField.USERNAME))
    }

    @Test
    fun `密码认证时空密码被拒`() {
        val e = ServerFormValidator.validate(valid().copy(password = ""))
        assertTrue(e.containsKey(FormField.PASSWORD))
    }

    @Test
    fun `私钥认证时私钥不能为空`() {
        val f = valid().copy(
            authType = AuthType.PRIVATE_KEY,
            privateKey = ""
        )
        assertTrue(ServerFormValidator.validate(f).containsKey(FormField.PRIVATE_KEY))
    }

    @Test
    fun `私钥格式非 PEM 被拒`() {
        val f = valid().copy(
            authType = AuthType.PRIVATE_KEY,
            privateKey = "not a key"
        )
        assertTrue(ServerFormValidator.validate(f).containsKey(FormField.PRIVATE_KEY))
    }

    @Test
    fun `合法 PEM 私钥通过`() {
        val f = valid().copy(
            authType = AuthType.PRIVATE_KEY,
            privateKey = "-----BEGIN OPENSSH PRIVATE KEY-----\nAAAA\n-----END OPENSSH PRIVATE KEY-----"
        )
        assertTrue(ServerFormValidator.validate(f).isEmpty())
    }

    @Test
    fun `主机名与 IPv4 识别`() {
        assertTrue(ServerFormValidator.isPlausiblyHost("192.0.2.10"))
        assertTrue(ServerFormValidator.isPlausiblyHost("example.com"))
        assertTrue(ServerFormValidator.isPlausiblyHost("sub.example.com"))
        assertFalse(ServerFormValidator.isPlausiblyHost(""))
        assertFalse(ServerFormValidator.isPlausiblyHost("has space"))
        assertFalse(ServerFormValidator.isPlausiblyHost("-leading-dash.com"))
        assertFalse(ServerFormValidator.isPlausiblyHost("a".repeat(300)))
    }

    @Test
    fun `多个错误同时报告`() {
        val e = ServerFormValidator.validate(ServerForm())
        assertTrue(e.size >= 4)   // 名称/主机/端口/用户名/密码 等
    }

    @Test fun publicKeyNeedsMatchingPrivateKey() {
        for (line in listOf("ssh-rsa AAAA", "ssh-ed25519 AAAA")) {
            assertTrue(ServerFormValidator.isPublicKey(line))
            assertTrue(runCatching { ServerFormValidator.readKey(line.byteInputStream()) }
                .exceptionOrNull() is ServerFormValidator.PublicKeySelected)
        }
    }

    @Test fun keyFileNormalization() {
        val pem = "-----BEGIN OPENSSH PRIVATE KEY-----\nAAAA\n-----END OPENSSH PRIVATE KEY-----"
        val input = ("\uFEFF" + pem.replace("\n", "\r\n") + "\r\n").byteInputStream()
        assertTrue(ServerFormValidator.readKey(input) == pem)
        for (bad in listOf("ssh-ed25519 AAAA", pem + "\n" + pem, "X".repeat(65537),
            pem.replace("END OPENSSH", "END RSA"))) {
            assertTrue(runCatching { ServerFormValidator.readKey(bad.byteInputStream()) }.isFailure)
        }
    }

    @Test fun sshFingerprint() {
        val fp = com.vpspilot.core.model.HostFingerprint
        val hex = "ab".repeat(32)
        val printed = fp.display(hex)
        assertEquals(hex, fp.hex(printed))
        assertEquals(hex, fp.hex(List(32) { "AB" }.joinToString(":")))
        assertFalse(fp.hex("SHA256:" + printed.substringAfter(":").replaceFirstChar { it.uppercase() }) == hex)
        assertTrue(runCatching { fp.hex("ssh-rsa AAAA") }.isFailure)
    }
}
