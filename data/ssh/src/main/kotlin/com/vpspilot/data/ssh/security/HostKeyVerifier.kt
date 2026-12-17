package com.vpspilot.data.ssh.security

import com.vpspilot.data.ssh.HostKeyCheckResult
import com.vpspilot.data.ssh.SshHostKeyVerifier

/**
 * 主机密钥存储（持久化已确认的指纹）。
 *
 * 需求要求：
 * - 支持 SSH Host Key 指纹确认和持久化
 * - **Host Key 发生变化时阻止自动连接并提示用户核验**
 */
interface HostKeyStore {
    fun get(host: String, port: Int): String?
    fun put(host: String, port: Int, fingerprint: String)
}

/**
 * 内存实现（占位；正式版用 Room / DataStore 持久化）。
 */
class InMemoryHostKeyStore : HostKeyStore {
    private val map = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun key(host: String, port: Int) = "$host:$port"
    override fun get(host: String, port: Int): String? = map[key(host, port)]
    override fun put(host: String, port: Int, fingerprint: String) {
        map[key(host, port)] = fingerprint
    }
}

/**
 * 默认的主机密钥校验器。
 *
 * 逻辑：
 * - 从未见过 → NeedConfirm（首连需用户确认）
 * - 指纹一致 → Match
 * - 指纹不同 → Mismatch（阻止连接，提示用户核验）
 *
 * ⚠️ **绝不返回「全部接受」**（需求硬性禁止）。
 */
class DefaultHostKeyVerifier(
    private val store: HostKeyStore
) : SshHostKeyVerifier {

    override fun verify(
        host: String,
        port: Int,
        keyType: String,
        fingerprint: String
    ): HostKeyCheckResult {
        val known = store.get(host, port)
        return when {
            known == null -> HostKeyCheckResult.NeedConfirm(fingerprint, keyType)
            known == fingerprint -> HostKeyCheckResult.Match
            else -> HostKeyCheckResult.Mismatch(
                expected = known,
                actual = fingerprint,
                keyType = keyType
            )
        }
    }
}
