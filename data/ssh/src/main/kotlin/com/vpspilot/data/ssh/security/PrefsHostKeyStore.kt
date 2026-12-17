package com.vpspilot.data.ssh.security

import android.content.Context
import android.content.SharedPreferences

/**
 * 基于 SharedPreferences 的 Host Key 指纹存储。
 *
 * 之前只有 [InMemoryHostKeyStore]，重启即丢。
 * 本实现持久化指纹（非敏感信息：公钥指纹，不是私钥）。
 *
 * 键格式：`fp_<host>_<port>` → 指纹字符串
 */
class PrefsHostKeyStore(context: Context) : HostKeyStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "vps_pilot_host_keys"
        private fun key(host: String, port: Int) = "fp_${host}_$port"
    }

    override fun get(host: String, port: Int): String? =
        prefs.getString(key(host, port), null)

    override fun put(host: String, port: Int, fingerprint: String) {
        prefs.edit().putString(key(host, port), fingerprint).apply()
    }

    /** 列出全部已固定指纹（供安全中心页展示） */
    fun all(): Map<String, String> =
        prefs.all.entries
            .filter { it.key.startsWith("fp_") && it.value is String }
            .associate { entry ->
                // fp_<host>_<port> → host:port
                val rest = entry.key.removePrefix("fp_")
                val lastUnderscore = rest.lastIndexOf('_')
                val display = if (lastUnderscore > 0) {
                    rest.substring(0, lastUnderscore) + ":" + rest.substring(lastUnderscore + 1)
                } else rest
                display to (entry.value as String)
            }

    /** 清除某 host 的指纹 */
    fun remove(host: String, port: Int) {
        prefs.edit().remove(key(host, port)).apply()
    }

    /** 清除全部 */
    fun clearAll() {
        prefs.edit().clear().apply()
    }
}
