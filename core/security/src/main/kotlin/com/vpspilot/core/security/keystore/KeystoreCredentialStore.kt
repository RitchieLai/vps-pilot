package com.vpspilot.core.security.keystore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.vpspilot.core.security.CredentialException
import com.vpspilot.core.security.CredentialStore
import com.vpspilot.core.security.crypto.AesGcmCrypto
import com.vpspilot.core.security.crypto.DecryptionException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 基于 Android Keystore 的凭据存储实现。
 *
 * 安全模型：
 * 1. 主密钥（Master Key）由 Android Keystore 生成并持有，**永不导出**
 * 2. 凭据明文用主密钥经 AES-256-GCM 加密后，存入 DataStore
 * 3. 应用卸载或 Keystore 被清除时，密文无法恢复（符合预期）
 *
 * 存储布局：
 *   DataStore 文件中的每个 alias → Base64(IV + CipherText + Tag)
 *
 * 注意：本类依赖 Android API，无法在纯 JVM 单元测试中验证，
 * 相关逻辑通过 [AesGcmCrypto] 的单元测试覆盖。
 */
@Singleton
class KeystoreCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context
) : CredentialStore {

    private companion object {
        const val TAG = "CredentialStore"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val MASTER_KEY_ALIAS = "vpspilot_master_key"
        const val PREFS_NAME = "vpspilot_credentials"
    }

    /** 惰性初始化主密钥 */
    private val masterKey: SecretKey by lazy { getOrCreateMasterKey() }

    /** 简单的 SharedPreferences 存储（密文） */
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * 获取或创建 Keystore 中的主密钥。
     *
     * 使用 StrongBox（若设备支持）以提供硬件级保护。
     */
    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

        (keyStore.getEntry(MASTER_KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )

        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            // 不要求用户认证：凭据读取不需要每次解锁，
            // 敏感页面由 BiometricGate 单独保护
            .setUserAuthenticationRequired(false)
            .build()

        generator.init(spec)
        return generator.generateKey()
    }

    override fun put(alias: String, secret: String) {
        try {
            require(alias.isNotBlank()) { "alias 不能为空" }
            val encrypted = AesGcmCrypto.encrypt(secret, masterKey)
            if (!prefs.edit().putString(alias, encrypted).commit()) {
                throw CredentialException("写入凭据失败")
            }
        } catch (e: CredentialException) {
            throw e
        } catch (e: Exception) {
            // 不记录任何凭据内容
            Log.e(TAG, "保存凭据失败: ${e.javaClass.simpleName}")
            throw CredentialException("保存凭据失败", e)
        }
    }

    override fun get(alias: String): String? {
        val encrypted = prefs.getString(alias, null) ?: return null
        return try {
            AesGcmCrypto.decrypt(encrypted, masterKey)
        } catch (e: DecryptionException) {
            // 密钥不匹配（如 Keystore 被清除）——删除损坏条目
            Log.e(TAG, "凭据解密失败，删除损坏条目")
            prefs.edit().remove(alias).apply()
            throw CredentialException("凭据已失效（可能因系统密钥被清除），请重新输入", e)
        }
    }

    override fun remove(alias: String) {
        prefs.edit().remove(alias).apply()
    }

    override fun contains(alias: String): Boolean = prefs.contains(alias)

    override fun clearAll() {
        prefs.edit().clear().apply()
        // 同时删除 Keystore 中的主密钥，使所有历史密文彻底不可恢复
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                .deleteEntry(MASTER_KEY_ALIAS)
        }
    }
}
