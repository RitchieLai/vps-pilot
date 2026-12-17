package com.vpspilot.core.security.crypto

import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom
import java.util.Base64

/**
 * AES-256-GCM 加解密工具。
 *
 * 设计目标：
 * - 纯 JVM 实现，不依赖 Android 类，便于在开发机做单元测试
 * - 密钥由外部提供（Android 上来自 Keystore，测试中来自内存）
 * - 每次加密使用随机 IV，密文格式：[IV(12B) | CipherText | Tag(16B)]
 *
 * 安全要点：
 * - GCM 的 IV 绝不可重用。本实现每次加密生成新的 12 字节随机 IV。
 * - 认证标签（128 bit）保证完整性，篡改会导致解密失败而非返回错误明文。
 */
object AesGcmCrypto {

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH = 12          // GCM 推荐 96 bit
    private const val TAG_LENGTH_BITS = 128   // 完整认证标签
    private const val KEY_LENGTH_BITS = 256   // AES-256

    private val secureRandom = SecureRandom()

    /**
     * 生成一个随机的 AES-256 密钥。
     *
     * 注意：Android 生产环境应使用 Keystore 生成/持有密钥，
     * 此方法仅用于测试与纯 JVM 环境。
     */
    fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(KEY_LENGTH_BITS, secureRandom)
        return generator.generateKey()
    }

    /**
     * 由原始字节构造密钥。
     *
     * @param keyBytes 必须为 32 字节（256 bit）
     */
    fun keyFromBytes(keyBytes: ByteArray): SecretKey {
        require(keyBytes.size == KEY_LENGTH_BITS / 8) {
            "AES-256 密钥长度必须为 ${KEY_LENGTH_BITS / 8} 字节，实际 ${keyBytes.size}"
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    /**
     * 加密。
     *
     * @param plaintext 明文字符串（UTF-8 编码）
     * @param key AES 密钥
     * @return Base64 编码的密文包（含 IV 与认证标签）
     */
    fun encrypt(plaintext: String, key: SecretKey): String {
        // AndroidKeyStore requires a provider-generated IV for randomized encryption.
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = checkNotNull(cipher.iv)
        check(iv.size == IV_LENGTH) { "Unexpected GCM IV size" }

        val cipherText = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        // 组合：IV + 密文(含 tag)
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)

        return Base64.getEncoder().encodeToString(combined)
    }

    /**
     * 解密。
     *
     * @param encoded Base64 密文包
     * @param key AES 密钥
     * @return 明文
     * @throws DecryptionException 密钥错误、数据被篡改或格式非法
     */
    fun decrypt(encoded: String, key: SecretKey): String {
        val combined = try {
            Base64.getDecoder().decode(encoded)
        } catch (e: IllegalArgumentException) {
            throw DecryptionException("密文格式非法（Base64 解码失败）", e)
        }

        if (combined.size <= IV_LENGTH) {
            throw DecryptionException("密文长度不足，至少需要 ${IV_LENGTH + 1} 字节")
        }

        val iv = combined.copyOfRange(0, IV_LENGTH)
        val cipherText = combined.copyOfRange(IV_LENGTH, combined.size)

        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(TAG_LENGTH_BITS, iv)
            )
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            // 不暴露底层异常细节，避免泄露密钥相关信息
            throw DecryptionException("解密失败：密钥不匹配或数据已被篡改")
        }
    }

    /**
     * 生成随机字节（用于别名、IV 等）。
     */
    fun randomBytes(size: Int): ByteArray {
        val bytes = ByteArray(size)
        secureRandom.nextBytes(bytes)
        return bytes
    }
}

/**
 * 解密失败异常。
 *
 * 有意不携带底层 cause 的详细信息，防止通过异常信息推断密钥。
 */
class DecryptionException(message: String, cause: Throwable? = null) : Exception(message, cause)
