package com.vpspilot.core.security.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

/**
 * AesGcmCrypto 单元测试。
 *
 * 覆盖：往返加解密、IV 随机性、篡改检测、错误密钥、边界输入。
 */
class AesGcmCryptoTest {

    private val key = AesGcmCrypto.generateKey()

    @Test
    fun `加密后可正确解密`() {
        val plaintext = "my-secret-password-123!"
        val encrypted = AesGcmCrypto.encrypt(plaintext, key)
        val decrypted = AesGcmCrypto.decrypt(encrypted, key)
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun `密文不等于明文`() {
        val plaintext = "secret"
        val encrypted = AesGcmCrypto.encrypt(plaintext, key)
        assertNotEquals(plaintext, encrypted)
        assertTrue("密文不应包含明文子串", !encrypted.contains(plaintext))
    }

    @Test
    fun `相同明文两次加密结果不同`() {
        val plaintext = "same-content"
        val e1 = AesGcmCrypto.encrypt(plaintext, key)
        val e2 = AesGcmCrypto.encrypt(plaintext, key)

        assertNotEquals("每次加密应使用不同 IV", e1, e2)
        // 但都能解回同一明文
        assertEquals(plaintext, AesGcmCrypto.decrypt(e1, key))
        assertEquals(plaintext, AesGcmCrypto.decrypt(e2, key))
    }

    @Test
    fun `错误密钥无法解密`() {
        val plaintext = "secret-data"
        val encrypted = AesGcmCrypto.encrypt(plaintext, key)

        val wrongKey = AesGcmCrypto.generateKey()
        assertThrows(DecryptionException::class.java) {
            AesGcmCrypto.decrypt(encrypted, wrongKey)
        }
    }

    @Test
    fun `篡改密文应被检测`() {
        val plaintext = "tamper-test"
        val encrypted = AesGcmCrypto.encrypt(plaintext, key)

        // 解码后修改最后一个字节（认证标签区域）
        val raw = java.util.Base64.getDecoder().decode(encrypted)
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 0xFF).toByte()
        val tampered = java.util.Base64.getEncoder().encodeToString(raw)

        assertThrows("GCM 应检测到篡改", DecryptionException::class.java) {
            AesGcmCrypto.decrypt(tampered, key)
        }
    }

    @Test
    fun `篡改IV应被检测`() {
        val encrypted = AesGcmCrypto.encrypt("data", key)
        val raw = java.util.Base64.getDecoder().decode(encrypted)
        raw[0] = (raw[0].toInt() xor 0xFF).toByte()
        val tampered = java.util.Base64.getEncoder().encodeToString(raw)

        assertThrows(DecryptionException::class.java) {
            AesGcmCrypto.decrypt(tampered, key)
        }
    }

    @Test
    fun `非法Base64应抛出解密异常`() {
        assertThrows(DecryptionException::class.java) {
            AesGcmCrypto.decrypt("这不是合法的Base64!!!", key)
        }
    }

    @Test
    fun `过短密文应被拒绝`() {
        val tooShort = java.util.Base64.getEncoder().encodeToString(ByteArray(5))
        assertThrows(DecryptionException::class.java) {
            AesGcmCrypto.decrypt(tooShort, key)
        }
    }

    @Test
    fun `空字符串可加解密`() {
        val encrypted = AesGcmCrypto.encrypt("", key)
        assertEquals("", AesGcmCrypto.decrypt(encrypted, key))
    }

    @Test
    fun `超长文本可加解密`() {
        val longText = "A".repeat(100_000)
        val encrypted = AesGcmCrypto.encrypt(longText, key)
        assertEquals(longText, AesGcmCrypto.decrypt(encrypted, key))
    }

    @Test
    fun `Unicode与中文可正确往返`() {
        val text = "密码🔐中文測試\n多行\t制表"
        val encrypted = AesGcmCrypto.encrypt(text, key)
        assertEquals(text, AesGcmCrypto.decrypt(encrypted, key))
    }

    @Test
    fun `SSH私钥格式可正确往返`() {
        // 注意：此处为【明显伪造】的私钥占位内容，非任何真实密钥
        val privateKey = """
            -----BEGIN OPENSSH PRIVATE KEY-----
            FAKEKEYFORTESTONLY000000000000000000000000000000000000000000
            DONOTUSE00000000000000000000000000000000000000000000000000
            -----END OPENSSH PRIVATE KEY-----
        """.trimIndent()

        val encrypted = AesGcmCrypto.encrypt(privateKey, key)
        val decrypted = AesGcmCrypto.decrypt(encrypted, key)

        assertEquals(privateKey, decrypted)
        assertTrue("应保留 PEM 头", decrypted.contains("BEGIN OPENSSH PRIVATE KEY"))
    }

    @Test
    fun `keyFromBytes 长度校验`() {
        assertThrows(IllegalArgumentException::class.java) {
            AesGcmCrypto.keyFromBytes(ByteArray(16))  // AES-128 长度不合法
        }
    }

    @Test
    fun `keyFromBytes 正确构造可用密钥`() {
        val keyBytes = ByteArray(32) { it.toByte() }
        val k = AesGcmCrypto.keyFromBytes(keyBytes)

        val encrypted = AesGcmCrypto.encrypt("test", k)
        assertEquals("test", AesGcmCrypto.decrypt(encrypted, k))

        // 用相同字节重建的密钥应能解密
        val k2 = AesGcmCrypto.keyFromBytes(keyBytes)
        assertEquals("test", AesGcmCrypto.decrypt(encrypted, k2))
    }

    @Test
    fun `randomBytes 长度与随机性`() {
        val a = AesGcmCrypto.randomBytes(32)
        val b = AesGcmCrypto.randomBytes(32)

        assertEquals(32, a.size)
        assertEquals(32, b.size)
        assertTrue("两次生成的随机字节不应相同", !a.contentEquals(b))
    }

    @Test fun providerIvKeepsExistingEnvelope() {
        val text = "测试节点"
        val bytes = java.util.Base64.getDecoder().decode(AesGcmCrypto.encrypt(text, key))
        assertEquals(12 + text.toByteArray().size + 16, bytes.size)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key,
            javax.crypto.spec.GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        assertEquals(text, String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
    }
}
