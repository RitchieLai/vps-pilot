package com.vpspilot.core.security

/**
 * 凭据存储抽象。
 *
 * 实现必须满足：
 * - 明文本体只存在于内存与 Keystore 加密后的存储中
 * - 永不写入日志、数据库明文列或备份
 *
 * 所有方法均为阻塞调用，调用方应置于 IO 调度器。
 */
interface CredentialStore {

    /**
     * 保存凭据。
     *
     * @param alias 唯一别名（由调用方生成，建议 UUID）
     * @param secret 明文凭据（密码 / 私钥 / UUID）
     * @throws CredentialException 加密或存储失败
     */
    @Throws(CredentialException::class)
    fun put(alias: String, secret: String)

    /**
     * 读取凭据明文。
     *
     * @return 明文；不存在时返回 null
     * @throws CredentialException 解密失败（如密钥被清除）
     */
    @Throws(CredentialException::class)
    fun get(alias: String): String?

    /**
     * 删除凭据。不存在时静默返回。
     */
    @Throws(CredentialException::class)
    fun remove(alias: String)

    /**
     * 判断凭据是否存在。
     */
    fun contains(alias: String): Boolean

    /**
     * 清除全部凭据（用于「重置应用」场景）。
     */
    @Throws(CredentialException::class)
    fun clearAll()
}

/**
 * 凭据操作异常。
 *
 * 注意：消息中不得包含任何凭据明文。
 */
class CredentialException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)
