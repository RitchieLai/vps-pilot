package com.vpspilot.core.model

/**
 * 服务器认证方式。
 * 凭据本身不在此模型内保存，仅通过 credentialAlias 引用 Keystore。
 */
enum class AuthType {
    PASSWORD,
    PRIVATE_KEY
}

/**
 * 一台受管理的 VPS 服务器。
 *
 * 安全约束：本模型不含任何明文凭据。
 * 密码 / 私钥 / 口令 一律存于 Android Keystore，
 * 此处仅保留别名（credentialAlias）用于检索。
 */
data class ServerProfile(
    val id: Long = 0L,
    val alias: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val authType: AuthType,
    /** Keystore 中的别名，非明文凭据 */
    val credentialAlias: String,
    /** 首次连接时记录的 Host Key SHA-256 指纹；null 表示尚未信任 */
    val hostKeyFingerprint: String? = null,
    val groupId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /** 显示用地址，隐藏敏感细节（供截图/分享场景） */
    fun displayAddress(mask: Boolean = false): String =
        if (mask) "***.***.***.$MASK_SUFFIX" else "$host:$port"

    private companion object {
        const val MASK_SUFFIX = "***"
    }
}

/**
 * 一次监控采样的快照。
 * 所有数值均来自服务器真实读取，不做任何估算。
 */
data class ServerMetrics(
    val serverId: Long,
    val timestamp: Long,
    val cpuPercent: Float,
    val memUsedKb: Long,
    val memTotalKb: Long,
    val swapUsedKb: Long,
    val swapTotalKb: Long,
    val diskUsedKb: Long,
    val diskTotalKb: Long,
    val load1: Float,
    val load5: Float,
    val load15: Float,
    val uptimeSeconds: Long,
    val rxBytes: Long,
    val txBytes: Long,
    val sshLatencyMs: Int
) {
    val memPercent: Float
        get() = if (memTotalKb > 0) memUsedKb.toFloat() / memTotalKb * 100f else 0f

    val swapPercent: Float
        get() = if (swapTotalKb > 0) swapUsedKb.toFloat() / swapTotalKb * 100f else 0f

    val diskPercent: Float
        get() = if (diskTotalKb > 0) diskUsedKb.toFloat() / diskTotalKb * 100f else 0f
}

/** 服务器在线状态 */
enum class ServerStatus {
    ONLINE,
    OFFLINE,
    UNKNOWN
}
